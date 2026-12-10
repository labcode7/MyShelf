package com.localcine.player.data.remote.subtitle

import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Safely extracts subtitle files (.srt, .ass, .vtt) from downloaded subtitle archives,
 * or saves plain text subtitle payloads directly. Guards against Zip-Slip path traversal.
 */
object ZipSubtitleExtractor {

    private val subtitleExtensions = listOf("srt", "ass", "vtt")

    fun savePayloadToFile(
        payload: ByteArray,
        destinationDir: File,
        baseFileName: String,
        preferredExtension: String = "srt"
    ): File {
        destinationDir.mkdirs()
        val isZip = payload.size >= 4 &&
            payload[0] == 0x50.toByte() &&
            payload[1] == 0x4B.toByte()

        if (!isZip) {
            val safeName = sanitizeFilename("${baseFileName}.$preferredExtension")
            val outFile = File(destinationDir, safeName)
            outFile.writeBytes(payload)
            return outFile
        }

        val canonicalDestDir = destinationDir.canonicalPath + File.separator
        ZipInputStream(ByteArrayInputStream(payload)).use { zis ->
            var bestEntryBytes: ByteArray? = null
            var bestExt = preferredExtension

            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val entryName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    val ext = entryName.substringAfterLast('.', "").lowercase()
                    if (ext in subtitleExtensions) {
                        val content = zis.readBytes()
                        // Prefer .srt over .ass/.vtt if multiple files are present in archive
                        if (bestEntryBytes == null || (ext == "srt" && bestExt != "srt")) {
                            bestEntryBytes = content
                            bestExt = ext
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }

            val bytes = bestEntryBytes
                ?: error("Downloaded archive did not contain a supported .srt/.ass/.vtt subtitle file.")
            val target = File(destinationDir, sanitizeFilename("$baseFileName.$bestExt"))
            check(target.canonicalPath.startsWith(canonicalDestDir)) {
                "Blocked unsafe subtitle file path: ${target.path}"
            }
            target.writeBytes(bytes)
            return target
        }
    }

    private fun sanitizeFilename(name: String): String {
        return name.replace(Regex("""[\\/:*?"<>|]"""), "_")
    }
}
