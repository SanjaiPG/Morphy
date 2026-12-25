package com.example.morphy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
        return prefs[key]?.let { WidgetConfigCodec.decode(it, widgetId) }?.let { resolveAlbum(it) }
    }

    suspend fun saveWidgetConfig(config: WidgetConfig) {
        val key = widgetKey(config.widgetId)
        dataStore.edit { prefs ->
            prefs[key] = WidgetConfigCodec.encode(config)
        }
    }

    suspend fun updateCurrentIndex(widgetId: Int, newIndex: Int) {
        val key = widgetKey(widgetId)
        dataStore.edit { prefs ->
            val current = prefs[key]?.let { WidgetConfigCodec.decode(it, widgetId) } ?: return@edit
            val safeIndex = if (current.bucketId != null) newIndex else if (current.photoUris.isEmpty()) {
                0
            } else {
                ((newIndex % current.photoUris.size) + current.photoUris.size) % current.photoUris.size
            }
            prefs[key] = WidgetConfigCodec.encode(current.copy(currentIndex = safeIndex))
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
        raw?.let { WidgetConfigCodec.decode(it, WidgetConfig.STUDIO_DEFAULT_WIDGET_ID) } ?: defaultStudioConfig()

    suspend fun updateStudioConfig(transform: (WidgetConfig) -> WidgetConfig) {
        dataStore.edit { prefs ->
            val current = decodeStudio(prefs[STUDIO_KEY])
            prefs[STUDIO_KEY] = WidgetConfigCodec.encode(transform(current))
        }
    }

    private fun decodeAllConfigs(prefs: Preferences): List<WidgetConfig> {
        return prefs.asMap().entries.mapNotNull { (key, value) ->
            val name = key.name
            if (name.startsWith(WIDGET_KEY_PREFIX) && value is String) {
                val id = name.removePrefix(WIDGET_KEY_PREFIX).toIntOrNull() ?: return@mapNotNull null
                WidgetConfigCodec.decode(value, id)
            } else {
                null
            }
        }.sortedBy { it.widgetId }
    }

    private fun defaultStudioConfig() = WidgetConfig(
        widgetId = WidgetConfig.STUDIO_DEFAULT_WIDGET_ID,
        effect = TransitionEffect.DISSOLVE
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
