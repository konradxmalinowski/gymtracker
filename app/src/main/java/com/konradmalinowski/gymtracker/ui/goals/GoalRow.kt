package com.konradmalinowski.gymtracker.ui.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.repo.GOAL_BOOLEAN
import com.konradmalinowski.gymtracker.data.repo.GOAL_COUNTER
import com.konradmalinowski.gymtracker.data.repo.isDone
import com.konradmalinowski.gymtracker.data.repo.target
import com.konradmalinowski.gymtracker.domain.parseDecimal
import com.konradmalinowski.gymtracker.domain.sentenceCase
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.components.GUTTER
import com.konradmalinowski.gymtracker.ui.components.TextDialog
import com.konradmalinowski.gymtracker.ui.components.decimalKeyboard
import com.konradmalinowski.gymtracker.ui.components.toggle
import com.konradmalinowski.gymtracker.ui.workout.name

fun GoalEntity.progressText(progress: Double) = if (goalType == GOAL_BOOLEAN) null else tr("${trimNumber(progress)} of ${trimNumber(target)}${unit?.let { " $it" }.orEmpty()}", "${trimNumber(progress)} z ${trimNumber(target)}${unit?.let { " $it" }.orEmpty()}")

/** One goal for one day. The control on the right always matches the kind of goal. */
@Composable
fun GoalRow(goal: GoalEntity, progress: Double, onSet: (Double) -> Unit, menu: (@Composable () -> Unit)? = null) {
    val done = goal.isDone(progress)
    val yesNo = goal.goalType == GOAL_BOOLEAN
    var typing by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .then(if (yesNo) Modifier.toggle(done, true, Role.Checkbox) { onSet(if (it) 1.0 else 0.0) } else Modifier.clickable(onClickLabel = tr("Enter a value", "Podaj wartość")) { typing = true })
            .heightIn(min = 60.dp).padding(start = GUTTER, end = if (menu == null) 8.dp else 0.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(goalIcon(goal.icon), null, tint = if (done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(goal.name, style = MaterialTheme.typography.bodyLarge)
            goal.progressText(progress)?.let {
                Text(if (done) tr("$it, done", "$it, zrobione") else it, style = MaterialTheme.typography.bodyMedium, color = if (done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            yesNo -> Checkbox(done, null, Modifier.padding(12.dp), colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.tertiary, checkmarkColor = MaterialTheme.colorScheme.onTertiary))
            goal.goalType == GOAL_COUNTER -> Row {
                IconButton({ onSet((progress - 1).coerceAtLeast(0.0)) }, enabled = progress > 0) { Icon(Icons.Outlined.Remove, tr("One less, ${goal.name}", "O jeden mniej, ${goal.name}")) }
                IconButton({ onSet(progress + 1) }) { Icon(Icons.Outlined.Add, tr("One more, ${goal.name}", "O jeden więcej, ${goal.name}")) }
            }
            else -> IconButton({ typing = true }) { Icon(Icons.Outlined.Edit, tr("Enter a value for ${goal.name}", "Podaj wartość: ${goal.name}")) }
        }
        menu?.invoke()
    }
    if (typing) {
        TextDialog(
            goal.name, goal.unit?.sentenceCase() ?: tr("Amount", "Ilość"), if (progress > 0) trimNumber(progress) else "", { typing = false },
            keyboard = decimalKeyboard, help = tr("Target ${trimNumber(goal.target)}${goal.unit?.let { " $it" }.orEmpty()}", "Cel ${trimNumber(goal.target)}${goal.unit?.let { " $it" }.orEmpty()}"),
        ) { text -> parseDecimal(text)?.let(onSet) }
    }
}
