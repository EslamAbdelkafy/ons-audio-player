package com.ons.audioplayer.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.ons.audioplayer.model.Track
import java.io.File
import java.security.MessageDigest

class MediaScanner(private val context: Context) {

    private val audioExtensions = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "amr")

    /**
     * Ultra-fast fingerprint query (~5ms) to detect whether MediaStore audio files or imported sources changed
     * since the last scan, avoiding redundant full scans on every app launch.
     */
    fun computeLibraryFingerprint(
        importedSources: List<OnsDatabase.ImportedSource>,
        hideShortClips: Boolean,
        hideWhatsAppAndSystem: Boolean,
    ): String {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        var count = 0
        var maxModified = 0L
        var maxId = 0L
        runCatching {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DATE_MODIFIED,
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'"
            context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                count = cursor.count
                while (cursor.moveToNext()) {
                    if (idCol >= 0) {
                        val id = cursor.getLong(idCol)
                        if (id > maxId) maxId = id
                    }
                    if (modCol >= 0) {
                        val mod = cursor.getLong(modCol)
                        if (mod > maxModified) maxModified = mod
                    }
                }
            }
        }
        val sourcesKey = importedSources.joinToString("|") { it.uri }
        return "v3:$count:$maxId:$maxModified:$hideShortClips:$hideWhatsAppAndSystem:${sha1Short(sourcesKey)}"
    }

    fun scanAllTracks(
        importedSources: List<OnsDatabase.ImportedSource>,
        stats: Map<String, TrackStat>,
        overrides: Map<String, TrackMetadataOverride>,
        hideShortClips: Boolean,
        hideWhatsAppAndSystem: Boolean,
    ): List<Track> {
        val tracksById = LinkedHashMap<String, Track>()

        // 1. Scan Android MediaStore
        scanMediaStore(hideShortClips, hideWhatsAppAndSystem).forEach { track ->
            tracksById[track.id] = attachStatsAndOverrides(track, stats, overrides)
        }

        // 2. Scan imported SAF folders and files
        importedSources.forEach { source ->
            val parsedUri = runCatching { Uri.parse(source.uri) }.getOrNull() ?: return@forEach
            if (source.sourceType == "FOLDER") {
                scanSafFolder(parsedUri, source.displayName, hideShortClips).forEach { track ->
                    if (!tracksById.containsKey(track.id)) {
                        tracksById[track.id] = attachStatsAndOverrides(track, stats, overrides)
                    }
                }
            } else {
                extractSafSingleFile(parsedUri, source.displayName)?.let { track ->
                    if (!tracksById.containsKey(track.id)) {
                        tracksById[track.id] = attachStatsAndOverrides(track, stats, overrides)
                    }
                }
            }
        }

        return tracksById.values.toList()
    }

    private fun attachStatsAndOverrides(
        track: Track,
        stats: Map<String, TrackStat>,
        overrides: Map<String, TrackMetadataOverride>,
    ): Track {
        val st = stats[track.id]
        val ov = overrides[track.id]
        return track.copy(
            title = ov?.title?.takeIf { it.isNotBlank() } ?: track.title,
            artist = ov?.artist?.takeIf { it.isNotBlank() } ?: track.artist,
            album = ov?.album?.takeIf { it.isNotBlank() } ?: track.album,
            isFavorite = st?.isFavorite ?: track.isFavorite,
            playCount = st?.playCount ?: track.playCount,
            lastPlayedAt = st?.lastPlayedAt ?: track.lastPlayedAt,
        )
    }

    private fun scanMediaStore(hideShortClips: Boolean, hideWhatsAppAndSystem: Boolean): List<Track> {
        val result = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
        )

        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'")
        }

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val durationMs = cursor.getLong(durationCol)
                    if (hideShortClips && durationMs < SHORT_CLIP_THRESHOLD_MS) continue

                    val filePath = cursor.getString(dataCol)
                    val folderFile = filePath?.let { File(it).parentFile }
                    val folderName = folderFile?.name ?: "الصوتيات"
                    val folderPath = folderFile?.absolutePath ?: "/"

                    if (hideWhatsAppAndSystem && shouldExcludeSystemOrWhatsApp(filePath, folderPath, folderName)) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                    val displayName = cursor.getString(displayNameCol)?.trim().orEmpty()
                    val title = rawTitle.ifEmpty {
                        displayName.substringBeforeLast('.').ifEmpty { "مقطع صوتي" }
                    }
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.isEmpty() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "غير معروف"
                    } else {
                        rawArtist
                    }
                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val album = if (rawAlbum.isEmpty() || rawAlbum.equals("<unknown>", ignoreCase = true)) {
                        "بدون ألبوم"
                    } else {
                        rawAlbum
                    }

                    val albumId = cursor.getLong(albumIdCol)
                    val cachedArtFile = File(File(context.cacheDir, "artwork"), "ms_$mediaId.jpg")
                    val albumArtUri = when {
                        cachedArtFile.exists() && cachedArtFile.length() > 0L -> Uri.fromFile(cachedArtFile).toString()
                        albumId > 0L -> ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId,
                        ).toString()
                        else -> null
                    }

                    result.add(
                        Track(
                            id = "ms_$mediaId",
                            uri = contentUri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            folderName = folderName,
                            folderPath = folderPath,
                            albumArtUri = albumArtUri,
                            dateAddedSec = cursor.getLong(dateAddedCol),
                            filePath = filePath,
                            mimeType = cursor.getString(mimeCol),
                            sizeBytes = cursor.getLong(sizeCol),
                        ),
                    )
                }
            }
        }
        return result
    }

    private fun scanSafFolder(treeUri: Uri, folderLabel: String, hideShortClips: Boolean): List<Track> {
        val result = mutableListOf<Track>()
        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return result
        val folderName = rootDoc.name ?: folderLabel

        fun walk(dir: DocumentFile, currentFolder: String, depth: Int) {
            if (depth > 4) return
            dir.listFiles().forEach { child ->
                if (child.isDirectory) {
                    walk(child, child.name ?: currentFolder, depth + 1)
                } else if (child.isFile && isAudioDocument(child)) {
                    extractSafTrack(child.uri, child.name, currentFolder, treeUri.toString(), child.length())
                        ?.let { track ->
                            if (!hideShortClips || track.durationMs >= SHORT_CLIP_THRESHOLD_MS) {
                                result.add(track)
                            }
                        }
                }
            }
        }

        walk(rootDoc, folderName, 0)
        return result
    }

    private fun extractSafSingleFile(fileUri: Uri, fallbackName: String): Track? {
        val doc = runCatching { DocumentFile.fromSingleUri(context, fileUri) }.getOrNull()
        val name = doc?.name ?: fallbackName
        val size = doc?.length() ?: 0L
        return extractSafTrack(fileUri, name, "ملفات مستوردة", "imported://files", size)
    }

    private fun extractSafTrack(
        uri: Uri,
        fileName: String?,
        folderName: String,
        folderPath: String,
        sizeBytes: Long,
    ): Track? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: fileName?.substringBeforeLast('.')
                ?: "مقطع مستورد"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "غير معروف"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "ملفات مستوردة"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: context.contentResolver.getType(uri)

            val trackId = "saf_${sha1Short(uri.toString())}"
            val embeddedArt = retriever.embeddedPicture?.let { bytes ->
                saveArtworkBytes(trackId, bytes)
            }

            Track(
                id = trackId,
                uri = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                folderName = folderName,
                folderPath = folderPath,
                albumArtUri = embeddedArt,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                filePath = null,
                mimeType = mime,
                sizeBytes = sizeBytes,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractAndCacheEmbeddedArt(uri: Uri, key: String): String? {
        val artDir = File(context.cacheDir, "artwork").apply { mkdirs() }
        val cachedFile = File(artDir, "$key.jpg")
        if (cachedFile.exists() && cachedFile.length() > 0L) {
            return Uri.fromFile(cachedFile).toString()
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            cachedFile.writeBytes(bytes)
            Uri.fromFile(cachedFile).toString()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveArtworkBytes(key: String, bytes: ByteArray): String? {
        return runCatching {
            val artDir = File(context.cacheDir, "artwork").apply { mkdirs() }
            val file = File(artDir, "$key.jpg")
            file.writeBytes(bytes)
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    private fun isAudioDocument(doc: DocumentFile): Boolean {
        val mime = doc.type.orEmpty()
        if (mime.startsWith("audio/")) return true
        val ext = doc.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in audioExtensions
    }

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val SHORT_CLIP_THRESHOLD_MS = 30_000L

        private val excludedPathFragments = listOf(
            "/whatsapp",
            "whatsapp audio",
            "whatsapp voice notes",
            "whatsapp business",
            "com.whatsapp",
            "/notifications",
            "/ringtones",
            "/alarms",
            "/callrecordings",
            "/call recordings",
            "/call_rec",
            "/android/data/",
            "/miui/sound_recorder/call_rec",
            "/telegram/telegram audio/sent",
        )

        private val excludedFolderNames = setOf(
            "whatsapp audio",
            "whatsapp voice notes",
            "whatsapp business audio",
            "whatsapp business voice notes",
            "sent",
            "private",
            "notifications",
            "ringtones",
            "alarms",
            "callrecordings",
            "call recordings",
            "call_rec",
            "voice notes",
        )

        fun shouldExcludeSystemOrWhatsApp(
            filePath: String?,
            folderPath: String?,
            folderName: String?,
        ): Boolean {
            val normalizedFolder = folderName?.trim()?.lowercase().orEmpty()
            if (normalizedFolder in excludedFolderNames) return true

            val combinedPath = "${filePath.orEmpty()}/${folderPath.orEmpty()}"
                .replace('\\', '/')
                .lowercase()
            return excludedPathFragments.any { fragment -> combinedPath.contains(fragment) }
        }
    }
}
