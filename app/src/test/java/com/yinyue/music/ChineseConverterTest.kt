package com.yinyue.music

import com.yinyue.music.core.util.ChineseConverter
import org.junit.Assert.assertEquals
import org.junit.Test

class ChineseConverterTest {

    @Test
    fun convertsCommonTraditionalCharacters() {
        assertEquals("说", ChineseConverter.toSimplified("說"))
        assertEquals("听", ChineseConverter.toSimplified("聽"))
        assertEquals("爱", ChineseConverter.toSimplified("愛"))
        assertEquals("梦", ChineseConverter.toSimplified("夢"))
        assertEquals("门", ChineseConverter.toSimplified("門"))
        assertEquals("后来", ChineseConverter.toSimplified("後來"))
        assertEquals("我们", ChineseConverter.toSimplified("我們"))
        assertEquals("记忆", ChineseConverter.toSimplified("記憶"))
    }

    @Test
    fun leavesSimplifiedAndAsciiUnchanged() {
        assertEquals("后来", ChineseConverter.toSimplified("后来"))
        assertEquals("LOSER", ChineseConverter.toSimplified("LOSER"))
        assertEquals("", ChineseConverter.toSimplified(""))
    }
}
