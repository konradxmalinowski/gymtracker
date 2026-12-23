package com.konradmalinowski.gymtracker.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.konradmalinowski.gymtracker.domain.newId
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoredPhoto(val fileName: String, val thumbName: String, val width: Int, val height: Int, val bytes: Long)

/** Image files stay in the app's private storage, in the folders the Expo version already used. */
@Singleton
class PhotoStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val photos get() = File(context.filesDir, "progress-photos").apply { mkdirs() }
    private val avatars get() = File(context.filesDir, "avatars").apply { mkdirs() }

    fun photo(name: String) = File(photos, name)
    fun avatar(name: String) = File(avatars, name)
    fun exists(name: String?) = !name.isNullOrEmpty() && '/' !in name && photo(name).exists()

    /** A cache file the camera app can write to. */
    fun cameraTarget(): Uri {
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "${newId()}.jpg"))
    }

    suspend fun importPhoto(uri: Uri): StoredPhoto = withContext(Dispatchers.IO) {
        val bitmap = decode(uri, MAX_EDGE)
        val id = newId()
        val file = photo("$id.jpg")
        val thumb = photo("$id-thumb.jpg")
        save(bitmap, file, 85)
        save(square(bitmap, THUMB_EDGE), thumb, 80)
        StoredPhoto(file.name, thumb.name, bitmap.width, bitmap.height, file.length())
    }

    suspend fun importAvatar(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = "${newId()}.jpg"
        save(square(decode(uri, AVATAR_EDGE * 2), AVATAR_EDGE), avatar(name), 85)
        avatars.listFiles()?.filter { it.name != name }?.forEach { it.delete() }
        name
    }

    suspend fun delete(vararg names: String) = withContext(Dispatchers.IO) { names.forEach { photo(it).delete() } }

    private fun decode(uri: Uri, maxEdge: Int): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val edge = max(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = generateSequence(1) { it * 2 }.first { edge / (it * 2) < maxEdge }
        }
        val raw = requireNotNull(resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }) { "Unreadable image" }
        val degrees = resolver.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees }
        val scale = min(1f, maxEdge.toFloat() / max(raw.width, raw.height))
        if (degrees == 0 && scale == 1f) return raw
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees.toFloat())
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    private fun square(bitmap: Bitmap, edge: Int): Bitmap {
        val side = min(bitmap.width, bitmap.height)
        val scale = min(1f, edge.toFloat() / side)
        val matrix = Matrix().apply { postScale(scale, scale) }
        return Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side, matrix, true)
    }

    private fun save(bitmap: Bitmap, file: File, quality: Int) = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }

    /** Writes a shareable image to the cache and returns a content uri for the share sheet. */
    suspend fun shareable(bitmap: Bitmap): Uri = withContext(Dispatchers.IO) {
        val file = File(File(context.cacheDir, "share").apply { mkdirs() }, "workout.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    suspend fun shareableFile(name: String, text: String): Uri = withContext(Dispatchers.IO) {
        val file = File(File(context.cacheDir, "share").apply { mkdirs() }, name)
        file.writeText(text)
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun shareablePhoto(name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", photo(name))

    private companion object {
        const val MAX_EDGE = 1600
        const val THUMB_EDGE = 360
        const val AVATAR_EDGE = 512
    }
}
