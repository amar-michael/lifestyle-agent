package dev.lifestyleagent

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Girth
import dev.lifestyleagent.core.GirthReading
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.Nutrients
import dev.lifestyleagent.core.Product
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Meals, products, day summaries and body girths in a small SQLite database on the phone. */
class MealDb(context: Context) : SQLiteOpenHelper(context, "meals.db", null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE meals (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                name TEXT NOT NULL,
                kcal INTEGER NOT NULL,
                protein INTEGER, carbs INTEGER, fat INTEGER,
                eaten_at INTEGER)""",
        )
        db.execSQL("CREATE INDEX meals_day ON meals(day)")
        createDays(db)
        createGirths(db)
        createProducts(db)
    }

    private fun createDays(db: SQLiteDatabase) = db.execSQL(
        """CREATE TABLE days (
            day TEXT PRIMARY KEY,
            burned REAL NOT NULL,
            steps INTEGER NOT NULL,
            deficit INTEGER NOT NULL,
            sleep_minutes INTEGER)""",
    )

    /** [at] is local time as written in the file, so a time zone change cannot duplicate a reading. */
    private fun createGirths(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE girths (at TEXT NOT NULL, part TEXT NOT NULL, cm REAL NOT NULL, PRIMARY KEY (at, part))",
    )

    /** Values are per 100 g, as on the label. */
    private fun createProducts(db: SQLiteDatabase) = db.execSQL(
        """CREATE TABLE products (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL UNIQUE,
            kcal REAL NOT NULL,
            protein REAL, carbs REAL, fat REAL,
            unit_grams REAL, cooked_per_100 REAL,
            cooked_estimated INTEGER NOT NULL DEFAULT 0)""",
    )

    /** Only adds: version 2 the days table, version 3 its sleep column, version 4 girths, version 5 products, version 6 the hour of a meal. Existing data is kept. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createDays(db)
        else if (oldVersion < 3) db.execSQL("ALTER TABLE days ADD COLUMN sleep_minutes INTEGER")
        if (oldVersion < 4) createGirths(db)
        if (oldVersion < 5) createProducts(db)
        if (oldVersion < 6) db.execSQL("ALTER TABLE meals ADD COLUMN eaten_at INTEGER") // seconds since 1970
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
        query("SELECT id, name, kcal, protein, carbs, fat, eaten_at FROM meals WHERE day = ? ORDER BY id", day.toString())

    /** The foods logged most often, each with its latest values. */
    suspend fun usual(): List<Meal> = query(
        """SELECT m.id, m.name, m.kcal, m.protein, m.carbs, m.fat, m.eaten_at FROM meals m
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
            put("eaten_at", m.at?.epochSecond)
        })
    }

    suspend fun setMealTime(id: Long, at: Instant) = withContext(Dispatchers.IO) {
        writableDatabase.update("meals", ContentValues().apply { put("eaten_at", at.epochSecond) }, "id = ?", arrayOf(id.toString()))
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("meals", "id = ?", arrayOf(id.toString()))
    }

    suspend fun products(): List<Product> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT id, name, kcal, protein, carbs, fat, unit_grams, cooked_per_100, cooked_estimated FROM products ORDER BY name", null,
        ).use { c ->
            fun real(i: Int) = if (c.isNull(i)) null else c.getDouble(i)
            buildList {
                while (c.moveToNext()) {
                    add(Product(c.getLong(0), c.getString(1), Nutrients(c.getDouble(2), real(3), real(4), real(5)), real(6), real(7), c.getInt(8) == 1))
                }
            }
        }
    }

    /** Id 0 adds a product; any other id changes that one. */
    suspend fun saveProduct(p: Product) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("name", p.name)
            put("kcal", p.per100.kcal)
            put("protein", p.per100.protein)
            put("carbs", p.per100.carbs)
            put("fat", p.per100.fat)
            put("unit_grams", p.unitGrams)
            put("cooked_per_100", p.cookedPer100)
            put("cooked_estimated", if (p.cookedEstimated) 1 else 0)
        }
        if (p.id == 0L) writableDatabase.insertOrThrow("products", null, values)
        else writableDatabase.update("products", values, "id = ?", arrayOf(p.id.toString()))
    }

    suspend fun deleteProduct(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("products", "id = ?", arrayOf(id.toString()))
    }

    suspend fun girths(): List<GirthReading> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT at, part, cm FROM girths ORDER BY at", null).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getString(0), Girth.valueOf(c.getString(1)), c.getDouble(2))) }
        }.groupBy { it.first }.map { (at, rows) -> GirthReading(LocalDateTime.parse(at), rows.associate { it.second to it.third }) }
    }

    /** Returns how many readings are new. A reading already stored is updated, never doubled. */
    suspend fun addGirths(readings: List<GirthReading>): Int = withContext(Dispatchers.IO) {
        val db = writableDatabase
        fun count() = DatabaseUtils.longForQuery(db, "SELECT COUNT(DISTINCT at) FROM girths", null).toInt()
        db.beginTransaction()
        try {
            val before = count()
            for (r in readings) for ((part, cm) in r.cm) {
                db.insertWithOnConflict("girths", null, ContentValues().apply {
                    put("at", r.time.toString())
                    put("part", part.name)
                    put("cm", cm)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val added = count() - before
            db.setTransactionSuccessful()
            added
        } finally {
            db.endTransaction()
        }
    }

    suspend fun deleteGirths() = withContext(Dispatchers.IO) { writableDatabase.delete("girths", null, null) }

    private suspend fun query(sql: String, vararg args: String): List<Meal> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(sql, args).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Meal(c.getLong(0), c.getString(1), c.getInt(2), c.intOrNull(3), c.intOrNull(4), c.intOrNull(5), if (c.isNull(6)) null else Instant.ofEpochSecond(c.getLong(6))))
                }
            }
        }
    }

    private fun Cursor.intOrNull(i: Int) = if (isNull(i)) null else getInt(i)
}
