package com.konradmalinowski.gymtracker.data.transfer

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val JSON_ENTRY = "backup.json"
private val IMAGE_ENTRY = Regex("(photos|avatars)/([A-Za-z0-9_-][A-Za-z0-9._-]*)")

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

/** Unpacks images into [staging] and returns the JSON. Entries with any other name are ignored, so nothing lands outside the folder. */
fun readArchive(input: InputStream, staging: File): String? {
    var json: String? = null
    ZipInputStream(input.buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == JSON_ENTRY) {
                json = zip.readBytes().decodeToString()
                continue
            }
            val (folder, name) = IMAGE_ENTRY.matchEntire(entry.name)?.destructured ?: continue
            File(File(staging, folder).apply { mkdirs() }, name).outputStream().use { zip.copyTo(it) }
        }
    }
    return json
}
