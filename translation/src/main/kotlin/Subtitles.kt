package app.overdub.translation

import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private class Track(val subtitles: List<Line>)

@Serializable
private class Line(val text: String, val startMs: Double, val durationMs: Double)

private val json = Json { ignoreUnknownKeys = true }

/** Переводит ответ Яндекса в SRT. */
internal fun toSrt(reply: String): String = json.decodeFromString<Track>(reply).subtitles
    .filter { it.text.isNotBlank() }
    .withIndex()
    .joinToString("") { (index, line) ->
        "${index + 1}\n${stamp(line.startMs)} --> ${stamp(line.startMs + line.durationMs)}\n${line.text.trim()}\n\n"
    }

private fun stamp(millis: Double): String {
    val ms = Math.round(millis.coerceAtLeast(0.0))
    return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)
}

/** Строки субтитров по порядку. Непонятные места SRT пропускаются: лучше показать остальное, чем ничего. */
class Cues(srt: String) {
    private class Cue(val start: Double, val end: Double, val words: String)

    private val cues = srt.replace("\r\n", "\n").split("\n\n").mapNotNull(::parse).sortedBy(Cue::start)

    val isEmpty get() = cues.isEmpty()

    /** Строка, которую нужно показать на секунде [time]. */
    fun at(time: Double): String? = cues.lastOrNull { it.start <= time }?.takeIf { time < it.end }?.words

    private fun parse(block: String): Cue? {
        val lines = block.lines().dropWhile { " --> " !in it }
        val (start, end) = lines.firstOrNull()?.split(" --> ")?.map(::seconds) ?: return null
        val words = lines.drop(1).joinToString("\n").trim()
        return if (start == null || end == null || words.isEmpty()) null else Cue(start, end, words)
    }
}

/** Понимает и `00:01:02,500`, и `01:02.500`. */
private fun seconds(stamp: String): Double? =
    stamp.trim().replace(',', '.').split(':').fold(0.0 as Double?) { total, part ->
        part.toDoubleOrNull()?.let { value -> total?.let { it * 60 + value } }
    }
