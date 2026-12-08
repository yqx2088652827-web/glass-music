package com.yinyue.music.data.lyrics

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

object LrcParser {

    private val timestamp = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

    fun parse(content: String): List<LyricLine> {
        if (content.isBlank()) return emptyList()
        var offsetMs = 0L
        Regex("\\[offset:([+-]?\\d+)]", RegexOption.IGNORE_CASE).find(content)?.let {
            offsetMs = it.groupValues[1].toLongOrNull() ?: 0L
        }

        val lines = mutableListOf<LyricLine>()
        content.lineSequence().forEach { raw ->
            if (raw.isBlank()) return@forEach
            if (raw.trimStart().startsWith("[") && raw.contains(":") && !timestamp.containsMatchIn(raw)) {
                return@forEach
            }
            val matches = timestamp.findAll(raw).toList()
            if (matches.isEmpty()) return@forEach
            val text = raw.replace(timestamp, "").trim()
            if (text.isBlank() && matches.isEmpty()) return@forEach
            matches.forEach { match ->
                val minute = match.groupValues[1].toLongOrNull() ?: 0L
                val second = match.groupValues[2].toLongOrNull() ?: 0L
                val fractionRaw = match.groupValues[3]
                val fraction = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> fractionRaw.toLongOrNull().orZero() * 100L
                    2 -> fractionRaw.toLongOrNull().orZero() * 10L
                    else -> fractionRaw.take(3).toLongOrNull().orZero()
                }
                lines += LyricLine(
                    timeMs = (minute * 60_000L + second * 1_000L + fraction + offsetMs)
                        .coerceAtLeast(0L),
                    text = text,
                )
            }
        }

        return lines.sortedBy(LyricLine::timeMs).distinctBy { it.timeMs to it.text }
    }

    fun isSynced(content: String): Boolean = timestamp.containsMatchIn(content)

    private fun Long?.orZero(): Long = this ?: 0L
}
