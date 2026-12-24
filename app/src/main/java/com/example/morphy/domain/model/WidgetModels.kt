package com.example.morphy.domain.model

enum class TransitionEffect(
    val displayName: String,
    val subtitle: String
) {
    PHOTO("Still", "One photo at a time, no animation"),
    DISSOLVE("Dissolve", "A slow, soft crossfade"),
    GRID_REVEAL("Tiles", "Small tiles spread across the photo"),
    JIGSAW_DUOTONE("Jigsaw", "Two-tone puzzle pieces lock into place"),
    NESTED_ZOOM_BLUR("Zoom", "Dive through one photo into the next"),
    IRIS("Iris", "The next photo opens from the centre"),
    BLINDS("Blinds", "Slats sweep across one by one")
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

/** Length of one animated photo cycle: a hold on the photo followed by its transition. */
enum class RefreshInterval(
    val displayName: String,
    val shortLabel: String,
    val flipIntervalMs: Int,
    val transitionFrames: Int
) {
    FAST("Quick", "2s", flipIntervalMs = 40, transitionFrames = 50),
    BALANCED("Steady", "3s", flipIntervalMs = 40, transitionFrames = 75),
    RELAXED("Slow", "4s", flipIntervalMs = 40, transitionFrames = 100);

    val cycleMs: Int get() = flipIntervalMs * transitionFrames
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
