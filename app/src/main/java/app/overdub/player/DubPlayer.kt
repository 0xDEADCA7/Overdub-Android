package app.overdub.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import app.overdub.youtube.BROWSER
import app.overdub.youtube.Video
import java.io.Closeable

/** Ролик и озвучка поверх него. Обращаться только из главного потока. */
class DubPlayer(context: Context, val video: Video, private val voice: VoiceTrack) : Closeable {
    val mixer = Mixer(voice)
    val player: ExoPlayer = build(context)

    @OptIn(UnstableApi::class)
    private fun build(context: Context): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(MixingProcessor(mixer))).build()
        }
        val sources = ProgressiveMediaSource.Factory(PartsDataSource.Factory(DefaultHttpDataSource.Factory().setUserAgent(BROWSER)))
        val tracks = listOfNotNull(video.picture, video.sound).map { sources.createMediaSource(MediaItem.fromUri(it)) }
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        return ExoPlayer.Builder(context, renderers)
            .setAudioAttributes(sound, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                setMediaSource(MergingMediaSource(*tracks.toTypedArray()))
                prepare()
                play()
            }
    }

    override fun close() {
        player.release()
        voice.close()
    }
}
