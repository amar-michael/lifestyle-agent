package dev.lifestyleagent

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import dev.lifestyleagent.core.BodyReading
import dev.lifestyleagent.core.BodyValue
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class ScaleUser(val id: Int, val name: String)

sealed interface ScaleState {
    data object NotInstalled : ScaleState
    data class NeedsPermission(val permission: String) : ScaleState
    /** Several people use the scale; a guess could mix in someone else's weight. */
    data class ChooseUser(val users: List<ScaleUser>) : ScaleState
    data class Ready(val readings: List<BodyReading>) : ScaleState
    data object Failed : ScaleState
}

/** Reads weighings from the openScale app on this phone. Never writes, although its permission covers both. */
class ScaleSource(private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun read(chosenUser: Int?): ScaleState = withContext(Dispatchers.IO) {
        val app = PACKAGES.firstOrNull { installed(it) } ?: return@withContext ScaleState.NotInstalled
        val permission = "$app.READ_WRITE_DATA"
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            return@withContext ScaleState.NeedsPermission(permission)
        }
        try {
            val users = query("content://$app.provider/users") { ScaleUser(it.getInt(it.col("_ID")), it.getString(it.col("username")).orEmpty()) }
            val user = users.find { it.id == chosenUser } ?: users.singleOrNull()
            when {
                user != null -> ScaleState.Ready(
                    query("content://$app.provider/measurements/${user.id}") {
                        BodyReading(Instant.ofEpochMilli(it.getLong(it.col("datetime"))), values(it.getString(it.col("values_json"))))
                    },
                )
                users.isEmpty() -> ScaleState.Ready(emptyList())
                else -> ScaleState.ChooseUser(users)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ScaleState.Failed
        }
    }

    private fun installed(name: String) = try {
        context.packageManager.getPackageInfo(name, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun <T> query(uri: String, row: (Cursor) -> T): List<T> =
        checkNotNull(resolver.query(Uri.parse(uri), null, null, null, null)) { "no answer" }
            .use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    private fun Cursor.col(name: String) = getColumnIndexOrThrow(name)

    /** openScale sends numbers in base units (kg, cm, %), whatever units its user prefers. */
    private fun values(json: String?): List<BodyValue> {
        val all = JSONArray(json ?: return emptyList())
        return (0 until all.length()).map { all.getJSONObject(it) }.mapNotNull { o ->
            val id = o.optString("identity")
            val value = o.optDouble("value")
            if (id.isEmpty() || !value.isFinite()) null
            else BodyValue(id, o.optString("name", id), value, o.optString("unit"))
        }
    }

    private companion object {
        val PACKAGES = listOf("com.health.openscale.oss", "com.health.openscale")
    }
}
