package dev.lifestyleagent

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Meal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Meals in a small SQLite database on the phone. */
class MealDb(context: Context) : SQLiteOpenHelper(context, "meals.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE meals (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                name TEXT NOT NULL,
                kcal INTEGER NOT NULL,
                protein INTEGER, carbs INTEGER, fat INTEGER)""",
        )
        db.execSQL("CREATE INDEX meals_day ON meals(day)")
        createDays(db)
    }

    private fun createDays(db: SQLiteDatabase) = db.execSQL(
        """CREATE TABLE days (
            day TEXT PRIMARY KEY,
            burned REAL NOT NULL,
            steps INTEGER NOT NULL,
            deficit INTEGER NOT NULL,
            sleep_minutes INTEGER)""",
    )

    /** Only adds: version 2 the days table, version 3 its sleep column. Existing data is kept. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createDays(db)
        else if (oldVersion < 3) db.execSQL("ALTER TABLE days ADD COLUMN sleep_minutes INTEGER")
    }

    suspend fun savedDay(day: LocalDate): DaySummary? = days("WHERE d.day = ?", day.toString()).firstOrNull()

    /** Saved days before [day], newest first. */
    suspend fun daysBefore(day: LocalDate, count: Int): List<DaySummary> =
        days("WHERE d.day < ? ORDER BY d.day DESC LIMIT $count", day.toString())

    suspend fun saveDay(s: DaySummary) = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("days", null, ContentValues().apply {
            put("day", s.day.toString())
            put("burned", s.burned)
            put("steps", s.steps)
            put("deficit", s.deficit)
            put("sleep_minutes", s.sleepMinutes)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private suspend fun days(where: String, vararg args: String): List<DaySummary> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            """SELECT d.day, d.burned, d.steps, d.deficit,
                      (SELECT SUM(kcal) FROM meals m WHERE m.day = d.day), d.sleep_minutes
               FROM days d $where""", args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(DaySummary(LocalDate.parse(c.getString(0)), c.getDouble(1), c.getLong(2), c.getInt(3), c.intOrNull(4), c.intOrNull(5)))
                }
            }
        }
    }

    suspend fun on(day: LocalDate): List<Meal> =
        query("SELECT id, name, kcal, protein, carbs, fat FROM meals WHERE day = ? ORDER BY id", day.toString())

    /** The foods logged most often, each with its latest values. */
    suspend fun usual(): List<Meal> = query(
        """SELECT m.id, m.name, m.kcal, m.protein, m.carbs, m.fat FROM meals m
           JOIN (SELECT MAX(id) AS id, COUNT(*) AS times FROM meals GROUP BY name) u ON u.id = m.id
           ORDER BY u.times DESC, m.id DESC LIMIT 6""",
    )

    suspend fun add(day: LocalDate, m: Meal) = withContext(Dispatchers.IO) {
        writableDatabase.insertOrThrow("meals", null, ContentValues().apply {
            put("day", day.toString())
            put("name", m.name)
            put("kcal", m.kcal)
            put("protein", m.protein)
            put("carbs", m.carbs)
            put("fat", m.fat)
        })
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("meals", "id = ?", arrayOf(id.toString()))
    }

    private suspend fun query(sql: String, vararg args: String): List<Meal> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(sql, args).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Meal(c.getLong(0), c.getString(1), c.getInt(2), c.intOrNull(3), c.intOrNull(4), c.intOrNull(5)))
                }
            }
        }
    }

    private fun Cursor.intOrNull(i: Int) = if (isNull(i)) null else getInt(i)
}
