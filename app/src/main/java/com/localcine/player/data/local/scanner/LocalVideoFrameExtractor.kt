package com.localcine.player.data.local.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class LocalVideoProbeResult(
    val durationMs: Long,
    val framePath: String?
)

/**
 * Extracts a genuine wide video frame from a local video file and compresses it as a lightweight
 * WebP in app cache so wide hero/backdrop banners never fall back to stretching portrait posters.
 */
@Singleton
class LocalVideoFrameExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun extractFrameAndDuration(
        videoId: Long,
        uriString: String,
        knownDurationMs: Long
    ): LocalVideoProbeResult = withContext(Dispatchers.IO) {
        val framesDir = File(context.cacheDir, "video_frames").apply { mkdirs() }
        val outFile = File(framesDir, "frame_${videoId}.webp")
        if (outFile.exists() && outFile.length() > 0L && knownDurationMs > 0L) {
            return@withContext LocalVideoProbeResult(
                durationMs = knownDurationMs,
                framePath = outFile.absolutePath
            )
        }

        val retriever = MediaMetadataRetriever()
        var resolvedDuration = knownDurationMs
        var savedPath: String? = outFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath

        try {
            retriever.setDataSource(context, Uri.parse(uriString))
            if (resolvedDuration <= 0L) {
                resolvedDuration = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
            }

            if (savedPath == null) {
                val targetUs = if (resolvedDuration > 15_000L) {
                    (resolvedDuration * 150L).coerceAtMost(120_000_000L) // ~15% in, capped at 2 min
                } else {
                    1_000_000L
                }
                val rawBitmap = retriever.getFrameAtTime(
                    targetUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

                if (rawBitmap != null) {
                    val scaled = scaleToMaxWidth(rawBitmap, maxWidth = 960)
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    FileOutputStream(outFile).use { fos ->
                        scaled.compress(format, 78, fos)
                    }
                    if (scaled !== rawBitmap) scaled.recycle()
                    rawBitmap.recycle()
                    if (outFile.exists() && outFile.length() > 0L) {
                        savedPath = outFile.absolutePath
                    }
                }
            }
        } catch (_: Throwable) {
            // Unreadable or DRM-protected local container — fail silently so playback/scan never blocks
        } finally {
            runCatching { retriever.release() }
        }

        LocalVideoProbeResult(durationMs = resolvedDuration, framePath = savedPath)
    }

    private fun scaleToMaxWidth(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth || source.width <= 0 || source.height <= 0) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
    }
}
