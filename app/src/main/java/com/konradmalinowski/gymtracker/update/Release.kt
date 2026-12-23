package com.konradmalinowski.gymtracker.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

data class Release(val version: String, val apkUrl: String, val size: Long, val sha256: String?, val page: String)

/** Reads GitHub's answer about the latest release. Null when that release has no APK. */
fun parseRelease(json: String): Release? {
    val root = Json.parseToJsonElement(json).jsonObject
    fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.contentOrNull
    val apk = root["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { it.text("name")?.endsWith(".apk") == true } ?: return null
    return Release(
        version = root.text("tag_name")?.removePrefix("v") ?: return null,
        apkUrl = apk.text("browser_download_url")?.takeIf { it.startsWith("https://") } ?: return null,
        size = apk["size"]!!.jsonPrimitive.long,
        sha256 = apk.text("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
        page = root.text("html_url").orEmpty(),
    )
}

/** Compares number by number, so 2.10.0 is newer than 2.9.1. */
fun isNewer(version: String, than: String): Boolean {
    val a = version.numbers()
    val b = than.numbers()
    for (i in 0 until maxOf(a.size, b.size)) {
        val order = (a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
        if (order != 0) return order > 0
    }
    return false
}

private fun String.numbers() = substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
