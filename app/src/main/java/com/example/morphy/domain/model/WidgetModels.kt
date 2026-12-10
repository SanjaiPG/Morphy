package com.example.morphy.domain.model

enum class TransitionEffect(
    val displayName: String,
    val subtitle: String
) {
    GRID_REVEAL("Grid Reveal", "Organic BFS cluster tile flood"),
    NESTED_ZOOM_BLUR("Zoom Blur", "Nested zoom-through radial blur"),
    JIGSAW_DUOTONE("Jigsaw Duotone", "Interlocking puzzle & palette shift")
}

enum class FrameStyle(val displayName: String) {
    FULL_BLEED("Full"),
    ROUNDED_SQUIRCLE("Squircle"),
    POLAROID("Polaroid")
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
    val holdFrames: Int,
    val minutes: Long
) {
    FAST(
        displayName = "Fast (~2s)",
        shortLabel = "2s",
        flipIntervalMs = 160,
        transitionFrames = 5,
        holdFrames = 7,
        minutes = 15L
    ),
    BALANCED(
        displayName = "Balanced (~4s)",
        shortLabel = "4s",
        flipIntervalMs = 240,
        transitionFrames = 5,
        holdFrames = 11,
        minutes = 15L
    ),
    RELAXED(
        displayName = "Relaxed (~6s)",
        shortLabel = "6s",
        flipIntervalMs = 340,
        transitionFrames = 4,
        holdFrames = 13,
        minutes = 15L
    )
}

data class WidgetConfig(
    val widgetId: Int,
    val photoUris: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val effect: TransitionEffect = TransitionEffect.GRID_REVEAL,
    val frameStyle: FrameStyle = FrameStyle.ROUNDED_SQUIRCLE,
    val photoFilter: PhotoFilter = PhotoFilter.ORIGINAL,
    val captionText: String = "",
    val showExifDate: Boolean = true,
    val interval: RefreshInterval = RefreshInterval.BALANCED
) {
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
