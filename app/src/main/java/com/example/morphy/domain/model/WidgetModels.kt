package com.example.morphy.domain.model

enum class TransitionEffect(
    val displayName: String,
    val subtitle: String
) {
    PHOTO("Photo", "Still photo"),
    GRID_REVEAL("Grid Reveal", "Organic BFS cluster tile flood"),
    NESTED_ZOOM_BLUR("Zoom Blur", "Nested zoom-through radial blur"),
    JIGSAW_DUOTONE("Jigsaw Duotone", "Interlocking puzzle & palette shift")
}

enum class FrameStyle(val displayName: String) {
    FULL_BLEED("Full"),
    ROUNDED_SQUIRCLE("Rounded")
}

enum class PhotoFilter(val displayName: String) {
    ORIGINAL("Original"),
    MONOCHROME_BW("B&W"),
    VINTAGE_SEPIA("Sepia"),
    FILM_CONTRAST("Film")
}

enum class RefreshInterval(
    val displayName: String,
    val shortLabel: String,
    val flipIntervalMs: Int,
    val transitionFrames: Int,
    val minutes: Long
) {
    FAST(
        displayName = "Fast (2s)",
        shortLabel = "2s",
        flipIntervalMs = 40,
        transitionFrames = 50,
        minutes = 15L
    ),
    BALANCED(
        displayName = "Balanced (3s)",
        shortLabel = "3s",
        flipIntervalMs = 40,
        transitionFrames = 75,
        minutes = 15L
    ),
    RELAXED(
        displayName = "Relaxed (4s)",
        shortLabel = "4s",
        flipIntervalMs = 40,
        transitionFrames = 100,
        minutes = 15L
    )
}

data class GalleryAlbum(
    val bucketId: Long,
    val name: String,
    val coverUri: String,
    val photoCount: Int
)

data class WidgetConfig(
    val widgetId: Int,
    val photoUris: List<String> = emptyList(),
    val albumName: String = "",
    val bucketId: Long? = null,
    val currentIndex: Int = 0,
    val shufflePhotos: Boolean = false,
    val effect: TransitionEffect = TransitionEffect.PHOTO,
    val frameStyle: FrameStyle = FrameStyle.ROUNDED_SQUIRCLE,
    val photoFilter: PhotoFilter = PhotoFilter.ORIGINAL,

    val interval: RefreshInterval = RefreshInterval.BALANCED
) {
    fun orderedPhotos(): List<String> = if (shufflePhotos) photoUris.shuffled(kotlin.random.Random(widgetId.toLong() * 31 + (bucketId ?: 0L))) else photoUris

    companion object {
        const val STUDIO_DEFAULT_WIDGET_ID = -1
        const val MAX_FLIPPER_LOOP_PHOTOS = 3

        val SAMPLE_URIS = listOf(
            "sample://aurora",
            "sample://sunset",
            "sample://alpine"
        )
    }
}
