package com.ons.audioplayer.data

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.ons.audioplayer.model.Track
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

sealed interface FileOperationResult {
    data object Success : FileOperationResult
    data class NeedsUserConsent(val intentSender: IntentSender) : FileOperationResult
    data class Failure(val reason: String) : FileOperationResult
}

/**
 * Pure-Kotlin ID3v2.3 tag updater that writes UTF-16 (with BOM) TIT2, TPE1, and TALB frames
 * while preserving existing embedded frames such as APIC (album art) and USLT (lyrics).
 */
object Id3TagWriter {

    private val replacedFrames = setOf("TIT2", "TPE1", "TALB")

    fun updateMp3Bytes(
        originalBytes: ByteArray,
        title: String,
        artist: String,
        album: String,
    ): ByteArray {
        val preservedFrames = mutableListOf<ByteArray>()
        var audioStartOffset = 0

        if (originalBytes.size >= 10 &&
            originalBytes[0] == 'I'.code.toByte() &&
            originalBytes[1] == 'D'.code.toByte() &&
            originalBytes[2] == '3'.code.toByte()
        ) {
            val majorVersion = originalBytes[3].toInt() and 0xFF
            val flags = originalBytes[5].toInt() and 0xFF
            val tagSize = decodeSyncSafeInt(originalBytes, 6)
            val tagEnd = (10 + tagSize).coerceAtMost(originalBytes.size)
            audioStartOffset = tagEnd

            if (majorVersion == 3 || majorVersion == 4) {
                var offset = 10
                if ((flags and 0x40) != 0 && offset + 4 <= tagEnd) {
                    val extSize = if (majorVersion == 4) {
                        decodeSyncSafeInt(originalBytes, offset)
                    } else {
                        decodeBigEndianInt(originalBytes, offset) + 4
                    }
                    offset += extSize.coerceAtLeast(4)
                }
                while (offset + 10 <= tagEnd) {
                    if (originalBytes[offset].toInt() == 0) break
                    val frameId = String(originalBytes, offset, 4, StandardCharsets.ISO_8859_1)
                    val frameSize = if (majorVersion == 4) {
                        decodeSyncSafeInt(originalBytes, offset + 4)
                    } else {
                        decodeBigEndianInt(originalBytes, offset + 4)
                    }
                    val frameFlags0 = originalBytes[offset + 8]
                    val frameFlags1 = originalBytes[offset + 9]
                    offset += 10
                    if (frameSize <= 0 || offset + frameSize > tagEnd) break

                    if (frameId !in replacedFrames && frameId.all { it in 'A'..'Z' || it in '0'..'9' }) {
                        if (majorVersion == 4) {
                            val flags1Int = frameFlags1.toInt() and 0xFF
                            // Skip v2.4 frames using unsynchronisation (0x02), encryption (0x04), or compression (0x08)
                            if ((flags1Int and 0x0E) == 0) {
                                val payloadStart = if ((flags1Int and 0x01) != 0) offset + 4 else offset
                                if (payloadStart < offset + frameSize) {
                                    val framePayload = originalBytes.copyOfRange(payloadStart, offset + frameSize)
                                    preservedFrames.add(buildRawFrameV23(frameId, framePayload, 0, 0))
                                }
                            }
                        } else {
                            val framePayload = originalBytes.copyOfRange(offset, offset + frameSize)
                            preservedFrames.add(buildRawFrameV23(frameId, framePayload, frameFlags0, frameFlags1))
                        }
                    }
                    offset += frameSize
                }
            }
        }

        val bodyOut = ByteArrayOutputStream()
        bodyOut.write(buildUtf16TextFrame("TIT2", title))
        bodyOut.write(buildUtf16TextFrame("TPE1", artist))
        bodyOut.write(buildUtf16TextFrame("TALB", album))
        preservedFrames.forEach { bodyOut.write(it) }

        val tagBody = bodyOut.toByteArray()
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = 3 // ID3v2.3 for maximum Arabic/Android compatibility
        header[4] = 0
        header[5] = 0
        encodeSyncSafeInt(tagBody.size, header, 6)

        val audioLength = (originalBytes.size - audioStartOffset).coerceAtLeast(0)
        val result = ByteArray(10 + tagBody.size + audioLength)
        System.arraycopy(header, 0, result, 0, 10)
        System.arraycopy(tagBody, 0, result, 10, tagBody.size)
        if (audioLength > 0) {
            System.arraycopy(originalBytes, audioStartOffset, result, 10 + tagBody.size, audioLength)
        }
        return result
    }

    private fun buildUtf16TextFrame(frameId: String, value: String): ByteArray {
        val textBytes = value.toByteArray(StandardCharsets.UTF_16LE)
        // Encoding 0x01 (UTF-16 with BOM) + BOM (0xFF 0xFE) + UTF-16LE bytes
        val payload = ByteArray(3 + textBytes.size)
        payload[0] = 0x01
        payload[1] = 0xFF.toByte()
        payload[2] = 0xFE.toByte()
        System.arraycopy(textBytes, 0, payload, 3, textBytes.size)
        return buildRawFrameV23(frameId, payload, 0, 0)
    }

    private fun buildRawFrameV23(
        frameId: String,
        payload: ByteArray,
        flag0: Byte,
        flag1: Byte,
    ): ByteArray {
        val frame = ByteArray(10 + payload.size)
        val idBytes = frameId.toByteArray(StandardCharsets.ISO_8859_1)
        System.arraycopy(idBytes, 0, frame, 0, 4)
        frame[4] = ((payload.size shr 24) and 0xFF).toByte()
        frame[5] = ((payload.size shr 16) and 0xFF).toByte()
        frame[6] = ((payload.size shr 8) and 0xFF).toByte()
        frame[7] = (payload.size and 0xFF).toByte()
        frame[8] = flag0
        frame[9] = flag1
        System.arraycopy(payload, 0, frame, 10, payload.size)
        return frame
    }

    private fun decodeSyncSafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun encodeSyncSafeInt(value: Int, target: ByteArray, offset: Int) {
        target[offset] = ((value shr 21) and 0x7F).toByte()
        target[offset + 1] = ((value shr 14) and 0x7F).toByte()
        target[offset + 2] = ((value shr 7) and 0x7F).toByte()
        target[offset + 3] = (value and 0x7F).toByte()
    }

    private fun decodeBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}

class AudioFileEditor(private val context: Context) {

    fun requestDeleteTracks(tracks: List<Track>): FileOperationResult {
        if (tracks.isEmpty()) return FileOperationResult.Success

        val mediaStoreUris = mutableListOf<Uri>()
        val safTracks = mutableListOf<Track>()

        tracks.forEach { track ->
            val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return@forEach
            if (track.id.startsWith("ms_")) {
                mediaStoreUris.add(uri)
            } else {
                safTracks.add(track)
            }
        }

        // Delete any SAF files directly first
        safTracks.forEach { track ->
            runCatching {
                val uri = Uri.parse(track.uri)
                DocumentFile.fromSingleUri(context, uri)?.delete()
            }
        }

        if (mediaStoreUris.isEmpty()) {
            return FileOperationResult.Success
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, mediaStoreUris)
                FileOperationResult.NeedsUserConsent(pendingIntent.intentSender)
            }.getOrElse { e ->
                FileOperationResult.Failure(e.message ?: "Delete request failed")
            }
        } else {
            try {
                mediaStoreUris.forEach { uri ->
                    context.contentResolver.delete(uri, null, null)
                }
                FileOperationResult.Success
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    FileOperationResult.NeedsUserConsent(e.userAction.actionIntent.intentSender)
                } else {
                    FileOperationResult.Failure(e.message ?: "Permission denied")
                }
            }
        }
    }

    fun requestWriteConsentIfNeeded(track: Track): IntentSender? {
        if (!track.id.startsWith("ms_")) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return null
            return runCatching {
                MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
            }.getOrNull()
        }
        return null
    }

    fun applyRenameAndMetadata(
        track: Track,
        newBaseFileName: String,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
    ): FileOperationResult {
        val uri = runCatching { Uri.parse(track.uri) }.getOrNull()
            ?: return FileOperationResult.Failure("Invalid URI")

        val sanitizedBase = sanitizeFileName(newBaseFileName)
        val ext = extractExtension(track)

        return try {
            // 1. Update ID3v2.3 tags inside MP3 files when writable
            val isMp3 = ext.equals("mp3", ignoreCase = true) ||
                track.mimeType?.contains("mpeg", ignoreCase = true) == true
            if (isMp3) {
                runCatching {
                    val originalBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (originalBytes != null && originalBytes.size <= 45 * 1024 * 1024) {
                        val updatedBytes = Id3TagWriter.updateMp3Bytes(
                            originalBytes = originalBytes,
                            title = newTitle.trim(),
                            artist = newArtist.trim(),
                            album = newAlbum.trim(),
                        )
                        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "wt") }.getOrNull()
                            ?: context.contentResolver.openFileDescriptor(uri, "rw")
                        pfd?.use { descriptor ->
                            FileOutputStream(descriptor.fileDescriptor).use { out ->
                                out.channel.position(0L)
                                out.write(updatedBytes)
                                out.channel.truncate(updatedBytes.size.toLong())
                                out.flush()
                            }
                        }
                    }
                }
            }

            // 2. Rename & update MediaStore or SAF file
            if (track.id.startsWith("ms_")) {
                val values = ContentValues().apply {
                    if (sanitizedBase.isNotEmpty()) {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, "$sanitizedBase.$ext")
                    }
                    put(MediaStore.Audio.Media.TITLE, newTitle.trim())
                    put(MediaStore.Audio.Media.ARTIST, newArtist.trim())
                    put(MediaStore.Audio.Media.ALBUM, newAlbum.trim())
                }
                context.contentResolver.update(uri, values, null, null)
                track.filePath?.let { oldPath ->
                    val parent = File(oldPath).parentFile
                    val newPath = if (parent != null && sanitizedBase.isNotEmpty()) {
                        File(parent, "$sanitizedBase.$ext").absolutePath
                    } else {
                        oldPath
                    }
                    MediaScannerConnection.scanFile(context, arrayOf(newPath), null, null)
                }
            } else {
                if (sanitizedBase.isNotEmpty()) {
                    DocumentFile.fromSingleUri(context, uri)?.renameTo("$sanitizedBase.$ext")
                }
            }

            FileOperationResult.Success
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                FileOperationResult.NeedsUserConsent(e.userAction.actionIntent.intentSender)
            } else {
                FileOperationResult.Failure(e.message ?: "Write permission denied")
            }
        } catch (e: Exception) {
            FileOperationResult.Failure(e.message ?: "Edit failed")
        }
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            return raw.trim()
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .trim('.')
        }

        fun extractExtension(track: Track): String {
            val fromPath = track.filePath?.substringAfterLast('.', "")
            if (!fromPath.isNullOrBlank() && fromPath.length <= 5) return fromPath.lowercase()
            return when {
                track.mimeType?.contains("mp4", true) == true -> "m4a"
                track.mimeType?.contains("wav", true) == true -> "wav"
                track.mimeType?.contains("flac", true) == true -> "flac"
                track.mimeType?.contains("ogg", true) == true -> "ogg"
                else -> "mp3"
            }
        }

        fun extractBaseFileName(track: Track): String {
            val fromPath = track.filePath?.let { File(it).nameWithoutExtension }
            return fromPath?.takeIf { it.isNotBlank() } ?: track.title
        }
    }
}
