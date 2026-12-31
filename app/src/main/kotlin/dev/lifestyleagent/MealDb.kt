package dev.lifestyleagent

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.lifestyleagent.core.Meal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Meals in a small SQLite database on the phone. */
class MealDb(context: Context) : SQLiteOpenHelper(context, "meals.db", null, 1) {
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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
