package com.yinyue.music

import com.yinyue.music.data.lyrics.EmbeddedLyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class EmbeddedLyricsParserTest {

    @Test
    fun readsId3v23UsltFrame() {
        val lyrics = "第一行\n第二行"
        val content = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray())
            write(0) // empty descriptor
            write(lyrics.toByteArray(Charsets.UTF_8))
        }.toByteArray()
        val frame = ByteArrayOutputStream().apply {
            write("USLT".toByteArray())
            write(sizeBytes(content.size))
            write(byteArrayOf(0, 0))
            write(content)
        }.toByteArray()
        val tag = ByteArrayOutputStream().apply {
            write("ID3".toByteArray())
            write(byteArrayOf(3, 0, 0))
            write(syncSafe(frame.size + 10))
            write(frame)
        }.toByteArray()

        assertEquals(lyrics, EmbeddedLyricsParser.parse(tag, "mp3"))
    }

    @Test
    fun readsFlacVorbisLyricsComment() {
        val comment = "LYRICS=hello from flac".toByteArray(Charsets.UTF_8)
        val data = ByteArrayOutputStream().apply {
            write(byteArrayOf(0, 0, 0, 0)) // empty vendor
            write(leBytes(1)) // comment count
            write(leBytes(comment.size))
            write(comment)
        }.toByteArray()
        val blockHeader = ByteArrayOutputStream().apply {
            write(0x84) // last metadata block + Vorbis comment type
            write((data.size shr 16) and 0xff)
            write((data.size shr 8) and 0xff)
            write(data.size and 0xff)
        }.toByteArray()
        val file = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray())
            write(blockHeader)
            write(data)
        }.toByteArray()

        assertEquals("hello from flac", EmbeddedLyricsParser.parse(file, "flac"))
    }

    @Test
    fun ignoresMalformedInput() {
        assertNull(EmbeddedLyricsParser.parse(byteArrayOf(1, 2, 3), "mp3"))
    }

    private fun sizeBytes(size: Int) = byteArrayOf(
        ((size shr 24) and 0xff).toByte(),
        ((size shr 16) and 0xff).toByte(),
        ((size shr 8) and 0xff).toByte(),
        (size and 0xff).toByte(),
    )

    private fun syncSafe(size: Int) = byteArrayOf(
        ((size shr 21) and 0x7f).toByte(),
        ((size shr 14) and 0x7f).toByte(),
        ((size shr 7) and 0x7f).toByte(),
        (size and 0x7f).toByte(),
    )

    private fun leBytes(size: Int) = byteArrayOf(
        (size and 0xff).toByte(),
        ((size shr 8) and 0xff).toByte(),
        ((size shr 16) and 0xff).toByte(),
        ((size shr 24) and 0xff).toByte(),
    )
}
