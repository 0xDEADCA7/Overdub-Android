package app.overdub.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import java.io.Closeable
import okhttp3.OkHttpClient

/** Как брать ролик из сети: каким браузером назваться и сколько байт просить за раз. */
class Web(val http: OkHttpClient, val agent: String, val part: Long)

/** Что показать о ролике на экране блокировки. */
class About(val title: String, val cover: Uri?)

/**
 * Ролик и озвучка поверх него. Обращаться только из главного потока.
 *
 * [tracks] это картинка и, если он отдельно, звук: адреса в сети или файлы на телефоне. Без [voice] играет только ролик.
 */
class DubPlayer(context: Context, web: Web, about: About, tracks: List<Uri>, private val voice: VoiceTrack?, from: Double) : Closeable {
    val mixer = voice?.let(::Mixer)
    val player: ExoPlayer = build(context, web, about, tracks).apply {
        seekTo((from * 1000).toLong())
        prepare()
        play()
    }

    /** В секундах. Ноль, пока ролик не открылся. */
    val duration get() = player.duration.takeIf { it != C.TIME_UNSET }?.div(1000.0) ?: 0.0
    val position get() = player.currentPosition / 1000.0

    @OptIn(UnstableApi::class)
    private fun build(context: Context, web: Web, about: About, tracks: List<Uri>): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setAudioProcessors(listOfNotNull(mixer?.let(::MixingProcessor)).toTypedArray()).build()
        }
        val network = PartsDataSource.Factory(OkHttpDataSource.Factory(web.http).setUserAgent(web.agent), web.part)
        val sources = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context, network))
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        return ExoPlayer.Builder(context, renderers)
            .setAudioAttributes(sound, true)
            .setHandleAudioBecomingNoisy(true)
            // Иначе с погашенным экраном телефон заснёт, и ролик замолчит.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SKIP * 1000L)
            .setSeekForwardIncrementMs(SKIP * 1000L)
            .build().apply {
                val words = MediaMetadata.Builder().setTitle(about.title).setArtist("Overdub").setArtworkUri(about.cover).build()
                val items = tracks.map { MediaItem.Builder().setUri(it).setMediaMetadata(words).build() }
                setMediaSource(MergingMediaSource(*items.map(sources::createMediaSource).toTypedArray()))
            }
    }

    /** Без картинки ролик играет как запись: она не скачивается и не тратит батарею. */
    fun showPicture(on: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    override fun close() {
        player.release()
        voice?.close()
    }
}

/** На сколько секунд перематывают кнопки и двойное нажатие. */
const val SKIP = 10
