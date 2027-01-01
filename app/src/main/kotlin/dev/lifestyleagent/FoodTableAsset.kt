package dev.lifestyleagent

import android.content.Context
import dev.lifestyleagent.core.FoodTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The national nutrition table that ships with the app. Loaded on first use and kept in memory. */
internal object FoodTableAsset {
    private val lock = Mutex()
    private var loaded: FoodTable? = null

    suspend fun get(context: Context): FoodTable = lock.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            context.assets.open("foods.tsv").bufferedReader().useLines { FoodTable.parse(it) }
        }.also { loaded = it }
    }
}
