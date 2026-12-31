package app.overdub.playback

import kotlin.math.abs

/** Озвучка в виде отсчётов: один канал, [rate] отсчётов в секунду. */
interface Voice {
    val rate: Int

    /** Читает отсчёты начиная с [from]. Возвращает, сколько их нашлось: дальше озвучка кончилась или ещё не готова. */
    fun read(from: Long, target: ShortArray, count: Int): Int
}

/**
 * Подмешивает озвучку в звук ролика и приглушает оригинал, пока она говорит.
 *
 * Место в озвучке считается по месту в ролике, поэтому разойтись они не могут, как бы ролик ни перематывали.
 */
class Mixer(private val voice: Voice) {
    @Volatile var original = 0.15f
    @Volatile var translation = 1f

    /** Какая доля громкости остаётся оригиналу под голосом. */
    @Volatile var ducked = 0.35f

    private var gain = 1f
    private var hold = 0
    private var words = ShortArray(0)

    /** Меняет [sound] на месте. В нём [frames] отсчётов по [channels] каналов, первый стоит на месте [start] от начала ролика. */
    fun mix(sound: ShortArray, frames: Int, channels: Int, rate: Int, start: Long) {
        val step = voice.rate.toDouble() / rate
        val first = (start * step).toLong()
        val needed = ((start + frames) * step).toLong() - first + 2
        if (words.size < needed) words = ShortArray(needed.toInt())
        val found = voice.read(first, words, needed.toInt())
        words.fill(0, found, needed.toInt())

        val (original, translation, ducked) = Triple(original, translation, ducked)
        val fall = (1 - ducked) / (FALL * rate)
        val rise = (1 - ducked) / (RISE * rate)
        for (frame in 0 until frames) {
            val place = (start + frame) * step - first
            val index = place.toInt()
            val part = (place - index).toFloat()
            val word = words[index] * (1 - part) + words[index + 1] * part
            hold = if (abs(word) > SPEECH) (HOLD * rate).toInt() else maxOf(hold - 1, 0)
            gain = (gain + if (hold > 0) -fall else rise).coerceIn(ducked, 1f)
            for (channel in 0 until channels) {
                val at = frame * channels + channel
                val mixed = sound[at] * original * gain + word * translation
                sound[at] = mixed.coerceIn(-32768f, 32767f).toInt().toShort()
            }
        }
    }
}

/** Громче этого уже речь, а не тишина между фразами. */
private const val SPEECH = 0.01f * 32768

/** Паузы короче этой оригинал не возвращают, в секундах. */
private const val HOLD = 0.4f

/** За сколько секунд оригинал затихает и возвращается. */
private const val FALL = 0.03f
private const val RISE = 0.6f
