package app.overdub.playback

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import app.overdub.words.tr
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Озвучка, разжатая в файл [pcm]: так её можно читать с любого места.
 *
 * Час занимает около 300 МБ, но лежит это в кэше и удаляется вместе с плеером.
 */
class VoiceTrack(private val source: File, private val pcm: File) : Voice, Closeable {
    private val extractor = MediaExtractor()
    private val format: MediaFormat
    private val file = RandomAccessFile(pcm, "rw").apply { setLength(0) }

    /** Сколько отсчётов уже готово. */
    @Volatile private var ready = 0L
    @Volatile private var closed = false
    override val rate: Int

    init {
        extractor.setDataSource(source.path)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
        } ?: throw IOException(tr("В озвучке нет звука"))
        extractor.selectTrack(track)
        format = extractor.getTrackFormat(track)
        rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    }

    override fun read(from: Long, target: ShortArray, count: Int): Int {
        val found = (ready - from).coerceIn(0, count.toLong()).toInt()
        if (found == 0) return 0
        val bytes = ByteBuffer.allocate(found * 2).order(ByteOrder.LITTLE_ENDIAN)
        while (bytes.hasRemaining() && file.channel.read(bytes, from * 2 + bytes.position()) > 0) Unit
        bytes.flip()
        bytes.asShortBuffer().get(target, 0, bytes.remaining() / 2)
        return found
    }

    /** Разжимает озвучку до конца. Слушать её можно, не дожидаясь этого. [onProgress] получает долю от 0 до 1. */
    fun decode(onProgress: (Float) -> Unit = {}) {
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var fed = false
            val length = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
            while (!closed && info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                // Декодер работает в разы быстрее, когда у него всегда есть запас.
                while (!fed) {
                    val index = codec.dequeueInputBuffer(0)
                    if (index < 0) break
                    fed = feed(codec, index)
                }
                val index = codec.dequeueOutputBuffer(info, WAIT)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (index >= 0) {
                    val output = codec.getOutputBuffer(index)!!
                    output.position(info.offset).limit(info.offset + info.size)
                    append(output.order(ByteOrder.LITTLE_ENDIAN), channels)
                    codec.releaseOutputBuffer(index, false)
                    if (length > 0) onProgress((info.presentationTimeUs.toFloat() / length).coerceIn(0f, 1f))
                }
            }
        } finally {
            codec.release()
            extractor.release()
            source.delete()
        }
    }

    /** Возвращает, отдали ли декодеру всё. */
    private fun feed(codec: MediaCodec, index: Int): Boolean {
        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private fun append(sound: ByteBuffer, channels: Int) {
        val frames = sound.remaining() / 2 / channels
        val mono = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        // Диктор звучит одинаково во всех каналах, поэтому хватает первого.
        for (frame in 0 until frames) mono.putShort(sound.getShort(sound.position() + frame * channels * 2))
        mono.flip()
        file.channel.write(mono, ready * 2)
        ready += frames
    }

    override fun close() {
        closed = true
        file.close()
        pcm.delete()
    }
}

/** Сколько ждать декодер за один раз, в микросекундах. */
private const val WAIT = 10_000L
