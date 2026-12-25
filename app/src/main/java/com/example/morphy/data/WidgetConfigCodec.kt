package com.example.morphy.data

import com.example.morphy.domain.model.FrameStyle
import com.example.morphy.domain.model.PhotoFilter
import com.example.morphy.domain.model.RefreshInterval
import com.example.morphy.domain.model.RotationInterval
import com.example.morphy.domain.model.TransitionEffect
import com.example.morphy.domain.model.WidgetConfig
import org.json.JSONArray
import org.json.JSONObject

/** Stores a widget's settings as text. Choices removed in later versions fall back to the defaults. */
internal object WidgetConfigCodec {

    fun encode(config: WidgetConfig): String {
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

    fun decode(raw: String, fallbackWidgetId: Int): WidgetConfig? {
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
                effect = enumOrDefault(json.optString("effect"), TransitionEffect.DISSOLVE),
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
}
