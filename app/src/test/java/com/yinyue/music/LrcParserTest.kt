package com.yinyue.music

import com.yinyue.music.data.lyrics.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesTimestampsAndText() {
        val lines = LrcParser.parse(
            """
            [ar:测试歌手]
            [00:01.00]第一行
            [00:02.50][00:03.25]重复行
            """.trimIndent(),
        )
        assertEquals(3, lines.size)
        assertEquals(1_000L, lines[0].timeMs)
        assertEquals("第一行", lines[0].text)
        assertEquals(2_500L, lines[1].timeMs)
        assertEquals(3_250L, lines[2].timeMs)
    }

    @Test
    fun appliesOffsetTag() {
        val lines = LrcParser.parse("[offset:-500]\n[00:02.00]歌词")
        assertEquals(1_500L, lines.single().timeMs)
    }

    @Test
    fun detectsSyncedAndPlainText() {
        assertTrue(LrcParser.isSynced("[00:01.00]hello"))
        assertFalse(LrcParser.isSynced("just plain lyrics"))
        assertTrue(LrcParser.parse("just plain lyrics").isEmpty())
    }
}
