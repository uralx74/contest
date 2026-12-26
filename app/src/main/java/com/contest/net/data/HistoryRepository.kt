package com.contest.net.data

import android.content.Context
import androidx.room.Room
import com.contest.net.network.SessionHistory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeToSequence
import java.io.File

class HistoryRepository(context: Context) : SessionHistory {
    private val db = Room.databaseBuilder(context, HistoryDatabase::class.java, "contest-history.db").build()
    private val dao by lazy { db.history() }
    private val legacy = File(context.filesDir, "history_v1.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val _reports = MutableStateFlow<List<TestSessionReport>>(emptyList())
    val reports = _reports.asStateFlow()
    val error = MutableStateFlow<String?>(null)
    val migrationWarning = MutableStateFlow(false)
    private var activeId = ""
    private var initialized = false
    private val pending = ArrayDeque<Pair<TestSessionReport, Boolean>>()

    @OptIn(ExperimentalSerializationApi::class)
    private fun initialize() {
        if (initialized) return
        if (!dao.imported()) {
            try {
                db.runInTransaction {
                    if (legacy.exists()) {
                        legacy.inputStream().buffered().use { input ->
                            json.decodeToSequence<TestSessionReport>(input, DecodeSequenceMode.ARRAY_WRAPPED)
                                .forEach { write(it) }
                        }
                        dao.trim()
                    }
                    // Commit the marker with the rows. Keep the source JSON intact for recovery.
                    dao.mark(HistoryDatabase.ImportMarker())
                }
            } catch (_: SerializationException) {
                // The transaction rolled back. A malformed old file must not block new reports.
                val backup = File(legacy.parentFile, legacy.name + ".damaged-" + System.currentTimeMillis())
                legacy.copyTo(backup)
                dao.mark(HistoryDatabase.ImportMarker())
                migrationWarning.value = true
            }
        }
        refresh()
        initialized = true
    }

    private fun refresh() {
        _reports.value = dao.summaries().map { json.decodeFromString<TestSessionReport>(it) }
            .filterNot { it.id == activeId }.take(50)
    }

    private fun write(r: TestSessionReport) {
        dao.save(HistoryDatabase.Summary().apply {
            id = r.id
            started = r.startedAtMillis
            body = json.encodeToString(r.copy(intervals = emptyList(), outages = emptyList()))
        })
        fun row(type: Int, index: Int, encoded: String) = HistoryDatabase.Detail().apply {
            sessionId = r.id
            kind = type
            idx = index
            body = encoded
        }
        r.intervals.chunked(100).forEach { chunk ->
            dao.add(chunk.map { row(0, it.index, json.encodeToString(it)) })
        }
        if (r.outages.isNotEmpty()) {
            var index = dao.outageCount(r.id)
            r.outages.chunked(100).forEach { chunk ->
                dao.add(chunk.map { row(1, index++, json.encodeToString(it)) })
            }
        }
    }

    private fun flush() {
        initialize()
        while (pending.isNotEmpty()) {
            val (report, finished) = pending.first()
            db.runInTransaction {
                write(report)
                if (finished) dao.trim()
            }
            pending.removeFirst()
            activeId = if (finished) "" else report.id
            if (finished) refresh()
        }
    }

    private suspend fun operation(block: () -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                block()
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = "История недоступна. Данные ожидают сохранения или загрузки. " +
                    (e.message ?: "Проверьте свободное место").take(100)
            }
        }
    }

    override suspend fun store(report: TestSessionReport, finished: Boolean) = operation {
        pending.addLast(report to finished)
        flush()
    }

    suspend fun retry() = operation { flush(); refresh() }
    suspend fun deleteReport(reportId: String) = operation {
        flush()
        if (reportId != activeId) dao.remove(reportId)
        refresh()
    }
    suspend fun clearAll() = operation {
        flush()
        dao.clear(activeId)
        refresh()
    }

    suspend fun page(id: String, offset: Int, size: Int) = withContext(Dispatchers.IO) {
        dao.page(id, 0, offset + 1, size).map { json.decodeFromString<IntermediateIntervalReport>(it) }
    }

    /** Sequences must be consumed before the callback returns. */
    suspend fun <T> readDetails(
        report: TestSessionReport,
        consume: (Sequence<IntermediateIntervalReport>, Sequence<OutageEvent>) -> T
    ): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            flush()
            fun rows(kind: Int, first: Int) = sequence {
                var start = first
                do {
                    val page = dao.page(report.id, kind, start, 100)
                    yieldAll(page)
                    start += page.size
                } while (page.size == 100)
            }
            check(report.intervalCount == 0 || dao.page(report.id, 0, 1, 1).isNotEmpty()) {
                "Отчёт удалён из истории"
            }
            consume(rows(0, 1).map { json.decodeFromString<IntermediateIntervalReport>(it) },
                rows(1, 0).map { json.decodeFromString<OutageEvent>(it) })
        }
    }
}
