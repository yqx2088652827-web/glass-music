package com.yinyue.music

import com.yinyue.music.core.util.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("3:09", formatDuration(189_000L))
    }

    @Test
    fun formatsDurationsOverOneHour() {
        assertEquals("1:02:03", formatDuration(3_723_000L))
    }

    @Test
    fun clampsNegativeInput() {
        assertEquals("0:00", formatDuration(-5_000L))
    }
}
