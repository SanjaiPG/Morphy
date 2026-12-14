package com.example.morphy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.morphyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "morphy_widget_preferences"
)

class WidgetPreferencesRepository private constructor(private val context: Context) {

    private val dataStore = context.applicationContext.morphyDataStore

    private val safePrefsFlow: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    private suspend fun resolveAlbum(config: WidgetConfig): WidgetConfig {
        val bucket = config.bucketId ?: return config
        return config.copy(photoUris = GalleryAlbumRepository.albumPhotos(context, bucket))
    }

    fun observeWidgetConfig(widgetId: Int): Flow<WidgetConfig?> {
        val key = widgetKey(widgetId)
        return safePrefsFlow.map { prefs ->
            prefs[key]?.let { decodeConfig(it, widgetId) }?.let { resolveAlbum(it) }
        }
    }

    suspend fun getWidgetConfig(widgetId: Int): WidgetConfig? {
        val key = widgetKey(widgetId)
        val prefs = safePrefsFlow.first()
        return prefs[key]?.let { decodeConfig(it, widgetId) }?.let { resolveAlbum(it) }
    }

    suspend fun saveWidgetConfig(config: WidgetConfig) {
        val key = widgetKey(config.widgetId)
        dataStore.edit { prefs ->
            prefs[key] = encodeConfig(config)
        }
    }

    suspend fun updateCurrentIndex(widgetId: Int, newIndex: Int) {
        val key = widgetKey(widgetId)
        dataStore.edit { prefs ->
            val current = prefs[key]?.let { decodeConfig(it, widgetId) } ?: return@edit
            val safeIndex = if (current.bucketId != null) newIndex else if (current.photoUris.isEmpty()) {
                0
            } else {
                ((newIndex % current.photoUris.size) + current.photoUris.size) % current.photoUris.size
            }
            prefs[key] = encodeConfig(current.copy(currentIndex = safeIndex))
        }
    }

    suspend fun deleteWidgetConfig(widgetId: Int) {
        val key = widgetKey(widgetId)
        dataStore.edit { prefs ->
            prefs.remove(key)
        }
    }

    fun observeAllWidgetConfigs(): Flow<List<WidgetConfig>> {
        return safePrefsFlow.map { prefs ->
            extractAllConfigs(prefs)
        }
    }

    suspend fun getAllWidgetConfigs(): List<WidgetConfig> {
        return extractAllConfigs(safePrefsFlow.first())
    }

    fun observeStudioConfig(): Flow<WidgetConfig> {
        return safePrefsFlow.map { prefs ->
            prefs[STUDIO_KEY]?.let { decodeConfig(it, WidgetConfig.STUDIO_DEFAULT_WIDGET_ID) }?.let { resolveAlbum(it) }
                ?: defaultStudioConfig()
        }
    }

    suspend fun getStudioConfig(): WidgetConfig {
        val prefs = safePrefsFlow.first()
        return prefs[STUDIO_KEY]?.let { decodeConfig(it, WidgetConfig.STUDIO_DEFAULT_WIDGET_ID) }?.let { resolveAlbum(it) }
            ?: defaultStudioConfig()
    }

    suspend fun updateStudioConfig(transform: (WidgetConfig) -> WidgetConfig) {
        dataStore.edit { prefs ->
            val current = prefs[STUDIO_KEY]?.let { decodeConfig(it, WidgetConfig.STUDIO_DEFAULT_WIDGET_ID) }
                ?: defaultStudioConfig()
            prefs[STUDIO_KEY] = encodeConfig(transform(current))
        }
    }

    private suspend fun extractAllConfigs(prefs: Preferences): List<WidgetConfig> {
        return prefs.asMap().entries.mapNotNull { (key, value) ->
            val name = key.name
            if (name.startsWith(WIDGET_KEY_PREFIX) && value is String) {
                val id = name.removePrefix(WIDGET_KEY_PREFIX).toIntOrNull() ?: return@mapNotNull null
                decodeConfig(value, id)?.let { resolveAlbum(it) }
            } else {
                null
            }
        }.sortedBy { it.widgetId }
    }

    private fun encodeConfig(config: WidgetConfig): String {
        val json = JSONObject().apply {
            put("widgetId", config.widgetId)
            if (config.bucketId == null) put("photoUris", JSONArray(config.photoUris))
            config.bucketId?.let { put("bucketId", it) }
            put("albumName", config.albumName)
            put("currentIndex", config.currentIndex)
            put("shufflePhotos", config.shufflePhotos)
            put("effect", config.effect.name)
            put("frameStyle", config.frameStyle.name)
            put("photoFilter", config.photoFilter.name)

            put("interval", config.interval.name)
        }
        return json.toString()
    }

    private fun decodeConfig(raw: String, fallbackWidgetId: Int): WidgetConfig? {
        return runCatching {
            val json = JSONObject(raw)
            val urisArray = json.optJSONArray("photoUris")
            val uris = buildList {
                if (urisArray != null) {
                    for (i in 0 until urisArray.length()) {
                        val item = urisArray.optString(i)
                        if (item.isNotBlank()) add(item)
                    }
                }
            }
            WidgetConfig(
                widgetId = json.optInt("widgetId", fallbackWidgetId),
                photoUris = uris,
                bucketId = if (json.has("bucketId")) json.getLong("bucketId") else null,
                albumName = json.optString("albumName", ""),
                currentIndex = json.optInt("currentIndex", 0),
                shufflePhotos = json.optBoolean("shufflePhotos", false),
                effect = enumOrDefault(json.optString("effect"), TransitionEffect.GRID_REVEAL),
                frameStyle = enumOrDefault(json.optString("frameStyle"), FrameStyle.ROUNDED_SQUIRCLE),
                photoFilter = enumOrDefault(json.optString("photoFilter"), PhotoFilter.ORIGINAL),

                interval = enumOrDefault(json.optString("interval"), RefreshInterval.BALANCED)
            )
        }.getOrNull()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private fun defaultStudioConfig(): WidgetConfig {
        return WidgetConfig(
            widgetId = WidgetConfig.STUDIO_DEFAULT_WIDGET_ID,
            photoUris = emptyList(),
            albumName = "",
            currentIndex = 0,
            effect = TransitionEffect.PHOTO,
            frameStyle = FrameStyle.ROUNDED_SQUIRCLE,
            photoFilter = PhotoFilter.ORIGINAL,

            interval = RefreshInterval.BALANCED
        )
    }

    companion object {
        private const val WIDGET_KEY_PREFIX = "widget_config_"
        private val STUDIO_KEY = stringPreferencesKey("studio_default_config")

        private fun widgetKey(widgetId: Int) = stringPreferencesKey("$WIDGET_KEY_PREFIX$widgetId")

        @Volatile
        private var instance: WidgetPreferencesRepository? = null

        fun getInstance(context: Context): WidgetPreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: WidgetPreferencesRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
