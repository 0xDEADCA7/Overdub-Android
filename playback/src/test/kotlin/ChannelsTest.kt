package app.overdub.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelsTest {
    @Test
    fun `any sound becomes mono or stereo`() {
        for (count in 1..2) assertEquals(List(6) { count }, matrices(count).map { it.outputChannelCount })
    }

    @Test
    fun `sides stay apart and the center goes to both`() {
        val (mono, stereo) = matrices(2)
        assertEquals(1f, mono.getMixingCoefficient(0, 1))
        assertEquals(listOf(1f, 0f, 0f, 1f), listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1).map { (from, to) -> stereo.getMixingCoefficient(from, to) })
        val surround = matrices(2)[5]
        assertEquals(surround.getMixingCoefficient(2, 0), surround.getMixingCoefficient(2, 1))
        assertEquals(0f, surround.getMixingCoefficient(4, 1))
        assertEquals(1f, (0..5).map { surround.getMixingCoefficient(it, 0) }.sum(), 0.001f)
    }
}
