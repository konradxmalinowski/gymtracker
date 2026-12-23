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
import com.konradmalinowski.gymtracker.ui.components.GUTTER

/** Keys are the icon names the original app stored; they stay valid in old databases and backups. */
val GOAL_ICONS: Map<String, Pair<String, ImageVector>> = linkedMapOf(
    "checkmark-circle-outline" to ("Habit" to Icons.Outlined.TaskAlt),
    "water-outline" to ("Water" to Icons.Outlined.WaterDrop),
    "nutrition-outline" to ("Nutrition" to Icons.Outlined.Eco),
    "restaurant-outline" to ("Meal" to Icons.Outlined.Restaurant),
    "moon-outline" to ("Sleep" to Icons.Outlined.Bedtime),
    "bed-outline" to ("Rest" to Icons.Outlined.Hotel),
    "walk-outline" to ("Walk" to Icons.AutoMirrored.Outlined.DirectionsWalk),
    "footsteps-outline" to ("Steps" to Icons.Outlined.Hiking),
    "bicycle-outline" to ("Cycling" to Icons.AutoMirrored.Outlined.DirectionsBike),
    "barbell-outline" to ("Strength" to Icons.Outlined.FitnessCenter),
    "fitness-outline" to ("Fitness" to Icons.Outlined.MonitorHeart),
    "body-outline" to ("Body" to Icons.Outlined.AccessibilityNew),
    "book-outline" to ("Reading" to Icons.AutoMirrored.Outlined.MenuBook),
    "leaf-outline" to ("Mindfulness" to Icons.Outlined.SelfImprovement),
    "flower-outline" to ("Wellness" to Icons.Outlined.Spa),
    "star-outline" to ("Star" to Icons.Outlined.StarOutline),
    "heart-outline" to ("Heart" to Icons.Outlined.FavoriteBorder),
    "sunny-outline" to ("Sunlight" to Icons.Outlined.WbSunny),
    "time-outline" to ("Time" to Icons.Outlined.Schedule),
    "alarm-outline" to ("Alarm" to Icons.Outlined.Alarm),
    "calendar-outline" to ("Calendar" to Icons.Outlined.CalendarMonth),
    "flag-outline" to ("Goal" to Icons.Outlined.Flag),
    "trophy-outline" to ("Trophy" to Icons.Outlined.EmojiEvents),
    "medal-outline" to ("Medal" to Icons.Outlined.MilitaryTech),
    "pulse-outline" to ("Pulse" to Icons.Outlined.MonitorHeart),
    "journal-outline" to ("Journal" to Icons.Outlined.Book),
    "pencil-outline" to ("Writing" to Icons.Outlined.Edit),
    "home-outline" to ("Home" to Icons.Outlined.Home),
    "briefcase-outline" to ("Work" to Icons.Outlined.WorkOutline),
    "school-outline" to ("Study" to Icons.Outlined.School),
    "cash-outline" to ("Finance" to Icons.Outlined.Savings),
    "people-outline" to ("Social" to Icons.Outlined.PeopleOutline),
)
const val DEFAULT_GOAL_ICON = "checkmark-circle-outline"

fun goalIcon(key: String?): ImageVector = (GOAL_ICONS[key] ?: GOAL_ICONS.getValue(DEFAULT_GOAL_ICON)).second

@Composable
fun IconPicker(selected: String?, onPick: (String) -> Unit) = FlowRow(Modifier.padding(horizontal = GUTTER)) {
    GOAL_ICONS.forEach { (key, icon) ->
        val on = key == selected
        Box(
            Modifier.size(48.dp).padding(2.dp)
                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, MaterialTheme.shapes.small)
                .selectable(on, role = Role.RadioButton) { onPick(key) },
            Alignment.Center,
        ) { Icon(icon.second, icon.first, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
