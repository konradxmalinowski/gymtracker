package com.konradmalinowski.gymtracker.data.repo

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/** Short Polish descriptions of library exercises, by catalog slug. The step-by-step instructions exist in English only. */
@Singleton
class ExerciseNotes @Inject constructor(@ApplicationContext private val context: Context) {
    @Volatile private var notes: Map<String, String>? = null

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun polish(slug: String): String? = withContext(Dispatchers.IO) {
        (notes ?: context.assets.open("exercises.notes.pl.json").use { Json.decodeFromStream<Map<String, String>>(it) }.also { notes = it })[slug]
    }
}
