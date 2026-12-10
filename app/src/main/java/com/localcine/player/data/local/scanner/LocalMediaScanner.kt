package com.localcine.player.data.local.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.localcine.player.domain.model.LocalVideoItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ScannedSidecarSubtitle(
    val uriOrPath: String,
    val fileName: String,
    val languageCode: String,
    val format: String
)

data class ScannedLocalVideo(
    val uri: String,
    val filePath: String?,
    val fileName: String,
    val parentFolderName: String?,
    val storageLocation: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val sidecarSubtitles: List<ScannedSidecarSubtitle>
)

/**
 * Strictly on-device video scanner using Android MediaStore (internal + SD card volumes)
 * and user-picked SAF local folders (ACTION_OPEN_DOCUMENT_TREE with persisted permissions).
 * Zero remote media servers, zero LAN shares (no SMB/WebDAV/DLNA).
 */
@Singleton
class LocalMediaScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun hasMediaPermission(): Boolean {
        return hasFullVideoPermission() || hasPartialVisualPermission()
    }

    fun hasFullVideoPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun hasPartialVisualPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun scanAll(
        safFolderUris: List<String>,
        scanSelectedFoldersOnly: Boolean = false,
        onVideoDiscovered: ((Int) -> Unit)? = null
    ): List<ScannedLocalVideo> {
        val results = LinkedHashMap<String, ScannedLocalVideo>()

        val shouldScanMediaStore = !scanSelectedFoldersOnly || safFolderUris.isEmpty()
        if (shouldScanMediaStore && hasMediaPermission()) {
            scanMediaStore { item ->
                val dedupeKey = item.filePath?.takeIf { it.isNotBlank() } ?: item.uri
                results[dedupeKey] = item
                onVideoDiscovered?.invoke(results.size)
            }
        }

        safFolderUris.forEach { uriString ->
            runCatching {
                val treeUri = Uri.parse(uriString)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (rootDoc != null && rootDoc.exists() && rootDoc.isDirectory) {
                    val storageLoc = detectSafStorageLocation(uriString)
                    traverseSafDirectory(
                        dir = rootDoc,
                        parentName = rootDoc.name ?: "Local Folder",
                        storageLocation = storageLoc,
                        sink = results,
                        onDiscovered = { onVideoDiscovered?.invoke(results.size) }
                    )
                }
            }
        }

        return results.values.toList()
    }

    private fun scanMediaStore(onItem: (ScannedLocalVideo) -> Unit) {
        val queryUris: List<Pair<Uri, String?>> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val volumes = runCatching { MediaStore.getExternalVolumeNames(context) }
                .getOrDefault(setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY))
            if (volumes.isEmpty()) {
                listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI to MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                volumes.map { vol -> MediaStore.Video.Media.getContentUri(vol) to vol }
            }
        } else {
            listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI to null)
        }

        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
            projectionList.add(MediaStore.Video.Media.VOLUME_NAME)
        }
        val projection = projectionList.toTypedArray()
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        for ((collectionUri, fallbackVolume) in queryUris) {
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    projection,
                    null,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                    val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                    val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                    } else -1
                    val volCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.VOLUME_NAME)
                    } else -1

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                        val isVideo = (mime?.startsWith("video/", ignoreCase = true) == true) ||
                            isSupportedVideoFilename(name)
                        if (!isVideo) continue

                        val fileSize = cursor.getLong(sizeCol)
                        if (fileSize <= 0L) continue

                        val contentUri = ContentUris.withAppendedId(collectionUri, id)
                        val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                        val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                        val volumeName = (if (volCol >= 0) cursor.getString(volCol) else null) ?: fallbackVolume

                        val parentFile = filePath?.let { File(it).parentFile }
                        val folderName = bucketName?.takeIf { it.isNotBlank() }
                            ?: relPath?.trim('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                            ?: parentFile?.name
                            ?: "Videos"

                        val storageLocation = detectMediaStoreStorageLocation(volumeName, filePath)
                        val sidecars = if (parentFile != null && parentFile.canRead()) {
                            findLocalFileSidecars(parentFile, name)
                        } else {
                            emptyList()
                        }

                        onItem(
                            ScannedLocalVideo(
                                uri = contentUri.toString(),
                                filePath = filePath,
                                fileName = name,
                                parentFolderName = folderName,
                                storageLocation = storageLocation,
                                fileSizeBytes = fileSize,
                                durationMs = cursor.getLong(durationCol).coerceAtLeast(0L),
                                dateAddedSec = cursor.getLong(dateCol).coerceAtLeast(0L),
                                sidecarSubtitles = sidecars
                            )
                        )
                    }
                }
            }
        }
    }

    private fun detectMediaStoreStorageLocation(volumeName: String?, filePath: String?): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !volumeName.isNullOrBlank() &&
            volumeName != MediaStore.VOLUME_EXTERNAL_PRIMARY
        ) {
            return LocalVideoItem.STORAGE_SD
        }
        if (!filePath.isNullOrBlank() &&
            !filePath.startsWith("/storage/emulated/0") &&
            !filePath.startsWith("/sdcard") &&
            filePath.startsWith("/storage/")
        ) {
            return LocalVideoItem.STORAGE_SD
        }
        return LocalVideoItem.STORAGE_DEVICE
    }

    private fun detectSafStorageLocation(treeUriString: String): String {
        val decoded = Uri.decode(treeUriString)
        return if (decoded.contains("primary:", ignoreCase = true)) {
            LocalVideoItem.STORAGE_DEVICE
        } else {
            LocalVideoItem.STORAGE_SD
        }
    }

    private fun traverseSafDirectory(
        dir: DocumentFile,
        parentName: String?,
        storageLocation: String,
        sink: MutableMap<String, ScannedLocalVideo>,
        onDiscovered: () -> Unit
    ) {
        val children = dir.listFiles()
        val subtitleFiles = children.filter { file ->
            val name = file.name ?: return@filter false
            file.isFile && isSupportedSubtitleFilename(name)
        }

        for (child in children) {
            if (child.isDirectory) {
                traverseSafDirectory(
                    dir = child,
                    parentName = child.name ?: parentName,
                    storageLocation = storageLocation,
                    sink = sink,
                    onDiscovered = onDiscovered
                )
            } else if (child.isFile) {
                val name = child.name ?: continue
                val mime = child.type
                val isVideo = (mime?.startsWith("video/", ignoreCase = true) == true) ||
                    isSupportedVideoFilename(name)
                if (!isVideo) continue
                val size = child.length()
                if (size <= 0L) continue

                val baseName = name.substringBeforeLast('.')
                val matchedSidecars = subtitleFiles.mapNotNull { subDoc ->
                    val subName = subDoc.name ?: return@mapNotNull null
                    if (!subName.startsWith(baseName, ignoreCase = true)) return@mapNotNull null
                    val ext = subName.substringAfterLast('.', "srt").lowercase()
                    val lang = inferLanguageCode(baseName, subName)
                    ScannedSidecarSubtitle(
                        uriOrPath = subDoc.uri.toString(),
                        fileName = subName,
                        languageCode = lang,
                        format = ext
                    )
                }

                val item = ScannedLocalVideo(
                    uri = child.uri.toString(),
                    filePath = null,
                    fileName = name,
                    parentFolderName = parentName,
                    storageLocation = storageLocation,
                    fileSizeBytes = size,
                    durationMs = 0L,
                    dateAddedSec = (child.lastModified() / 1000L).coerceAtLeast(0L),
                    sidecarSubtitles = matchedSidecars
                )
                if (!sink.containsKey(item.uri)) {
                    sink[item.uri] = item
                    onDiscovered()
                }
            }
        }
    }

    private fun findLocalFileSidecars(directory: File, videoFileName: String): List<ScannedSidecarSubtitle> {
        val baseName = videoFileName.substringBeforeLast('.')
        val files = directory.listFiles() ?: return emptyList()
        return files.mapNotNull { file ->
            if (!file.isFile || !isSupportedSubtitleFilename(file.name)) return@mapNotNull null
            if (!file.name.startsWith(baseName, ignoreCase = true)) return@mapNotNull null
            val ext = file.extension.lowercase()
            ScannedSidecarSubtitle(
                uriOrPath = file.absolutePath,
                fileName = file.name,
                languageCode = inferLanguageCode(baseName, file.name),
                format = ext
            )
        }
    }

    private fun inferLanguageCode(videoBaseName: String, subtitleFileName: String): String {
        val suffix = subtitleFileName
            .removePrefix(videoBaseName)
            .substringBeforeLast('.')
            .trim('.', '-', '_', ' ')
            .lowercase()
        return when {
            suffix in setOf("ar", "ara", "arabic") -> "ar"
            suffix in setOf("en", "eng", "english") -> "en"
            suffix in setOf("fr", "fre", "french") -> "fr"
            suffix in setOf("es", "spa", "spanish") -> "es"
            suffix.length in 2..3 -> suffix
            else -> "und"
        }
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "3gp")
        private val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "vtt")

        fun isSupportedVideoFilename(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in VIDEO_EXTENSIONS
        }

        fun isSupportedSubtitleFilename(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in SUBTITLE_EXTENSIONS
        }
    }
}
