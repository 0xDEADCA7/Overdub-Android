package app.overdub

import android.app.Application
import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.overdub.player.DubPlayer
import app.overdub.player.VoiceTrack
import app.overdub.translation.Hosting
import app.overdub.translation.Stage
import app.overdub.translation.Translator
import app.overdub.translation.Yandex
import app.overdub.youtube.Video
import app.overdub.youtube.YouTube
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException

data class State(
    /** Ссылка, которую переводят или переводили последней. К ней относится и [error]. */
    val link: String = "",
    val title: String? = null,
    /** Чем занят перевод. Пусто, если он не идёт. */
    val stage: Stage? = null,
    val error: String? = null,
    val player: DubPlayer? = null,
)

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val http = OkHttpClient()
    private val youtube = YouTube(http)
    private val translator = Translator(Yandex(http), Hosting(http))
    private val known = MutableStateFlow(State())
    private var work: Job? = null
    val state = known.asStateFlow()

    /** Поле со ссылкой. */
    val field = TextFieldState()

    init {
        // Остатки прошлого запуска, если его прервали.
        folder().listFiles()?.forEach(File::delete)
    }

    fun translate() {
        val link = field.text.trim().toString()
        work?.cancel()
        work = viewModelScope.launch {
            known.update { it.copy(link = link, title = null, stage = Stage.Opening, error = null) }
            try {
                val video = runInterruptible(Dispatchers.IO) { youtube.open(link) }
                known.update { it.copy(title = video.title) }
                val voice = translator.voice(
                    video.page,
                    video.duration,
                    from = "auto",
                    to = "ru",
                    sound = { fetch(http, video.sound ?: video.picture, file("sound.mp4")) },
                    onStage = { stage -> known.update { it.copy(stage = stage) } },
                )
                known.update { it.copy(stage = Stage.Opening) }
                open(video, voice)
            } catch (error: Exception) {
                // Отмена прерывает запрос, и тогда ошибка сети ничего не значит.
                known.update { it.copy(stage = null, error = if (isActive) explain(error) else null) }
            }
        }
    }

    private suspend fun open(video: Video, address: String) {
        val voice = runInterruptible(Dispatchers.IO) {
            VoiceTrack(fetch(http, address, file("voice.mp3")), file("voice.pcm"))
        }
        viewModelScope.launch(Dispatchers.IO) { runCatching(voice::decode) }
        known.update { it.copy(stage = null, player = DubPlayer(app, video, voice)) }
    }

    fun cancel() {
        work?.cancel()
    }

    fun closePlayer() {
        known.value.player?.close()
        known.update { it.copy(player = null) }
    }

    override fun onCleared() = closePlayer()

    private fun folder() = File(app.cacheDir, "work").apply { mkdirs() }

    private fun file(name: String) = File(folder(), name)

    private fun explain(error: Exception): String = when (error) {
        is UnknownHostException -> "Нет связи с интернетом"
        is InterruptedIOException -> "Сайт слишком долго не отвечает"
        is IOException -> error.message ?: "Нет связи с сайтом"
        is ContentNotAvailableException -> "YouTube не отдаёт этот ролик: он удалён, закрыт или доступен не всем"
        else -> "YouTube не открыл ролик: ${error.message ?: error.javaClass.simpleName}"
    }
}
