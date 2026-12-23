package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.tr

private const val GROUP = 5

/** Sets counted the way lifters do it on paper: one stroke per set, the fifth crossing the four before it. */
@Composable
fun Tally(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    description: String = tr("$done of $total sets done", "Zrobione serie: $done z $total"),
) {
    val marks = maxOf(done, total)
    if (marks == 0) return
    val full = MaterialTheme.colorScheme.tertiary
    val planned = MaterialTheme.colorScheme.outline
    val step = height * 0.42f
    val groupWidth = step * 4 + height * 0.35f
    val rest = marks % GROUP
    val width = groupWidth * (marks / GROUP) + step * rest
    Canvas(modifier.width(width).height(height).semantics { contentDescription = description }) {
        val scale = (size.width / width.toPx()).coerceAtMost(1f)
        val inset = height.toPx() * 0.1f
        repeat(marks) { index ->
            val inGroup = index % GROUP
            val left = (groupWidth.toPx() * (index / GROUP) + step.toPx() * 0.5f) * scale
            val x = left + step.toPx() * inGroup * scale
            val crossing = inGroup == GROUP - 1
            val from = if (crossing) Offset(left - step.toPx() * 0.4f * scale, size.height - inset * 2.5f) else Offset(x, inset)
            val to = if (crossing) Offset(left + step.toPx() * 3.4f * scale, inset * 2.5f) else Offset(x, size.height - inset)
            val completed = index < done
            drawLine(if (completed) full else planned, from, to, (if (completed) 3.dp else 1.5.dp).toPx() * scale, StrokeCap.Round)
        }
    }
}
