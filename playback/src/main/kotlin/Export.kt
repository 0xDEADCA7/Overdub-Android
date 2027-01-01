package app.overdub.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import app.overdub.words.tr
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Собирает файлы: звук для отправки Яндексу и готовый ролик с озвучкой. Доли в `onProgress` от 0 до 1. */
@OptIn(UnstableApi::class)
class Export(private val context: Context) {
    /** Вынимает из [source] только звук: так отправка в разы меньше, а сама картинка не покидает телефон. */
    suspend fun sound(source: Uri, target: File, onProgress: (Float) -> Unit) {
        val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
            .setRemoveVideo(true)
            .setEffects(Effects(listOf(channels(1)), emptyList()))
            .build()
        run(Composition.Builder(EditedMediaItemSequence.withAudioFrom(listOf(item))).build(), target, SPEECH, onProgress)
    }

    /** Сводит звук ролика с озвучкой. Картинка переписывается как есть. [picture] и [sound] могут быть одним файлом. */
    suspend fun video(picture: Uri?, sound: Uri, mixer: Mixer, target: File, onProgress: (Float) -> Unit) {
        val mixed = EditedMediaItem.Builder(MediaItem.fromUri(sound))
            .setRemoveVideo(true)
            .setEffects(Effects(listOf(channels(2), MixingProcessor(mixer)), emptyList()))
            .build()
        val sequences = mutableListOf(EditedMediaItemSequence.withAudioFrom(listOf(mixed)))
        if (picture != null) {
            val silent = EditedMediaItem.Builder(MediaItem.fromUri(picture)).setRemoveAudio(true).build()
            sequences += EditedMediaItemSequence.withVideoFrom(listOf(silent))
        }
        run(Composition.Builder(sequences).setTransmuxVideo(true).build(), target, MUSIC, onProgress)
    }

    private suspend fun run(composition: Composition, target: File, bitrate: Int, onProgress: (Float) -> Unit) = withContext(Dispatchers.Main) {
        val done = CompletableDeferred<Unit>()
        val encoders = DefaultEncoderFactory.Builder(context)
            .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(bitrate).build())
            .build()
        val transformer = Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoders)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    done.complete(Unit)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    done.completeExceptionally(IOException(tr("Телефон не смог обработать файл: {}", exportException.errorCodeName), exportException))
                }
            })
            .build()
        transformer.start(composition, target.path)
        try {
            val holder = ProgressHolder()
            while (!done.isCompleted) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                delay(200)
            }
            done.await()
        } finally {
            if (!done.isCompleted) transformer.cancel()
        }
    }
}

/** Приводит любой звук к [count] каналам: кодеки телефона не всегда умеют больше двух. */
@UnstableApi
internal fun channels(count: Int): AudioProcessor = ChannelMixingAudioProcessor().apply {
    matrices(count).forEach(::putChannelMixingMatrix)
}

@UnstableApi
internal fun matrices(count: Int) = (1..6).map { source ->
    // Порядок каналов: левый, правый, центр, низкие, задний левый, задний правый. В таблице строка на каждый из них.
    val gains = FloatArray(source * count) { at ->
        val (from, to) = at / count to at % count
        if (count == 1 || source == 1 || from in 2..3 || from % 2 == to) 1f else 0f
    }
    // Сумма не громче исходного звука, иначе он захрипит.
    val total = (0 until count).maxOf { to -> (0 until source).sumOf { gains[it * count + to].toDouble() } }.toFloat()
    ChannelMixingMatrix(source, count, FloatArray(gains.size) { gains[it] / total })
}

private const val SPEECH = 64_000
private const val MUSIC = 192_000
