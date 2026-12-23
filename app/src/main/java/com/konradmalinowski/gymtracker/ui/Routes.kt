package com.konradmalinowski.gymtracker.ui

import kotlinx.serialization.Serializable

@Serializable data object TodayRoute
@Serializable data object TrainingRoute
@Serializable data object ExercisesRoute
@Serializable data object GoalsRoute
@Serializable data object ProgressRoute

@Serializable data class WorkoutRoute(val sessionId: String)
@Serializable data class SessionRoute(val sessionId: String, val justFinished: Boolean = false)
@Serializable data class ExerciseRoute(val exerciseId: String)
@Serializable data class ExerciseFormRoute(val exerciseId: String? = null)
/** Exactly one of the targets is set. */
@Serializable data class PickerRoute(val sessionId: String? = null, val planDayId: String? = null, val swapEntryId: String? = null)
@Serializable data class PlanRoute(val planId: String)
@Serializable data class PlanDayRoute(val dayId: String)
@Serializable data class GoalFormRoute(val goalId: String? = null)
@Serializable data object RemindersRoute
@Serializable data class ReminderFormRoute(val reminderId: String? = null, val goalId: String? = null)
@Serializable data class MetricRoute(val metric: String)
@Serializable data object PhotosRoute
@Serializable data class PhotoRoute(val photoId: String)
@Serializable data class ComparePhotosRoute(val firstId: String, val secondId: String)
@Serializable data object ProfileRoute
@Serializable data object PersonalRoute
/** [group] is the name of a SettingsGroup. */
@Serializable data class SettingsRoute(val group: String)
@Serializable data object BackupRoute
@Serializable data object UpdateRoute
