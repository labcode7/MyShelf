package com.localcine.player.domain.model

enum class SkipSegmentType(val wireName: String, val displayLabel: String) {
    INTRO("intro", "Skip Intro"),
    CREDITS("credits", "Skip Credits"),
    RECAP("recap", "Skip Recap")
}

enum class SkipProviderSource(val id: String, val displayName: String) {
    INTRODB("introdb", "IntroDB Community API"),
    CUSTOM_API("custom_api", "Custom Segment API"),
    GEMINI_AI("gemini_ai", "Gemini AI Detector"),
    LOCAL_CHAPTERS("local_chapters", "Local Chapters")
}

data class SkipSegment(
    val id: Long = 0L,
    val videoId: Long,
    val tmdbId: Long? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val type: SkipSegmentType,
    val startMs: Long,
    val endMs: Long,
    val source: SkipProviderSource,
    val confidence: Float = 1.0f
) {
    fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs
}

data class SkipSegmentQuery(
    val videoId: Long,
    val videoUri: String,
    val mediaType: MediaType,
    val title: String,
    val tmdbId: Long?,
    val imdbId: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val durationMs: Long
)
