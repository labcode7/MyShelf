package com.localcine.player.domain.subtitle

import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSearchQuery
import com.localcine.player.domain.model.SubtitleSource
import java.io.File

/**
 * Modular subtitle provider abstraction.
 * New subtitle sources (OpenSubtitles, SubDL, Podnapisi, YIFY, etc.) plug in via Hilt @IntoSet.
 */
interface SubtitleProvider {
    val source: SubtitleSource
    val displayName: String
    val requiresApiKey: Boolean

    suspend fun isConfigured(): Boolean

    suspend fun search(query: SubtitleSearchQuery): List<SubtitleCandidate>

    /**
     * Downloads the selected subtitle candidate and writes an extracted `.srt`/`.ass`/`.vtt` file to [destinationDir].
     * Returns the saved local [File] on success.
     */
    suspend fun download(candidate: SubtitleCandidate, destinationDir: File, baseFileName: String): File
}
