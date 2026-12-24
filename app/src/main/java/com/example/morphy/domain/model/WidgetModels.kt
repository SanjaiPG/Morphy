package com.example.morphy.domain.model

enum class TransitionEffect(
    val displayName: String,
    val subtitle: String
) {
    PHOTO("Still", "One photo at a time, no animation"),
    DISSOLVE("Dissolve", "A slow, soft crossfade"),
    FLIP("Flip", "Turns over like a playing card"),
    FALL("Unhooked", "Swings loose from one corner, then drops off the wall"),
    RAIN("Rain", "Strips drop in and bounce into place"),
    SWARM("Swarm", "Spinning tiles fly in and find their spot"),
    JELLY("Jelly", "Squashes, stretches and wobbles still"),
    WHIRL("Whirl", "Spins down the drain, spins back as another"),
    GLITCH("Glitch", "Jumps and tears like a bad signal"),
    TV("TV off", "Collapses to a line, then switches back on"),
    GRID_REVEAL("Tiles", "Pops in square by square"),
    BLINDS("Blinds", "Slats open one after another")
}

enum class FrameStyle(val displayName: String) {
    FULL_BLEED("Full"),
    ROUNDED_SQUIRCLE("Rounded"),
    CIRCLE("Circle"),
    PRINT("Print")
}

enum class PhotoFilter(val displayName: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    FILM_CONTRAST("Film"),
    FADED("Faded"),
    COOL("Cool"),
    VINTAGE_SEPIA("Sepia"),
    MONOCHROME_BW("B&W")
}

/** How long an animated widget rests on each photo. The widget_*.xml layouts repeat these values. */
enum class RefreshInterval(val displayName: String, val holdMs: Long) {
    FAST("4 sec", 4_000L),
    BALANCED("8 sec", 8_000L),
    RELAXED("20 sec", 20_000L)
}

/** How often a [TransitionEffect.PHOTO] widget moves on by itself. WorkManager's floor is 15 minutes. */
enum class RotationInterval(val displayName: String, val minutes: Long) {
    QUARTER_HOUR("15 min", 15L),
    HOURLY("1 hour", 60L),
    SIX_HOURS("6 hours", 360L),
    DAILY("Daily", 1440L)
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
    val interval: RefreshInterval = RefreshInterval.BALANCED,
    val rotation: RotationInterval = RotationInterval.QUARTER_HOUR
) {
    val isAnimated: Boolean get() = effect != TransitionEffect.PHOTO

    /** The chosen album exists but holds nothing we are allowed to read. */
    val isAlbumUnreadable: Boolean get() = bucketId != null && photoUris.isEmpty()

    fun orderedPhotos(): List<String> =
        if (shufflePhotos) {
            photoUris.shuffled(kotlin.random.Random(widgetId.toLong() * 31 + (bucketId ?: 0L)))
        } else {
            photoUris
        }

    /** What is actually shown: the user's photos, or the built-in scenes when none are chosen. */
    fun displayPhotos(): List<String> = when {
        photoUris.isNotEmpty() -> orderedPhotos()
        bucketId == null -> SAMPLE_URIS
        else -> emptyList()
    }

    companion object {
        const val STUDIO_DEFAULT_WIDGET_ID = -1

        val SAMPLE_URIS = listOf(
            "sample://aurora",
            "sample://sunset",
            "sample://alpine"
        )
    }
}
