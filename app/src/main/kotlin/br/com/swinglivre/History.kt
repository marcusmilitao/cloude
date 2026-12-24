package br.com.swinglivre

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import br.com.swinglivre.core.Quat
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.ShotType
import br.com.swinglivre.core.Spin
import br.com.swinglivre.core.Sport
import br.com.swinglivre.core.Swing
import br.com.swinglivre.core.SwingSample
import java.nio.ByteBuffer

class DayStats(val day: String, val shots: Int, val best: Double)
class TypeStats(val type: ShotType, val shots: Int, val average: Double, val best: Double)
class ReplayInfo(val id: Long, val time: Long, val shot: Shot)

/** Todo o histórico fica no aparelho, sem limite de quantidade. */
class History(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE shot(id INTEGER PRIMARY KEY, time INTEGER, sport TEXT, type TEXT, spin TEXT, head REAL, ball REAL, saturated INTEGER)")
        db.execSQL("CREATE INDEX shot_time ON shot(sport, time)")
        db.execSQL("CREATE TABLE replay(id INTEGER PRIMARY KEY, time INTEGER, sport TEXT, type TEXT, spin TEXT, head REAL, ball REAL, saturated INTEGER, contact INTEGER, samples BLOB)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun values(sport: Sport, s: Shot) = ContentValues().apply {
        put("time", System.currentTimeMillis())
        put("sport", sport.name)
        put("type", s.type.name)
        put("spin", s.spin.name)
        put("head", s.headKmh)
        put("ball", s.ballKmh)
        put("saturated", if (s.saturated) 1 else 0)
    }

    fun add(sport: Sport, shot: Shot) {
        writableDatabase.insertOrThrow("shot", null, values(sport, shot))
    }

    fun days(sport: Sport, limit: Int): List<DayStats> = readableDatabase.rawQuery(
        "SELECT date(time/1000,'unixepoch','localtime') d, count(*), max(ball) FROM shot WHERE sport=? GROUP BY d ORDER BY d DESC LIMIT $limit",
        arrayOf(sport.name),
    ).use { c -> buildList { while (c.moveToNext()) add(DayStats(c.getString(0), c.getInt(1), c.getDouble(2))) } }.reversed()

    fun types(sport: Sport): List<TypeStats> = readableDatabase.rawQuery(
        "SELECT type, count(*), avg(ball), max(ball) FROM shot WHERE sport=? GROUP BY type ORDER BY 2 DESC", arrayOf(sport.name),
    ).use { c ->
        buildList { while (c.moveToNext()) add(TypeStats(ShotType.valueOf(c.getString(0)), c.getInt(1), c.getDouble(2), c.getDouble(3))) }
    }

    fun saveReplay(sport: Sport, swing: Swing): Long {
        val buffer = ByteBuffer.allocate(swing.samples.size * SAMPLE_BYTES)
        for (s in swing.samples) {
            val q = s.orientation
            for (v in doubleArrayOf(s.timeMs, q.w, q.x, q.y, q.z, s.speedKmh)) buffer.putFloat(v.toFloat())
        }
        val row = values(sport, swing.shot).apply {
            put("contact", swing.contactIndex)
            put("samples", buffer.array())
        }
        return writableDatabase.insertOrThrow("replay", null, row)
    }

    fun replays(sport: Sport): List<ReplayInfo> = readableDatabase.rawQuery(
        "SELECT type, spin, head, ball, saturated, id, time FROM replay WHERE sport=? ORDER BY time DESC", arrayOf(sport.name),
    ).use { c -> buildList { while (c.moveToNext()) add(ReplayInfo(c.getLong(5), c.getLong(6), shot(c))) } }

    fun replay(id: Long): Swing? = readableDatabase.rawQuery(
        "SELECT type, spin, head, ball, saturated, contact, samples FROM replay WHERE id=?", arrayOf(id.toString()),
    ).use { c ->
        if (!c.moveToFirst()) return null
        val b = ByteBuffer.wrap(c.getBlob(6))
        fun next() = b.getFloat().toDouble()
        val samples = List(b.capacity() / SAMPLE_BYTES) { SwingSample(next(), Quat(next(), next(), next(), next()), next()) }
        Swing(shot(c), samples, c.getInt(5))
    }

    fun deleteReplay(id: Long) {
        writableDatabase.delete("replay", "id=?", arrayOf(id.toString()))
    }

    fun clear() {
        writableDatabase.delete("shot", null, null)
        writableDatabase.delete("replay", null, null)
    }

    private fun shot(c: android.database.Cursor) = Shot(
        ShotType.valueOf(c.getString(0)), Spin.valueOf(c.getString(1)), c.getDouble(2), c.getDouble(3), c.getInt(4) == 1)

    private companion object {
        const val SAMPLE_BYTES = 24
    }
}
