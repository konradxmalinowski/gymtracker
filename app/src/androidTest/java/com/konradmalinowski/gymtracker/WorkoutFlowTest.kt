package com.konradmalinowski.gymtracker

import android.Manifest.permission.POST_NOTIFICATIONS
import android.os.Build
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.konradmalinowski.gymtracker.domain.tr
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Goes through the screens of the installed debug app, which has its own data next to a release. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class WorkoutFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun passOnboarding() {
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().run { uiAutomation.grantRuntimePermission(targetContext.packageName, POST_NOTIFICATIONS) }
        val start = button(tr("Start", "Zaczynamy"))
        val today = hasText(tr("Today", "Dzisiaj")) and hasClickAction()
        // The first start also fills the exercise library.
        rule.waitUntil(90_000) { count(start) + count(today) > 0 }
        if (count(start) == 0) return
        rule.onNode(hasSetTextAction()).performTextInput("Alex")
        tap(start)
        rule.waitUntilAtLeastOneExists(today, WAIT)
    }

    @Test
    fun everyTabOpens() {
        val tabs = listOf(
            tr("Plans", "Plany") to tr("New plan", "Nowy plan"), tr("Exercises", "Ćwiczenia") to tr("Create exercise", "Utwórz ćwiczenie"),
            tr("Goals", "Cele") to tr("New goal", "Nowy cel"), tr("Progress", "Postępy") to null, tr("Today", "Dzisiaj") to tr("Settings", "Ustawienia"),
        )
        for ((tab, landmark) in tabs) {
            tap(hasText(tab) and hasClickAction())
            rule.waitUntilAtLeastOneExists(if (landmark != null) hasContentDescription(landmark) else isHeading() and hasText(tab), WAIT)
        }
    }

    @Test
    fun loggedWorkoutEndsUpInHistory() {
        val resume = button(tr("Resume workout", "Wróć do treningu"))
        val empty = button(tr("Start empty workout", "Zacznij pusty trening"))
        rule.waitUntil(WAIT) { count(resume) + count(empty) > 0 }
        tap(if (count(resume) > 0) resume else empty)

        tap(button(tr("Add exercise", "Dodaj ćwiczenie")))
        rule.waitUntilAtLeastOneExists(hasSetTextAction(), WAIT)
        rule.onNode(hasSetTextAction()).performTextInput("barbell squat")
        tap(hasText("Barbell Squat") and hasClickAction() and !hasSetTextAction())
        tap(button(tr("Add 1 exercise", "Dodaj 1 ćwiczenie")))

        val weight = hasContentDescription(tr("Weight in kg, set 1", "Ciężar w kg, seria 1"))
        rule.waitUntilAtLeastOneExists(weight, WAIT)
        rule.onNode(weight).performTextReplacement("100")
        rule.onNode(hasContentDescription(tr("Repetitions, set 1", "Powtórzenia, seria 1"))).performTextReplacement("5")
        tap(hasContentDescription(tr("Set 1 done", "Seria 1 zrobiona")))
        rule.waitUntilAtLeastOneExists(button(tr("Skip", "Pomiń")), WAIT)

        tap(button(tr("Finish", "Zakończ")))
        rule.waitUntilAtLeastOneExists(hasText(tr("Finish workout?", "Zakończyć trening?")), WAIT)
        rule.onAllNodes(button(tr("Finish", "Zakończ"))).onLast().performClick()

        rule.waitUntilAtLeastOneExists(hasContentDescription(tr("Share workout", "Udostępnij trening")), WAIT)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntilAtLeastOneExists(hasText(tr("Recently", "Ostatnio")), WAIT)
    }

    private fun button(text: String) = hasText(text) and hasClickAction()

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    private fun tap(matcher: SemanticsMatcher) {
        rule.waitUntilAtLeastOneExists(matcher, WAIT)
        rule.onAllNodes(matcher).onFirst().performClick()
    }

    private companion object {
        const val WAIT = 20_000L
    }
}
