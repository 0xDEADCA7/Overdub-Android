package app.overdub.translation

import app.overdub.words.tr
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible

/** Чем занят перевод. Доли от 0 до 1. */
sealed interface Stage {
    data object Opening : Stage
    data class Downloading(val part: Float) : Stage
    data class Preparing(val part: Float) : Stage
    data class Uploading(val part: Float) : Stage

    /** Внутри примерный остаток в секундах, если Яндекс его назвал. */
    data class Translating(val seconds: Int?) : Stage
    data object Subtitles : Stage
}

/** Что нужно от Яндекса. С [token] аккаунта озвучка будет живыми голосами. */
class Order(val from: String, val to: String, val hosting: Hosting, val token: String?)

/** Готовая озвучка: адрес записи и ссылка, по которой Яндекс её сделал. */
class Voice(val address: String, val link: String, val lively: Boolean)

/** Яндекс не принял вход: его нужно выполнить заново. */
class AuthRequired : IOException(tr("Для живых голосов нужно заново войти в Яндекс"))

/** Добивается от Яндекса озвучки. Если он не берёт запись по ссылке, отправляет ему звук. */
class Translator(private val yandex: Yandex, private val uploader: Uploader) {
    /**
     * [page] это адрес, по которому Яндекс попробует взять запись сам, у файла его нет.
     * [sound] готовит звук для отправки, его зовут, только когда без этого не обойтись.
     */
    suspend fun voice(page: String?, duration: Double, order: Order, sound: suspend () -> File, onStage: (Stage) -> Unit): Voice {
        if (duration > LIMIT) throw IOException(tr("Яндекс переводит записи не длиннее 4 часов"))
        if (order.from == order.to) throw IOException(tr("Язык оригинала и язык перевода совпадают"))
        var token = order.token
        var onPage = page != null
        var link = page
        var retried = false
        while (true) {
            val asked = link ?: upload(sound(), order, onStage)
            link = null
            when (val reply = wait(asked, duration, order, token, onStage)) {
                is Reply.Ready -> return Voice(reply.voice, asked, reply.lively)
                Reply.AuthRequired -> throw AuthRequired()
                Reply.LivelyUnavailable if token != null -> {
                    token = null
                    link = asked
                }
                else -> when {
                    onPage -> onPage = false
                    reply !is Reply.Refused -> throw IOException(tr("Яндекс не смог озвучить эту запись"))
                    // Отказ привязан к ссылке, поэтому для повтора нужна новая.
                    !retried && "позже" in reply.reason -> retried = true
                    else -> throw IOException(tr("Яндекс отказался переводить: {}", tr(reply.reason)))
                }
            }
        }
    }

    /** Субтитры на языке перевода в виде SRT. [link] берётся у готовой озвучки. */
    suspend fun subtitles(link: String, order: Order, onStage: (Stage) -> Unit): String {
        onStage(Stage.Subtitles)
        val started = TimeSource.Monotonic.markNow()
        while (true) {
            val tracks = runInterruptible(Dispatchers.IO) { yandex.subtitles(link, order.from) }
            if (tracks != null) {
                val track = tracks.find { it.translatedLanguage == order.to && it.translatedUrl.isNotEmpty() }
                    ?: throw IOException(tr("Яндекс их не сделал"))
                return toSrt(runInterruptible(Dispatchers.IO) { yandex.text(track.translatedUrl) })
            }
            if (started.elapsedNow() > 1.minutes) throw IOException(tr("Яндекс не успел их сделать"))
            delay(5.seconds)
        }
    }

    private suspend fun upload(sound: File, order: Order, onStage: (Stage) -> Unit): String {
        onStage(Stage.Uploading(0f))
        return runInterruptible(Dispatchers.IO) { uploader.upload(sound, order.hosting) { onStage(Stage.Uploading(it)) } }
    }

    /** Спрашивает, пока Яндекс не ответит окончательно. */
    private suspend fun wait(link: String, duration: Double, order: Order, token: String?, onStage: (Stage) -> Unit): Reply {
        val started = TimeSource.Monotonic.markNow()
        var failures = 0
        onStage(Stage.Translating(null))
        while (started.elapsedNow() < 60.minutes) {
            val pause = try {
                val reply = runInterruptible(Dispatchers.IO) { yandex.translate(link, duration, order.from, order.to, token) }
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
        throw IOException(tr("Яндекс не закончил перевод за час"))
    }
}

private const val LIMIT = 4.0 * 3600
private const val MAX_FAILURES = 5
