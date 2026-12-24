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
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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

    /**
     * Emits only when a widget's own settings or the gallery change. Studio edits share the same
     * preferences file, so without the distinct check each tap there would re-read every album.
     */
    fun observeAllWidgetConfigs(): Flow<List<WidgetConfig>> =
        safePrefsFlow
            .map { prefs -> decodeAllConfigs(prefs) }
            .distinctUntilChanged()
            .combine(GalleryAlbumRepository.changes) { configs, _ -> configs }
            .map { configs -> configs.map { resolveAlbum(it) } }
            .distinctUntilChanged()

    fun observeStudioConfig(): Flow<WidgetConfig> =
        safePrefsFlow
            .map { prefs -> prefs[STUDIO_KEY] }
            .distinctUntilChanged()
            .combine(GalleryAlbumRepository.changes) { raw, _ -> raw }
            .map { raw -> resolveAlbum(decodeStudio(raw)) }
            .distinctUntilChanged()

    suspend fun getStudioConfig(): WidgetConfig = resolveAlbum(decodeStudio(safePrefsFlow.first()[STUDIO_KEY]))

    private fun decodeStudio(raw: String?): WidgetConfig =
        raw?.let { decodeConfig(it, WidgetConfig.STUDIO_DEFAULT_WIDGET_ID) } ?: defaultStudioConfig()

    suspend fun updateStudioConfig(transform: (WidgetConfig) -> WidgetConfig) {
        dataStore.edit { prefs ->
            val current = decodeStudio(prefs[STUDIO_KEY])
            prefs[STUDIO_KEY] = encodeConfig(transform(current))
        }
    }

    private fun decodeAllConfigs(prefs: Preferences): List<WidgetConfig> {
        return prefs.asMap().entries.mapNotNull { (key, value) ->
            val name = key.name
            if (name.startsWith(WIDGET_KEY_PREFIX) && value is String) {
                val id = name.removePrefix(WIDGET_KEY_PREFIX).toIntOrNull() ?: return@mapNotNull null
                decodeConfig(value, id)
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
            put("rotation", config.rotation.name)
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
                interval = enumOrDefault(json.optString("interval"), RefreshInterval.BALANCED),
                rotation = enumOrDefault(json.optString("rotation"), RotationInterval.QUARTER_HOUR)
            )
        }.getOrNull()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private fun defaultStudioConfig() = WidgetConfig(
        widgetId = WidgetConfig.STUDIO_DEFAULT_WIDGET_ID,
        effect = TransitionEffect.JIGSAW_DUOTONE
    )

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
