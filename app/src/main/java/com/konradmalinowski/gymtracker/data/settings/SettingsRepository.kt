package com.konradmalinowski.gymtracker.data.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

private val Context.store by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<Settings> = context.store.data
        .map { prefs -> settingsFrom(prefs.asMap().entries.associate { it.key.name to it.value.toString() }) }
        .distinctUntilChanged()

    suspend fun current() = settings.first()

    suspend fun set(key: String, value: Boolean) = setRaw(key, value.toString())
    suspend fun set(key: String, value: Int) = setRaw(key, value.toString())
    suspend fun set(key: String, value: Double) = setRaw(key, value.toString())
    suspend fun set(key: String, value: String) = setRaw(key, JsonPrimitive(value).toString())
    suspend fun setRaw(key: String, json: String) = setAll(mapOf(key to json))

    suspend fun setAll(values: Map<String, String>) {
        context.store.edit { prefs -> values.forEach { (key, json) -> prefs[stringPreferencesKey(key)] = json } }
    }

    suspend fun exportRaw(): Map<String, String> =
        context.store.data.first().asMap().entries.associate { it.key.name to it.value.toString() }.filterKeys { it in SettingKeys.all }

    suspend fun internalValue(key: String): String? = context.store.data.first()[stringPreferencesKey(key)]
}
