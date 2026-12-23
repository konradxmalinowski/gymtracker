package com.konradmalinowski.gymtracker.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.GUTTER

data class GoalIcon(private val en: String, private val pl: String, val image: ImageVector) {
    val label get() = tr(en, pl)
}

/** Keys are the icon names the original app stored; they stay valid in old databases and backups. */
val GOAL_ICONS: Map<String, GoalIcon> = linkedMapOf(
    "checkmark-circle-outline" to GoalIcon("Habit", "Nawyk", Icons.Outlined.TaskAlt),
    "water-outline" to GoalIcon("Water", "Woda", Icons.Outlined.WaterDrop),
    "nutrition-outline" to GoalIcon("Nutrition", "Odżywianie", Icons.Outlined.Eco),
    "restaurant-outline" to GoalIcon("Meal", "Posiłek", Icons.Outlined.Restaurant),
    "moon-outline" to GoalIcon("Sleep", "Sen", Icons.Outlined.Bedtime),
    "bed-outline" to GoalIcon("Rest", "Odpoczynek", Icons.Outlined.Hotel),
    "walk-outline" to GoalIcon("Walk", "Spacer", Icons.AutoMirrored.Outlined.DirectionsWalk),
    "footsteps-outline" to GoalIcon("Steps", "Kroki", Icons.Outlined.Hiking),
    "bicycle-outline" to GoalIcon("Cycling", "Rower", Icons.AutoMirrored.Outlined.DirectionsBike),
    "barbell-outline" to GoalIcon("Strength", "Siła", Icons.Outlined.FitnessCenter),
    "fitness-outline" to GoalIcon("Fitness", "Fitness", Icons.Outlined.MonitorHeart),
    "body-outline" to GoalIcon("Body", "Ciało", Icons.Outlined.AccessibilityNew),
    "book-outline" to GoalIcon("Reading", "Czytanie", Icons.AutoMirrored.Outlined.MenuBook),
    "leaf-outline" to GoalIcon("Mindfulness", "Uważność", Icons.Outlined.SelfImprovement),
    "flower-outline" to GoalIcon("Wellness", "Dobrostan", Icons.Outlined.Spa),
    "star-outline" to GoalIcon("Star", "Gwiazda", Icons.Outlined.StarOutline),
    "heart-outline" to GoalIcon("Heart", "Serce", Icons.Outlined.FavoriteBorder),
    "sunny-outline" to GoalIcon("Sunlight", "Słońce", Icons.Outlined.WbSunny),
    "time-outline" to GoalIcon("Time", "Czas", Icons.Outlined.Schedule),
    "alarm-outline" to GoalIcon("Alarm", "Alarm", Icons.Outlined.Alarm),
    "calendar-outline" to GoalIcon("Calendar", "Kalendarz", Icons.Outlined.CalendarMonth),
    "flag-outline" to GoalIcon("Goal", "Cel", Icons.Outlined.Flag),
    "trophy-outline" to GoalIcon("Trophy", "Puchar", Icons.Outlined.EmojiEvents),
    "medal-outline" to GoalIcon("Medal", "Medal", Icons.Outlined.MilitaryTech),
    "pulse-outline" to GoalIcon("Pulse", "Puls", Icons.Outlined.MonitorHeart),
    "journal-outline" to GoalIcon("Journal", "Dziennik", Icons.Outlined.Book),
    "pencil-outline" to GoalIcon("Writing", "Pisanie", Icons.Outlined.Edit),
    "home-outline" to GoalIcon("Home", "Dom", Icons.Outlined.Home),
    "briefcase-outline" to GoalIcon("Work", "Praca", Icons.Outlined.WorkOutline),
    "school-outline" to GoalIcon("Study", "Nauka", Icons.Outlined.School),
    "cash-outline" to GoalIcon("Finance", "Finanse", Icons.Outlined.Savings),
    "people-outline" to GoalIcon("Social", "Ludzie", Icons.Outlined.PeopleOutline),
)
const val DEFAULT_GOAL_ICON = "checkmark-circle-outline"

fun goalIcon(key: String?): ImageVector = (GOAL_ICONS[key] ?: GOAL_ICONS.getValue(DEFAULT_GOAL_ICON)).image

@Composable
fun IconPicker(selected: String?, onPick: (String) -> Unit) = FlowRow(Modifier.padding(horizontal = GUTTER)) {
    GOAL_ICONS.forEach { (key, icon) ->
        val on = key == selected
        Box(
            Modifier.size(48.dp).padding(2.dp)
                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, MaterialTheme.shapes.small)
                .selectable(on, role = Role.RadioButton) { onPick(key) },
            Alignment.Center,
        ) { Icon(icon.image, icon.label, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
