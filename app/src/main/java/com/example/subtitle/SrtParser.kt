package com.example.subtitle

import com.example.model.SubtitleCue
import com.example.model.SubtitleWord
import java.util.Locale

object SrtParser {

    private val timeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    fun parse(content: String): List<SubtitleCue> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isBlank()) return emptyList()

        val blocks = normalized.split(Regex("\n\\s*\n"))
        val cues = mutableListOf<SubtitleCue>()
        var idCounter = 1L

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
            val endMs = toMillis(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
            val rawText = lines.drop(timeLineIndex + 1).joinToString(" ").trim()
            if (rawText.isBlank()) continue
            val (speaker, cleanText) = DialogueDirector.extractSpeakerPrefix(rawText)
            val safeEnd = maxOf(startMs + 300L, endMs)
            cues.add(
                SubtitleCue(
                    id = idCounter++,
                    startMs = startMs,
                    endMs = safeEnd,
                    text = cleanText,
                    words = buildWordTimings(cleanText, startMs, safeEnd),
                    speaker = speaker
                )
            )
        }
        return cues
    }

    fun exportSrt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatTimestamp(cue.startMs)).append(" --> ").append(formatTimestamp(cue.endMs)).append('\n')
            sb.append(cue.text.trim()).append("\n\n")
        }
        return sb.toString()
    }

    fun alignLinesWithVad(
        rawLines: String,
        segments: List<Pair<Long, Long>>,
        totalDurationMs: Long
    ): List<SubtitleCue> {
        val lines = rawLines.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val effectiveDuration = if (totalDurationMs > 0L) totalDurationMs else lines.size * 2400L

        return if (segments.isNotEmpty() && segments.size >= lines.size) {
            val ratio = segments.size.toFloat() / lines.size.toFloat()
            lines.mapIndexed { i, rawLine ->
                val (speaker, line) = DialogueDirector.extractSpeakerPrefix(rawLine)
                val startSegIdx = (i * ratio).toInt().coerceIn(0, segments.lastIndex)
                val endSegIdx = (((i + 1) * ratio).toInt() - 1).coerceIn(startSegIdx, segments.lastIndex)
                val sMs = segments[startSegIdx].first
                val eMs = maxOf(sMs + 500L, segments[endSegIdx].second)
                SubtitleCue(i + 1L, sMs, eMs, line, buildWordTimings(line, sMs, eMs), speaker)
            }
        } else if (segments.isNotEmpty()) {
            val speechStart = segments.first().first
            val speechEnd = maxOf(speechStart + 1000L, segments.last().second)
            val perLine = (speechEnd - speechStart) / lines.size
            lines.mapIndexed { i, rawLine ->
                val (speaker, line) = DialogueDirector.extractSpeakerPrefix(rawLine)
                val sMs = speechStart + i * perLine
                val eMs = maxOf(sMs + 450L, sMs + perLine - 60L)
                SubtitleCue(i + 1L, sMs, eMs, line, buildWordTimings(line, sMs, eMs), speaker)
            }
        } else {
            val perLine = effectiveDuration / lines.size
            lines.mapIndexed { i, rawLine ->
                val (speaker, line) = DialogueDirector.extractSpeakerPrefix(rawLine)
                val sMs = i * perLine
                val eMs = maxOf(sMs + 500L, sMs + perLine - 80L)
                SubtitleCue(i + 1L, sMs, eMs, line, buildWordTimings(line, sMs, eMs), speaker)
            }
        }
    }

    fun buildWordTimings(text: String, startMs: Long, endMs: Long): List<SubtitleWord> {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val totalDur = (endMs - startMs).coerceAtLeast(250L)
        val totalWeight = tokens.sumOf { it.length.coerceAtLeast(1) }.toDouble()
        var cursor = startMs.toDouble()
        return tokens.mapIndexed { idx, tok ->
            val share = (tok.length.coerceAtLeast(1) / totalWeight) * totalDur
            val ws = cursor.toLong()
            val we = if (idx == tokens.lastIndex) endMs else (cursor + share).toLong()
            cursor += share
            SubtitleWord(tok, ws, maxOf(ws + 40L, we))
        }
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()

    private fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val h = clamped / 3_600_000L
        val m = (clamped % 3_600_000L) / 60_000L
        val s = (clamped % 60_000L) / 1_000L
        val milli = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, milli)
    }
}
