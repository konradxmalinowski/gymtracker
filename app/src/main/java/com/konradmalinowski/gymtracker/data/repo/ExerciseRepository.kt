package com.konradmalinowski.gymtracker.data.repo

import androidx.room.withTransaction
import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseMuscleEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseRow
import com.konradmalinowski.gymtracker.data.db.ExerciseUserDataEntity
import com.konradmalinowski.gymtracker.data.db.ExerciseVideoEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.bodyPartOf
import com.konradmalinowski.gymtracker.domain.fold
import com.konradmalinowski.gymtracker.domain.isHomeFriendly
import com.konradmalinowski.gymtracker.domain.newId
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class ExerciseFilter(
    val query: String = "",
    val bodyPart: String? = null,
    val muscle: String? = null,
    val equipment: String? = null,
    val category: String? = null,
    val level: String? = null,
    val mechanic: String? = null,
    val favoritesOnly: Boolean = false,
    val customOnly: Boolean = false,
    val homeOnly: Boolean = false,
) {
    /** Filters without a chip of their own above the list. */
    val extraCount get() = listOfNotNull(level).size + listOf(customOnly, homeOnly).count { it }
}

fun filterExercises(rows: List<ExerciseRow>, filter: ExerciseFilter): List<ExerciseRow> {
    val words = filter.query.fold().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val phrase = filter.query.fold()
    return rows.filter { row ->
        (filter.bodyPart == null || row.bodyPart == filter.bodyPart) &&
            (filter.muscle == null || row.muscleList.contains(filter.muscle)) &&
            (filter.equipment == null || row.equipment == filter.equipment) &&
            (filter.category == null || row.category == filter.category) &&
            (filter.level == null || row.level == filter.level) &&
            (filter.mechanic == null || row.mechanic == filter.mechanic) &&
            (!filter.favoritesOnly || row.isFavorite) &&
            (!filter.customOnly || row.source == "custom") &&
            (!filter.homeOnly || isHomeFriendly(row.equipment)) &&
            (words.isEmpty() || searchText(row).let { text -> words.all { it in text } })
    }.map { it to if (phrase.isEmpty()) 0 else matchRank(it, phrase) }.sortedWith(
        // Names starting with the query win, then exercises the person actually uses, then the closest names.
        compareByDescending<Pair<ExerciseRow, Int>> { it.second >= STARTS_WITH }
            .thenByDescending { it.first.isFavorite }
            .thenByDescending { it.first.lastPerformedAt ?: 0L }
            .thenByDescending { it.second },
    ).map { it.first }
}

private const val STARTS_WITH = 4

/** How close a found exercise is: the name starts with the phrase, contains it, or neither. Pictures break the tie. */
private fun matchRank(row: ExerciseRow, phrase: String): Int {
    val name = row.name.fold()
    return (if (name.startsWith(phrase)) STARTS_WITH else if (phrase in name) 2 else 0) + if (row.images == "[]") 0 else 1
}

private fun searchText(row: ExerciseRow) = "${row.nameSearch} ${row.name.fold()} ${row.equipment.orEmpty()} ${row.muscles.orEmpty()}"

val ExerciseRow.muscleList get() = muscles?.split('|').orEmpty()
val ExerciseRow.helpingList get() = helpingMuscles?.split('|').orEmpty()
fun decodeList(json: String): List<String> = runCatching { Json.decodeFromString<List<String>>(json) }.getOrDefault(emptyList())
fun encodeList(list: List<String>): String = Json.encodeToString(list)
fun imageUri(images: String): String? = decodeList(images).firstOrNull()?.let(::assetUri)
fun assetUri(file: String) = "file:///android_asset/exercises/$file"

data class CustomExercise(
    val name: String,
    val equipment: String?,
    val category: String?,
    val tracking: TrackingType,
    val primary: Set<String>,
    val secondary: Set<String>,
    val instructions: List<String>,
)

@Singleton
class ExerciseRepository @Inject constructor(private val db: GymDatabase) {
    private val dao = db.exercises()
    private fun now() = System.currentTimeMillis()

    val library = dao.observeLibrary()
    fun exercise(id: String) = dao.observe(id)
    fun userData(id: String) = dao.observeUserData(id)
    fun muscles(id: String) = dao.observeMuscles(id)
    fun videos(id: String) = dao.observeVideos(id)
    fun workingSets(id: String) = db.workouts().observeWorkingSets(id)
    suspend fun find(id: String) = dao.find(id)
    suspend fun musclesOf(id: String) = dao.muscles(id)

    private suspend fun editUserData(id: String, edit: (ExerciseUserDataEntity) -> ExerciseUserDataEntity) = db.withTransaction {
        val row = dao.userData(id) ?: ExerciseUserDataEntity(exerciseId = id, createdAt = now(), updatedAt = now())
        dao.upsertUserData(edit(row).copy(updatedAt = now()))
    }

    suspend fun setFavorite(id: String, favorite: Boolean) =
        editUserData(id) { it.copy(isFavorite = favorite, favoritedAt = if (favorite) now() else null) }

    suspend fun setPersonal(id: String, displayName: String, note: String, restSeconds: Int?) = editUserData(id) {
        it.copy(displayNameOverride = displayName.trim().ifEmpty { null }, note = note.trim().ifEmpty { null }, defaultRestSeconds = restSeconds)
    }

    suspend fun addVideo(id: String, title: String, url: String) = dao.upsertVideo(
        ExerciseVideoEntity(exerciseId = id, url = url.trim(), title = title.trim(), createdAt = now(), updatedAt = now()),
    )

    suspend fun deleteVideo(id: String) = dao.deleteVideo(id, now())

    suspend fun saveCustom(id: String?, form: CustomExercise): String = db.withTransaction {
        val existing = id?.let { dao.find(it) }
        val base = existing ?: ExerciseEntity(id = newId(), source = "custom", nameEn = "", nameSearch = "", createdAt = now(), updatedAt = now())
        dao.upsert(
            listOf(
                base.copy(
                    nameEn = form.name.trim(),
                    nameSearch = form.name.fold(),
                    equipmentSlug = form.equipment,
                    category = form.category,
                    trackingType = form.tracking.key,
                    bodyPart = form.primary.firstNotNullOfOrNull(::bodyPartOf),
                    instructions = encodeList(form.instructions),
                    updatedAt = now(),
                ),
            ),
        )
        dao.clearMuscles(listOf(base.id))
        dao.upsertMuscles(
            form.primary.map { ExerciseMuscleEntity(base.id, it, "primary") } +
                (form.secondary - form.primary).map { ExerciseMuscleEntity(base.id, it, "secondary") },
        )
        base.id
    }

    /** False when a plan still uses the exercise. */
    suspend fun deleteCustom(id: String): Boolean = db.withTransaction {
        if (dao.planUses(id) > 0) return@withTransaction false
        dao.deleteCustom(id, now())
        true
    }
}
