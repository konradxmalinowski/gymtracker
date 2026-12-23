package com.konradmalinowski.gymtracker.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.konradmalinowski.gymtracker.BuildConfig
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.tr
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LATEST = "https://api.github.com/repos/konradxmalinowski/gymtracker/releases/latest"
private const val TIMEOUT_MS = 15_000

enum class UpdateWork { NONE, CHECKING, DOWNLOADING, INSTALLING }

data class UpdateState(
    /** Set only when it is newer than the installed version. */
    val release: Release? = null,
    val work: UpdateWork = UpdateWork.NONE,
    val progress: Float = 0f,
    val upToDate: Boolean = false,
    val error: String? = null,
)

/** The only part of the app that goes online. It asks GitHub for the latest release and sends nothing about the user. */
@Singleton
class Updater @Inject constructor(@ApplicationContext private val context: Context, private val settings: SettingsRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val folder = File(context.cacheDir, "update")
    private var job: Job? = null
    private var sessionId = -1
    private val _state = MutableStateFlow(UpdateState())
    val state = _state.asStateFlow()

    /** Silent when it fails: being offline is normal for this app. */
    fun checkDaily() {
        if (job?.isActive == true || _state.value.release != null) return
        job = scope.launch {
            val waiting = settings.internalText(DeviceKeys.UPDATE_FOUND)?.let { isNewer(it, BuildConfig.VERSION_NAME) } == true
            if (!waiting) withContext(Dispatchers.IO) { folder.deleteRecursively() }
            val current = settings.current()
            if (!current.updateAuto || (current.updateChecked == LocalDate.now() && !waiting)) return@launch
            try {
                fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i("GymTracker", "Update check skipped: $e")
            }
        }
    }

    fun check() = work(UpdateWork.CHECKING, { tr("Could not check. Connect to the internet and try again.", "Nie udało się sprawdzić. Połącz się z internetem i spróbuj ponownie.") }) { fetch() }

    fun install() {
        val release = _state.value.release ?: return
        work(UpdateWork.DOWNLOADING, { tr("The update was not downloaded. Check the connection and free storage, then try again.", "Nie udało się pobrać aktualizacji. Sprawdź połączenie i wolne miejsce, a potem spróbuj ponownie.") }) {
            val apk = withContext(Dispatchers.IO) { download(release) }
            _state.update { it.copy(work = UpdateWork.INSTALLING) }
            withContext(Dispatchers.IO) { hand(apk) }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    private fun work(kind: UpdateWork, failure: () -> String, block: suspend () -> Unit) {
        // A daily check may be running; the person's own request replaces it.
        if (_state.value.work != UpdateWork.NONE) return
        job?.cancel()
        _state.update { it.copy(work = kind, progress = 0f, error = null, upToDate = false) }
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GymTracker", "Update failed", e)
                _state.update { it.copy(error = failure()) }
            } finally {
                _state.update { it.copy(work = UpdateWork.NONE) }
            }
        }
    }

    private suspend fun fetch() {
        val release = withContext(Dispatchers.IO) {
            open(LATEST).use { parseRelease(it.inputStream.bufferedReader().readText()) }
        } ?: throw IOException("The latest release has no APK")
        val newer = isNewer(release.version, BuildConfig.VERSION_NAME)
        settings.set(DeviceKeys.UPDATE_CHECKED, LocalDate.now().toString())
        settings.set(DeviceKeys.UPDATE_FOUND, release.version)
        _state.update { it.copy(release = release.takeIf { newer }, upToDate = !newer) }
    }

    private suspend fun download(release: Release): File {
        val apk = File(folder, "GymTracker-${release.version}.apk")
        if (apk.exists()) return apk
        folder.deleteRecursively()
        if (!folder.mkdirs()) throw IOException("No room for the update")
        val part = File(folder, "download.part")
        val hash = MessageDigest.getInstance("SHA-256")
        var done = 0L
        open(release.apkUrl).use { connection ->
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        hash.update(buffer, 0, read)
                        done += read
                        _state.update { it.copy(progress = (done.toFloat() / release.size).coerceIn(0f, 1f)) }
                    }
                }
            }
        }
        val sum = hash.digest().joinToString("") { "%02x".format(it) }
        if (done != release.size || (release.sha256 != null && !sum.equals(release.sha256, ignoreCase = true))) throw IOException("The download is damaged")
        // Android checks the signature itself and refuses an APK signed with another key.
        val info = context.packageManager.getPackageArchiveInfo(part.path, 0) ?: throw IOException("Not an APK")
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        if (info.packageName != context.packageName || PackageInfoCompat.getLongVersionCode(info) <= PackageInfoCompat.getLongVersionCode(installed)) {
            throw IOException("Not an update of this app")
        }
        if (!part.renameTo(apk)) throw IOException("Could not keep the update")
        return apk
    }

    /** Gives the file to Android, which asks for consent and reports back to [UpdateReceiver]. */
    private fun hand(apk: File) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(apk.length())
        sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { output ->
                apk.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // Android adds the result to this intent, so it has to be mutable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, 0, Intent(context, UpdateReceiver::class.java), flags).intentSender)
        }
    }

    fun onResult(intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != sessionId) return
                Log.w("GymTracker", "Install failed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                _state.update {
                    it.copy(
                        error = if (status == PackageInstaller.STATUS_FAILURE_STORAGE) tr("There is not enough free storage to install the update.", "Za mało wolnego miejsca, by zainstalować aktualizację.")
                        else tr("Android did not install the update. You can download it from the release page instead.", "Android nie zainstalował aktualizacji. Możesz pobrać ją ze strony wydania."),
                    )
                }
            }
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        // The default one names the phone model.
        setRequestProperty("User-Agent", "GymTracker")
        if (responseCode != HttpURLConnection.HTTP_OK) {
            disconnect()
            throw IOException("HTTP $responseCode")
        }
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T = try {
        block(this)
    } finally {
        disconnect()
    }
}

@AndroidEntryPoint
class UpdateReceiver : BroadcastReceiver() {
    @Inject lateinit var updater: Updater

    override fun onReceive(context: Context, intent: Intent) = updater.onResult(intent)
}
