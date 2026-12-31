package app.overdub.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class MixerTest {
    private class Words(override val rate: Int, private val samples: ShortArray) : Voice {
        override fun read(from: Long, target: ShortArray, count: Int): Int {
            val found = (samples.size - from).coerceIn(0, count.toLong()).toInt()
            samples.copyInto(target, 0, from.toInt().coerceAtMost(samples.size), from.toInt().coerceAtMost(samples.size) + found)
            return found
        }
    }

    private fun mixer(voice: Voice) = Mixer(voice).apply { original = 1f }

    @Test
    fun `voice stays in place after any seek`() {
        // Каждый отсчёт озвучки равен своему номеру, а в ролике их вдвое больше.
        val mixer = mixer(Words(100, ShortArray(1000) { it.toShort() }))
        for (start in listOf(0L, 500L, 1201L)) {
            val sound = ShortArray(20)
            mixer.mix(sound, frames = 10, channels = 2, rate = 200, start = start)
            assertEquals((start + 8) / 2, sound[16].toLong())
            assertEquals(sound[16], sound[17])
        }
    }

    @Test
    fun `pieces join without a seam`() {
        val words = Words(44_100, ShortArray(44_100) { (it % 3000).toShort() })
        val whole = ShortArray(9600).also { mixer(words).mix(it, 4800, 2, 48_000, 0) }
        val mixer = mixer(words)
        val pieces = (0 until 10).flatMap { piece ->
            ShortArray(960).also { mixer.mix(it, 480, 2, 48_000, piece * 480L) }.toList()
        }
        assertEquals(whole.toList(), pieces)
    }

    @Test
    fun `original steps back while the voice speaks`() {
        val rate = 1000
        val mixer = mixer(Words(rate, ShortArray(rate) { 10_000 }))
        mixer.translation = 0f
        val sound = ShortArray(3 * rate) { 1000 }
        mixer.mix(sound, 3 * rate, 1, rate, 0)
        assertEquals(350, sound[500].toInt())
        assertEquals("короткая пауза оригинал не возвращает", 350, sound[1300].toInt())
        assertEquals(1000, sound[2500].toInt())
    }

    @Test
    fun `original goes on when there is no voice yet`() {
        val sound = ShortArray(100) { 700 }
        mixer(Words(48_000, ShortArray(0))).mix(sound, 50, 2, 48_000, 90_000)
        assertEquals(List(100) { 700.toShort() }, sound.toList())
    }
}
