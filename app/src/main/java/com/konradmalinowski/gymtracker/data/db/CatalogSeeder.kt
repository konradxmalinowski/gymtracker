package com.konradmalinowski.gymtracker.data.db

import android.content.Context
import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.encodeList
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.fold
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

@Serializable
private data class Catalog(val catalogVersion: String, val exercises: List<CatalogExercise>)

@Serializable
private data class CatalogExercise(
    val catalogSlug: String,
    val nameEn: String,
    val namePl: String? = null,
    val aliases: List<String> = emptyList(),
    val category: String? = null,
    val force: String? = null,
    val mechanic: String? = null,
    val level: String? = null,
    val equipmentSlug: String? = null,
    val bodyPart: String? = null,
    val trackingType: String,
    val instructions: List<String> = emptyList(),
    val images: List<String> = emptyList(),
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
)

/** Loads the bundled exercise catalog once per version. Matching by slug keeps existing ids, favourites and history. */
class CatalogSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsRepository,
    private val records: RecordRepository,
) {
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun seedIfNeeded() {
        if (settings.internalValue(VERSION_KEY) == BUNDLED_VERSION && db.exercises().catalog().isNotEmpty()) return
        val json = Json { ignoreUnknownKeys = true }
        val catalog = context.assets.open("exercises.catalog.json").use { json.decodeFromStream<Catalog>(it) }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val known = db.exercises().catalog().associateBy { it.catalogSlug }
            val rows = catalog.exercises.map { item ->
                val base = known[item.catalogSlug] ?: ExerciseEntity(
                    source = "catalog", catalogSlug = item.catalogSlug, nameEn = "", nameSearch = "", createdAt = now, updatedAt = now,
                )
                item to base.copy(
                    nameEn = item.nameEn,
                    namePl = item.namePl,
                    nameSearch = (listOfNotNull(item.nameEn, item.namePl) + item.aliases).joinToString(" ").fold(),
                    aliases = encodeList(item.aliases),
                    category = item.category,
                    force = item.force,
                    mechanic = item.mechanic,
                    level = item.level,
                    equipmentSlug = item.equipmentSlug,
                    bodyPart = item.bodyPart,
                    trackingType = item.trackingType,
                    instructions = encodeList(item.instructions),
                    images = encodeList(item.images),
                    updatedAt = now,
                    deletedAt = null,
                )
            }
            db.exercises().upsert(rows.map { it.second })
            rows.map { it.second.id }.chunked(500).forEach { db.exercises().clearMuscles(it) }
            db.exercises().upsertMuscles(
                rows.flatMap { (item, row) ->
                    item.primaryMuscles.map { ExerciseMuscleEntity(row.id, it, "primary") } +
                        item.secondaryMuscles.map { ExerciseMuscleEntity(row.id, it, "secondary") }
                },
            )
        }
        records.rebuildAll()
        settings.setRaw(VERSION_KEY, BUNDLED_VERSION)
    }

    private companion object {
        const val VERSION_KEY = "catalog.version"
        const val BUNDLED_VERSION = "2"
    }
}
