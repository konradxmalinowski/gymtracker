package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.domain.tr
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val JSON_ENTRY = "backup.json"
private const val SPREADSHEET_ENTRY = "xl/workbook.xml"
private val IMAGE_ENTRY = Regex("(?:.*/)?(photos|avatars)/([A-Za-z0-9_-][A-Za-z0-9._-]*)")

fun isZip(head: ByteArray) = head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()

/** The JSON backup next to the image files it refers to. */
fun writeArchive(out: OutputStream, json: String, photos: List<File>, avatars: List<File>) = ZipOutputStream(out.buffered()).use { zip ->
    zip.putNextEntry(ZipEntry(JSON_ENTRY))
    zip.write(json.encodeToByteArray())
    zip.closeEntry()
    // JPEG does not get smaller, so the images are only packed.
    zip.setLevel(0)
    for ((folder, files) in listOf("photos" to photos, "avatars" to avatars)) for (file in files) {
        zip.putNextEntry(ZipEntry("$folder/${file.name}"))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }
}

/**
 * Unpacks images into [staging] and returns the backup, or null without one. Phones and computers repack archives with a folder on top
 * or another file name, so the folder is ignored and any JSON or CSV will do. Images go only by their own name, so nothing lands outside [staging].
 */
fun readArchive(input: InputStream, staging: File): String? {
    var best = 0
    var text: String? = null
    ZipInputStream(input.buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val path = entry.name.replace('\\', '/')
            val file = path.substringAfterLast('/')
            if (entry.isDirectory || path.startsWith("__MACOSX/") || file.startsWith(".")) continue
            if (path == SPREADSHEET_ENTRY) throw spreadsheetRefused()
            val rank = when {
                file == JSON_ENTRY -> 3
                file.endsWith(".json", ignoreCase = true) -> 2
                file.endsWith(".csv", ignoreCase = true) -> 1
                else -> 0
            }
            if (rank > best) {
                best = rank
                text = decodeText(zip.readBytes())
            }
            if (rank > 0) continue
            val (folder, name) = IMAGE_ENTRY.matchEntire(path)?.destructured ?: continue
            File(File(staging, folder).apply { mkdirs() }, name).outputStream().use { zip.copyTo(it) }
        }
    }
    return text
}

private fun spreadsheetRefused() = InvalidBackupException(
    tr("This is a spreadsheet file. In the spreadsheet app, save it as CSV and choose that file.", "To plik arkusza kalkulacyjnego. Zapisz go w arkuszu jako CSV i wybierz tamten plik."),
)

/** UTF-8 unless the file says or shows otherwise: Excel also saves UTF-16 and, on a Polish computer, Windows-1250. */
fun decodeText(bytes: ByteArray): String {
    fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
    return when {
        startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, charset("windows-1250"))
        }
    }.removePrefix("\uFEFF")
}
