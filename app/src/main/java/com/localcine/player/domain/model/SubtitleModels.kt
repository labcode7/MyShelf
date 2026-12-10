package com.localcine.player.domain.model

enum class SubtitleSource(val id: String, val displayName: String) {
    OPENSUBTITLES("opensubtitles", "OpenSubtitles"),
    SUBDL("subdl", "SubDL"),
    PODNAPISI("podnapisi", "Podnapisi"),
    YIFY("yify", "YIFY Subtitles"),
    LOCAL_SIDECAR("local_sidecar", "Local File"),
    EMBEDDED("embedded", "Embedded Track")
}

data class SubtitleSearchQuery(
    val title: String,
    val year: Int? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val season: Int? = null,
    val episode: Int? = null,
    val tmdbId: Long? = null,
    val imdbId: String? = null,
    val fileName: String? = null,
    val movieHash: String? = null,
    val fileSizeBytes: Long? = null,
    val languages: List<String> = listOf("ar", "en")
)

data class SubtitleCandidate(
    val id: String,
    val source: SubtitleSource,
    val releaseName: String,
    val languageCode: String,
    val languageLabel: String,
    val format: String = "srt",
    val downloadCount: Int = 0,
    val rating: Double = 0.0,
    val isHashMatched: Boolean = false,
    val isHearingImpaired: Boolean = false,
    val downloadKey: String,
    val pageUrl: String? = null
)

data class LocalSubtitleTrack(
    val id: Long,
    val videoId: Long,
    val filePath: String,
    val originalBackupPath: String?,
    val languageCode: String,
    val label: String,
    val source: SubtitleSource,
    val format: String,
    val offsetMs: Long,
    val isAiSynced: Boolean,
    val isActive: Boolean
)

data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SubtitleSyncAnchor(
    val cueIndex: Int,
    val originalStartMs: Long,
    val detectedAudioStartMs: Long,
    val confidence: Float,
    val matchedText: String = ""
)

enum class AlignmentMode {
    CONSTANT_OFFSET,
    LINEAR_DRIFT,
    PIECEWISE_NONLINEAR
}

data class SubtitleSyncResult(
    val alignedTrack: LocalSubtitleTrack,
    val alignmentMode: AlignmentMode,
    val averageShiftMs: Long,
    val driftRatePercent: Double,
    val anchors: List<SubtitleSyncAnchor>,
    val summary: String
)

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 20f,
    val bottomPaddingFraction: Float = 0.08f,
    val backgroundOpacity: Float = 0.55f,
    val showBackgroundBox: Boolean = true,
    val textColorHex: Long = 0xFFFFFFFFL,
    val boldText: Boolean = false
)

sealed interface AiSyncState {
    data object Idle : AiSyncState
    data class Running(val stage: String) : AiSyncState
    data class Success(val result: SubtitleSyncResult) : AiSyncState
    data class Error(val message: String) : AiSyncState
}
