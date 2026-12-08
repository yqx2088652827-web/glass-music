package com.yinyue.music.data.lyrics

import java.util.Locale

/**
 * Best-effort embedded-lyrics extraction for the local formats the app imports.
 *
 * This parser is intentionally read-only and bounded: it never writes to the source audio and
 * gives up quickly on malformed or unexpectedly large structures instead of throwing.
 */
object EmbeddedLyricsParser {

    private const val MAX_LYRICS_CHARS = 500_000
    private const val MAX_VORBIS_COMMENTS = 4_096

    private val lyricsKeys = setOf(
        "LYRICS",
        "UNSYNCEDLYRICS",
        "UNSYNCED LYRICS",
        "SYNCEDLYRICS",
        "SYNCED LYRICS",
    )

    fun parse(bytes: ByteArray, extension: String): String? {
        if (bytes.size < 8) return null
        val ext = extension.lowercase(Locale.US)
        val result = when {
            ext == "mp3" || startsWith(bytes, "ID3") -> parseId3(bytes)
            ext == "flac" || startsWith(bytes, "fLaC") -> parseFlac(bytes)
            ext == "m4a" || ext == "mp4" || ext == "aac" -> parseMp4(bytes)
            ext == "ogg" || ext == "oga" || ext == "opus" || startsWith(bytes, "OggS") ->
                parseVorbisScan(bytes)
            else -> null
        }
        return result?.clean()
    }

    private fun parseId3(bytes: ByteArray): String? {
        if (
            bytes.size < 10 ||
            bytes[0] != 'I'.code.toByte() ||
            bytes[1] != 'D'.code.toByte() ||
            bytes[2] != '3'.code.toByte()
        ) {
            return null
        }
        val version = bytes[3].toInt() and 0xff
        val flags = bytes[5].toInt() and 0xff
        val tagSize = syncSafe(bytes, 6)
        val tagEnd = minOf(bytes.size, 10 + tagSize)
        var offset = 10
        if (flags and 0x40 != 0) {
            if (version == 4) {
                offset += syncSafe(bytes, offset) + 4
            } else {
                offset += beInt(bytes, offset) + 4
            }
        }

        if (version == 2) {
            while (offset + 6 <= tagEnd) {
                val id = ascii(bytes, offset, 3)
                if (id.isBlank()) break
                val size = ((bytes[offset + 3].toInt() and 0xff) shl 16) or
                    ((bytes[offset + 4].toInt() and 0xff) shl 8) or
                    (bytes[offset + 5].toInt() and 0xff)
                val contentStart = offset + 6
                if (size <= 0 || contentStart + size > tagEnd) break
                if (id == "ULT") {
                    decodeUnsynchronisedLyrics(bytes, contentStart, contentStart + size)?.let {
                        return it
                    }
                }
                offset = contentStart + size
            }
            return null
        }

        while (offset + 10 <= tagEnd) {
            val id = ascii(bytes, offset, 4)
            if (id.isBlank()) break
            val size = if (version == 4) {
                syncSafe(bytes, offset + 4)
            } else {
                beInt(bytes, offset + 4)
            }
            val contentStart = offset + 10
            if (size <= 0 || contentStart + size > tagEnd) break
            val contentEnd = contentStart + size
            when (id) {
                "USLT" -> decodeUnsynchronisedLyrics(bytes, contentStart, contentEnd)?.let {
                    return it
                }
                "TXXX" -> decodeUserText(bytes, contentStart, contentEnd)?.let { return it }
            }
            offset = contentEnd
        }
        return null
    }

    private fun decodeUnsynchronisedLyrics(
        bytes: ByteArray,
        start: Int,
        end: Int,
    ): String? {
        if (start + 4 > end) return null
        val encoding = bytes[start].toInt() and 0xff
        val descriptorStart = start + 4 // encoding (1) + language (3)
        val textStart = findTerminator(bytes, descriptorStart, end, encoding)
        if (textStart >= end) return null
        val afterTerminator = textStart + terminatorLength(encoding)
        if (afterTerminator >= end) return null
        return decodeText(bytes, afterTerminator, end, encoding)?.clean()
    }

    private fun decodeUserText(bytes: ByteArray, start: Int, end: Int): String? {
        if (start + 1 > end) return null
        val encoding = bytes[start].toInt() and 0xff
        val descriptionStart = start + 1
        val valueStart = findTerminator(bytes, descriptionStart, end, encoding)
        if (valueStart >= end) return null
        val description = decodeText(bytes, descriptionStart, valueStart, encoding)
            ?.trim()
            ?.uppercase(Locale.US)
            .orEmpty()
        if (description !in lyricsKeys) return null
        val afterTerminator = valueStart + terminatorLength(encoding)
        if (afterTerminator >= end) return null
        return decodeText(bytes, afterTerminator, end, encoding)?.clean()
    }

    private fun parseFlac(bytes: ByteArray): String? {
        var offset = 4
        var blocks = 0
        while (offset + 4 <= bytes.size && blocks < 128) {
            blocks++
            val header = bytes[offset].toInt() and 0xff
            val last = header and 0x80 != 0
            val type = header and 0x7f
            val length = ((bytes[offset + 1].toInt() and 0xff) shl 16) or
                ((bytes[offset + 2].toInt() and 0xff) shl 8) or
                (bytes[offset + 3].toInt() and 0xff)
            offset += 4
            if (length < 0 || offset + length > bytes.size) break
            if (type == 4) {
                parseVorbisComment(bytes, offset, offset + length)?.let { return it }
            }
            offset += length
            if (last) break
        }
        return parseVorbisScan(bytes)
    }

    private fun parseVorbisComment(bytes: ByteArray, start: Int, end: Int): String? {
        if (start + 4 > end) return null
        val vendorLength = leInt(bytes, start)
        var offset = start + 4 + vendorLength
        if (vendorLength < 0 || offset + 4 > end) return null
        val count = leInt(bytes, offset).coerceIn(0, MAX_VORBIS_COMMENTS)
        offset += 4
        repeat(count) {
            if (offset + 4 > end) return null
            val length = leInt(bytes, offset)
            offset += 4
            if (length < 0 || offset + length > end) return null
            val comment = String(bytes, offset, length, Charsets.UTF_8)
            offset += length
            val separator = comment.indexOf('=')
            if (separator > 0) {
                val key = comment.substring(0, separator).uppercase(Locale.US)
                if (key in lyricsKeys) {
                    val value = comment.substring(separator + 1).clean()
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
        return null
    }

    private fun parseMp4(bytes: ByteArray): String? {
        val marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        var searchFrom = 0
        while (searchFrom < bytes.size) {
            val markerPos = indexOf(bytes, marker, searchFrom)
            if (markerPos < 0) break
            val atomStart = markerPos - 4
            if (atomStart >= 0) {
                val atomSize = beInt(bytes, atomStart)
                val atomEnd = if (atomSize > 0) {
                    minOf(bytes.size, atomStart + atomSize)
                } else {
                    bytes.size
                }
                if (atomEnd > markerPos) {
                    val dataTypePos = indexOf(
                        bytes,
                        byteArrayOf('d'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte()),
                        markerPos + 4,
                        atomEnd,
                    )
                    if (dataTypePos >= 0) {
                        val textStart = dataTypePos + 12
                        if (textStart < atomEnd) {
                            val text = decodeMp4Text(bytes, textStart, atomEnd)?.clean()
                            if (!text.isNullOrBlank()) return text
                        }
                    }
                }
            }
            searchFrom = markerPos + 4
        }
        return parseVorbisScan(bytes)
    }

    private fun decodeMp4Text(bytes: ByteArray, start: Int, end: Int): String? {
        if (start + 2 <= end) {
            if (
                bytes[start] == 0xFF.toByte() && bytes[start + 1] == 0xFE.toByte() ||
                bytes[start] == 0xFE.toByte() && bytes[start + 1] == 0xFF.toByte()
            ) {
                return String(bytes, start, end - start, Charsets.UTF_16)
            }
        }
        return String(bytes, start, end - start, Charsets.UTF_8)
    }

    /**
     * Generic Vorbis/Opus comment scan. Comment packets can span Ogg pages, so instead of
     * rebuilding the page stream we look for a known key and validate the extracted text.
     */
    private fun parseVorbisScan(bytes: ByteArray): String? {
        val keys = listOf("UNSYNCEDLYRICS=", "UNSYNCED LYRICS=", "LYRICS=", "SYNCEDLYRICS=")
        keys.forEach { key ->
            var from = 0
            val needle = key.toByteArray(Charsets.US_ASCII)
            while (from < bytes.size) {
                val pos = indexOfIgnoreAsciiCase(bytes, needle, from)
                if (pos < 0) break
                var end = pos + needle.size
                while (
                    end < bytes.size &&
                    bytes[end] != 0.toByte() &&
                    bytes[end] != 1.toByte() &&
                    end - (pos + needle.size) < MAX_LYRICS_CHARS
                ) {
                    end++
                }
                val candidate = String(
                    bytes,
                    pos + needle.size,
                    (end - (pos + needle.size)).coerceAtLeast(0),
                    Charsets.UTF_8,
                ).trim('\u0000', '\u0001', ' ')
                if (looksLikeLyrics(candidate)) return candidate
                from = pos + needle.size
            }
        }
        return null
    }

    private fun looksLikeLyrics(value: String): Boolean {
        if (value.length < 4 || value.length > MAX_LYRICS_CHARS) return false
        val printable = value.count { it == '\n' || it == '\r' || it == '\t' || !it.isISOControl() }
        return printable.toDouble() / value.length >= 0.9 && value.any(Char::isLetterOrDigit)
    }

    private fun decodeText(bytes: ByteArray, start: Int, end: Int, encoding: Int): String? {
        if (start >= end) return null
        val safeEnd = minOf(end, start + MAX_LYRICS_CHARS * 2)
        return runCatching {
            when (encoding) {
                0 -> String(bytes, start, safeEnd - start, Charsets.ISO_8859_1)
                1 -> String(bytes, start, safeEnd - start, Charsets.UTF_16)
                2 -> String(bytes, start, safeEnd - start, Charsets.UTF_16BE)
                3 -> String(bytes, start, safeEnd - start, Charsets.UTF_8)
                else -> null
            }
        }.getOrNull()
    }

    private fun findTerminator(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        if (encoding == 1 || encoding == 2) {
            var index = start
            while (index + 1 < end) {
                if (bytes[index] == 0.toByte() && bytes[index + 1] == 0.toByte()) return index
                index += 2
            }
            return end
        }
        var index = start
        while (index < end) {
            if (bytes[index] == 0.toByte()) return index
            index++
        }
        return end
    }

    private fun terminatorLength(encoding: Int): Int = if (encoding == 1 || encoding == 2) 2 else 1

    private fun String?.clean(): String? {
        val value = this
            ?.replace("\u0000", "")
            ?.trim()
            ?: return null
        if (value.isBlank() || !value.any(Char::isLetterOrDigit)) return null
        return value.take(MAX_LYRICS_CHARS)
    }

    private fun startsWith(bytes: ByteArray, text: String): Boolean {
        if (bytes.size < text.length) return false
        return text.indices.all { bytes[it] == text[it].code.toByte() }
    }

    private fun ascii(bytes: ByteArray, start: Int, length: Int): String {
        if (start + length > bytes.size) return ""
        return String(bytes, start, length, Charsets.US_ASCII).trim('\u0000', ' ')
    }

    private fun syncSafe(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0x7f) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7f) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7f) shl 7) or
            (bytes[offset + 3].toInt() and 0x7f)
    }

    private fun beInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
    }

    private fun leInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)
    }

    private fun indexOf(bytes: ByteArray, needle: ByteArray, from: Int, until: Int = bytes.size): Int {
        if (needle.isEmpty() || from < 0) return -1
        var index = from
        val last = minOf(until, bytes.size) - needle.size
        while (index <= last) {
            var match = true
            for (i in needle.indices) {
                if (bytes[index + i] != needle[i]) {
                    match = false
                    break
                }
            }
            if (match) return index
            index++
        }
        return -1
    }

    private fun indexOfIgnoreAsciiCase(bytes: ByteArray, needle: ByteArray, from: Int): Int {
        var index = from.coerceAtLeast(0)
        val last = bytes.size - needle.size
        while (index <= last) {
            var match = true
            for (i in needle.indices) {
                val left = bytes[index + i].toInt() and 0xff
                val right = needle[i].toInt() and 0xff
                if (left != right && left.toChar().uppercaseChar() != right.toChar().uppercaseChar()) {
                    match = false
                    break
                }
            }
            if (match) return index
            index++
        }
        return -1
    }
}
