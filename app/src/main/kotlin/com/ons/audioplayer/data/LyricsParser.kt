package com.ons.audioplayer.data

import com.ons.audioplayer.model.LyricLine
import com.ons.audioplayer.model.LyricsContent
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object LyricsParser {

    private val timestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val metadataTagRegex = Regex("""^\[(ti|ar|al|by|offset|re|ve):.*]$""", RegexOption.IGNORE_CASE)

    /**
     * Parses LRC synchronized lyrics or plain text lyrics into a [LyricsContent].
     */
    fun parse(rawText: String, sourceLabel: String = ""): LyricsContent {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            return LyricsContent(rawText = "", lines = emptyList(), isSynced = false, sourceLabel = sourceLabel)
        }

        val syncedEntries = mutableListOf<LyricLine>()
        val plainEntries = mutableListOf<LyricLine>()

        cleaned.lines().forEach { originalLine ->
            val trimmed = originalLine.trim()
            if (trimmed.isEmpty() || metadataTagRegex.matches(trimmed)) return@forEach

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricText = trimmed.replace(timestampRegex, "").trim()
                if (lyricText.isNotEmpty()) {
                    matches.forEach { match ->
                        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = match.groupValues[3]
                        val millis = when (fracRaw.length) {
                            0 -> 0L
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            else -> fracRaw.take(3).toLongOrNull() ?: 0L
                        }
                        val totalMs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                        syncedEntries.add(LyricLine(timestampMs = totalMs, text = lyricText))
                    }
                }
            } else {
                plainEntries.add(LyricLine(timestampMs = null, text = trimmed))
            }
        }

        return if (syncedEntries.isNotEmpty()) {
            LyricsContent(
                rawText = cleaned,
                lines = syncedEntries.sortedBy { it.timestampMs ?: Long.MAX_VALUE },
                isSynced = true,
                sourceLabel = sourceLabel,
            )
        } else {
            LyricsContent(
                rawText = cleaned,
                lines = plainEntries,
                isSynced = false,
                sourceLabel = sourceLabel,
            )
        }
    }

    /**
     * Returns the index of the currently active synchronized lyric line for [positionMs], or -1.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (index in lines.indices) {
            val ts = lines[index].timestampMs ?: continue
            if (ts <= positionMs + 150L) {
                active = index
            } else {
                break
            }
        }
        return active
    }

    /**
     * Attempts to find a sibling `.lrc` or `.txt` file beside the audio file path.
     */
    fun readSiblingLrcFile(audioFilePath: String?): LyricsContent? {
        if (audioFilePath.isNullOrBlank()) return null
        val audioFile = File(audioFilePath)
        val parent = audioFile.parentFile ?: return null
        val baseName = audioFile.nameWithoutExtension
        val candidates = listOf(
            File(parent, "$baseName.lrc"),
            File(parent, "$baseName.LRC"),
            File(parent, "$baseName.txt"),
        )
        for (candidate in candidates) {
            if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                val text = runCatching { candidate.readText(StandardCharsets.UTF_8) }.getOrNull()
                if (!text.isNullOrBlank()) {
                    return parse(text, sourceLabel = "ملف ${candidate.extension.uppercase()}")
                }
            }
        }
        return null
    }

    /**
     * Pure-Kotlin ID3v2 parser that extracts embedded USLT (unsynchronized lyrics) or SYLT/TXXX lyrics frames.
     */
    fun extractId3Lyrics(inputStream: InputStream): LyricsContent? {
        val header = ByteArray(10)
        if (readFully(inputStream, header) < 10) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }

        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = decodeSyncSafeInt(header, 6)
        if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return null

        val tagBytes = ByteArray(tagSize)
        val bytesRead = readFully(inputStream, tagBytes)
        if (bytesRead <= 0) return null

        return extractId3LyricsFromBytes(tagBytes, bytesRead, majorVersion, flags)
    }

    internal fun extractId3LyricsFromBytes(
        tagBytes: ByteArray,
        length: Int,
        majorVersion: Int,
        flags: Int,
    ): LyricsContent? {
        var offset = 0

        // Skip extended header if present
        if ((flags and 0x40) != 0 && offset + 4 <= length) {
            val extSize = if (majorVersion == 4) {
                decodeSyncSafeInt(tagBytes, offset)
            } else {
                decodeBigEndianInt(tagBytes, offset) + 4
            }
            offset += extSize.coerceAtLeast(4)
        }

        val frameHeaderSize = if (majorVersion == 2) 6 else 10
        while (offset + frameHeaderSize <= length) {
            if (tagBytes[offset].toInt() == 0) break // Padding reached

            val frameId: String
            val frameSize: Int
            if (majorVersion == 2) {
                frameId = String(tagBytes, offset, 3, StandardCharsets.ISO_8859_1)
                frameSize = ((tagBytes[offset + 3].toInt() and 0xFF) shl 16) or
                    ((tagBytes[offset + 4].toInt() and 0xFF) shl 8) or
                    (tagBytes[offset + 5].toInt() and 0xFF)
            } else {
                frameId = String(tagBytes, offset, 4, StandardCharsets.ISO_8859_1)
                frameSize = if (majorVersion == 4) {
                    decodeSyncSafeInt(tagBytes, offset + 4)
                } else {
                    decodeBigEndianInt(tagBytes, offset + 4)
                }
            }

            offset += frameHeaderSize
            if (frameSize <= 0 || offset + frameSize > length) break

            if (frameId == "USLT" || frameId == "ULT") {
                val decoded = decodeUsltFrame(tagBytes, offset, frameSize)
                if (!decoded.isNullOrBlank()) {
                    return parse(decoded, sourceLabel = "مدمجة في الملف (ID3)")
                }
            }
            offset += frameSize
        }
        return null
    }

    private fun decodeUsltFrame(data: ByteArray, start: Int, size: Int): String? {
        // USLT layout: [encoding:1][language:3][contentDescriptor:null-terminated][lyrics]
        if (size < 5) return null
        val encoding = data[start].toInt() and 0xFF
        val bodyStart = start + 4
        val end = start + size

        val isTwoByteNull = encoding == 1 || encoding == 2
        var lyricsStart = bodyStart
        if (isTwoByteNull) {
            while (lyricsStart + 1 < end) {
                if (data[lyricsStart].toInt() == 0 && data[lyricsStart + 1].toInt() == 0) {
                    lyricsStart += 2
                    break
                }
                lyricsStart += 2
            }
        } else {
            while (lyricsStart < end) {
                if (data[lyricsStart].toInt() == 0) {
                    lyricsStart += 1
                    break
                }
                lyricsStart += 1
            }
        }

        if (lyricsStart >= end) return null
        val lyricsLength = end - lyricsStart
        val charset: Charset = when (encoding) {
            0 -> StandardCharsets.ISO_8859_1
            1 -> StandardCharsets.UTF_16
            2 -> StandardCharsets.UTF_16BE
            3 -> StandardCharsets.UTF_8
            else -> StandardCharsets.UTF_8
        }
        return String(data, lyricsStart, lyricsLength, charset).trim('\u0000', '\uFEFF', ' ', '\n', '\r')
    }

    private fun decodeSyncSafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun decodeBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun readFully(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = stream.read(buffer, total, buffer.size - total)
            if (count <= 0) break
            total += count
        }
        return total
    }
}
