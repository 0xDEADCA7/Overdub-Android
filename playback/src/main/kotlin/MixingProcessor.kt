package app.overdub.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/** Место [Mixer] внутри плеера: через него проходит весь звук ролика. */
@UnstableApi
internal class MixingProcessor(private val mixer: Mixer) : BaseAudioProcessor() {
    private var sound = ShortArray(0)

    /** Место в ролике, с которого начнётся следующий кусок, в отсчётах. */
    private var position = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        position = streamMetadata.positionOffsetUs * inputAudioFormat.sampleRate / 1_000_000
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining() / 2
        val frames = count / inputAudioFormat.channelCount
        if (sound.size < count) sound = ShortArray(count)
        inputBuffer.asShortBuffer().get(sound, 0, count)
        inputBuffer.position(inputBuffer.limit())
        mixer.mix(sound, frames, inputAudioFormat.channelCount, inputAudioFormat.sampleRate, position)
        position += frames
        val output = replaceOutputBuffer(count * 2)
        output.asShortBuffer().put(sound, 0, count)
        output.limit(count * 2)
    }
}
