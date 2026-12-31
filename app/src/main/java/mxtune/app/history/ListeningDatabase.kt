package mxtune.app.history

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

internal class ListeningDatabase(context: Context) : SQLiteOpenHelper(
    context,
    File(context.noBackupFilesDir, "listening.db").absolutePath,
    null,
    1,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE listens (
                session_id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                listened_ms INTEGER NOT NULL
            )""",
        )
        db.execSQL("CREATE INDEX listens_by_time ON listens(started_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        error("Unsupported history database version $oldVersion")

    fun save(sessionId: String, listen: RecentListen) {
        val values = ContentValues(5).apply {
            put("session_id", sessionId)
            put("title", listen.title)
            put("artist", listen.artist)
            put("started_at", listen.startedAt)
            put("listened_ms", listen.listenedMs)
        }
        writableDatabase.replaceOrThrow("listens", null, values)
    }

    fun allListens(): List<ListenRecord> =
        readableDatabase.rawQuery(
            "SELECT session_id, title, artist, started_at, listened_ms FROM listens ORDER BY started_at, session_id",
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ListenRecord(
                            cursor.getString(0), cursor.getString(1), cursor.getString(2),
                            cursor.getLong(3), cursor.getLong(4),
                        ),
                    )
                }
            }
        }

    fun mergeListens(records: List<ListenRecord>) {
        if (records.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.compileStatement(
                "INSERT OR IGNORE INTO listens (session_id, title, artist, started_at, listened_ms) VALUES (?, ?, ?, ?, ?)",
            ).use { insert ->
                for (record in records) {
                    insert.clearBindings()
                    insert.bindString(1, record.sessionId)
                    insert.bindString(2, record.title)
                    insert.bindString(3, record.artist)
                    insert.bindLong(4, record.startedAt)
                    insert.bindLong(5, record.listenedMs)
                    insert.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear(start: Long) {
        writableDatabase.delete("listens", "started_at >= ?", arrayOf(start.toString()))
    }

    fun expire(start: Long) {
        if (start != Long.MIN_VALUE) {
            writableDatabase.delete("listens", "started_at < ?", arrayOf(start.toString()))
        }
    }

    fun stats(period: HistoryPeriod, today: LocalDate, zone: ZoneId, details: Boolean): ListeningStats {
        val start = period.start(today, zone)
        val days = ListeningDays(period, today, zone)
        readableDatabase.rawQuery(
            "SELECT started_at, listened_ms FROM listens WHERE started_at >= ?",
            arrayOf(start.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) days.add(cursor.getLong(0), cursor.getLong(1))
        }
        val totals = days.totals()
        if (!details || totals.plays == 0) return totals

        val counts = readableDatabase.rawQuery(
            """SELECT COUNT(*), COUNT(DISTINCT CASE WHEN TRIM(artist) != '' THEN artist END)
               FROM (SELECT DISTINCT title, artist FROM listens WHERE started_at >= ?)""",
            arrayOf(start.toString()),
        ).use {
            it.moveToFirst()
            it.getInt(0) to it.getInt(1)
        }
        return totals.copy(
            uniqueTracks = counts.first,
            uniqueArtists = counts.second,
            tracks = query(
                """SELECT title, artist, COUNT(*) FROM listens WHERE started_at >= ?
                   GROUP BY title, artist ORDER BY COUNT(*) DESC, MAX(started_at) DESC LIMIT 5""",
                start,
            ) { RankedTrack(it.getString(0), it.getString(1), it.getInt(2)) },
            artists = query(
                """SELECT artist, COUNT(*) FROM listens WHERE started_at >= ? AND TRIM(artist) != ''
                   GROUP BY artist ORDER BY COUNT(*) DESC, MAX(started_at) DESC LIMIT 5""",
                start,
            ) { RankedArtist(it.getString(0), it.getInt(1)) },
            recent = query(
                """SELECT title, artist, started_at, listened_ms FROM listens WHERE started_at >= ?
                   ORDER BY started_at DESC LIMIT 30""",
                start,
            ) { RecentListen(it.getString(0), it.getString(1), it.getLong(2), it.getLong(3)) },
        )
    }

    private fun <T> query(sql: String, start: Long, row: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, arrayOf(start.toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(row(cursor))
            }
        }
}
