package app.overdub.translation

import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible

/** Чем занят перевод. */
sealed interface Stage {
    data object Opening : Stage
    data class Translating(val seconds: Int?) : Stage
    data object Downloading : Stage
    data object Uploading : Stage
}

/** Добивается от Яндекса озвучки. Если он не берёт ролик по ссылке, отправляет ему звук. */
class Translator(private val yandex: Yandex, private val hosting: Hosting) {
    /** [sound] скачивает звук ролика, его зовут, только когда без этого не обойтись. Возвращает адрес озвучки. */
    suspend fun voice(
        page: String,
        duration: Double,
        from: String,
        to: String,
        sound: () -> File,
        onStage: (Stage) -> Unit,
    ): String {
        if (duration > LIMIT) throw IOException("Яндекс переводит записи не длиннее 4 часов")
        (wait(page, duration, from, to, onStage) as? Reply.Ready)?.let { return it.voice }
        onStage(Stage.Downloading)
        val file = runInterruptible(Dispatchers.IO, sound)
        try {
            onStage(Stage.Uploading)
            val link = runInterruptible(Dispatchers.IO) { hosting.upload(file) }
            when (val reply = wait(link, duration, from, to, onStage)) {
                is Reply.Ready -> return reply.voice
                is Reply.Refused -> throw IOException("Яндекс отказался переводить: ${reply.reason}")
                else -> throw IOException("Яндекс не смог озвучить этот ролик")
            }
        } finally {
            file.delete()
        }
    }

    /** Спрашивает, пока Яндекс не ответит окончательно. */
    private suspend fun wait(link: String, duration: Double, from: String, to: String, onStage: (Stage) -> Unit): Reply {
        val started = TimeSource.Monotonic.markNow()
        var failures = 0
        onStage(Stage.Translating(null))
        while (started.elapsedNow() < 60.minutes) {
            val pause = try {
                val reply = runInterruptible(Dispatchers.IO) { yandex.translate(link, duration, from, to) }
                if (reply !is Reply.Waiting) return reply
                failures = 0
                onStage(Stage.Translating(reply.seconds))
                (reply.seconds ?: 10).coerceIn(5, 20)
            } catch (error: IOException) {
                if (++failures == MAX_FAILURES) throw error
                5
            }
            delay(pause.seconds)
        }
        throw IOException("Яндекс не закончил перевод за час")
    }
}

private const val LIMIT = 4.0 * 3600
private const val MAX_FAILURES = 5
