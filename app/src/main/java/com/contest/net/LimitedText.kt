package com.contest.net

internal class TextLimitReached : RuntimeException()

/** Limits clipboard payloads without building a potentially multi-megabyte string. */
internal class LimitedText(private val limit: Int) : Appendable {
    private val buffer = StringBuilder()
    override fun append(c: Char): Appendable = apply {
        if (buffer.length >= limit) throw TextLimitReached()
        buffer.append(c)
    }
    override fun append(csq: CharSequence?): Appendable = append(csq, 0, csq?.length ?: 4)
    override fun append(csq: CharSequence?, start: Int, end: Int): Appendable = apply {
        if (buffer.length + end - start > limit) throw TextLimitReached()
        buffer.append(csq, start, end)
    }
    override fun toString() = buffer.toString()
}
