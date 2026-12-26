package com.contest.net.data;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {HistoryDatabase.Summary.class, HistoryDatabase.Detail.class,
        HistoryDatabase.ImportMarker.class}, version = 1, exportSchema = true)
public abstract class HistoryDatabase extends RoomDatabase {
    @Entity(tableName = "sessions")
    public static class Summary {
        @PrimaryKey @NonNull public String id = "";
        public long started;
        @NonNull public String body = "";
    }

    @Entity(tableName = "details", primaryKeys = {"sessionId", "kind", "idx"},
            foreignKeys = @ForeignKey(entity = Summary.class, parentColumns = "id",
                    childColumns = "sessionId", onDelete = ForeignKey.CASCADE))
    public static class Detail {
        @NonNull public String sessionId = "";
        public int kind;
        public int idx;
        @NonNull public String body = "";
    }

    @Entity(tableName = "imports")
    public static class ImportMarker {
        @PrimaryKey public int version = 1;
    }

    @Dao
    public interface HistoryDao {
        @Query("SELECT body FROM sessions ORDER BY started DESC, id LIMIT 51")
        List<String> summaries();

        @Upsert void save(Summary row);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void add(List<Detail> rows);

        @Query("SELECT body FROM details WHERE sessionId = :id AND kind = :kind AND idx >= :start ORDER BY idx LIMIT :limit")
        List<String> page(String id, int kind, int start, int limit);

        @Query("SELECT COUNT(*) FROM details WHERE sessionId = :id AND kind = 1")
        int outageCount(String id);

        @Query("DELETE FROM sessions WHERE id = :id")
        void remove(String id);

        @Query("DELETE FROM sessions WHERE id != :active")
        void clear(String active);

        @Query("DELETE FROM sessions WHERE id NOT IN (SELECT id FROM sessions ORDER BY started DESC, id LIMIT 50)")
        void trim();

        @Query("SELECT EXISTS(SELECT 1 FROM imports WHERE version = 1)")
        boolean imported();

        @Insert void mark(ImportMarker marker);
    }

    public abstract HistoryDao history();
}
