package com.konradmalinowski.gymtracker.ui.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Empty

private const val AWAY_LIMIT_MS = 5 * 60_000L

/** Lives as long as the process, so a fresh start of the app is always locked. */
object AppLock {
    var open by mutableStateOf(false)
        private set
    private var leftAt: Long? = null

    fun unlock() {
        open = true
    }

    fun onLeave(now: Long = SystemClock.elapsedRealtime()) {
        leftAt = now
    }

    fun onReturn(now: Long = SystemClock.elapsedRealtime()) {
        if (leftAt?.let { now - it >= AWAY_LIMIT_MS } == true) open = false
        leftAt = null
    }
}

fun Context.hasScreenLock() = getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Keeps the app's content out of the recent apps list. Before Android 13 this also blocks screenshots. */
fun Activity.hideFromRecents(hide: Boolean) = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> setRecentsScreenshotEnabled(!hide)
    hide -> window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else -> window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

/** Asks for the fingerprint, face or screen lock and runs [onConfirmed] when it is right. */
@Composable
fun rememberOwnerCheck(onConfirmed: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val confirmed by rememberUpdatedState(onConfirmed)
    val title = tr("Confirm it is you", "Potwierdź, że to Ty")
    val credential = rememberLauncherForActivityResult(StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) confirmed() }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.askOwner(title) { confirmed() }
        else @Suppress("DEPRECATION") context.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null)?.let(credential::launch)
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun Context.askOwner(title: String, onConfirmed: () -> Unit) = BiometricPrompt.Builder(this)
    .setTitle(title)
    .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
    .setConfirmationRequired(false)
    .build()
    .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onConfirmed()
    })

@Composable
fun LockScreen() = Surface(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val ask = rememberOwnerCheck(AppLock::unlock)
    // One automatic question: after a refusal the person decides when to try again.
    var asked by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        when {
            // Without a screen lock there is nothing to check against, and removing it already took the PIN.
            !context.hasScreenLock() -> AppLock.unlock()
            !asked -> {
                asked = true
                ask()
            }
        }
    }
    Box(Modifier.safeDrawingPadding(), Alignment.CenterStart) {
        Empty(tr("GymTracker is locked", "GymTracker jest zablokowany"), tr("Open it with your fingerprint, face or the phone's screen lock.", "Otwórz go odciskiem palca, twarzą lub blokadą ekranu telefonu.")) {
            Button(ask, shape = MaterialTheme.shapes.small) { Text(tr("Unlock", "Odblokuj")) }
        }
    }
}
