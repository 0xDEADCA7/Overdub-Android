package app.overdub.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlesTest {
    @Test
    fun `yandex reply becomes srt`() {
        val reply = """{"containsTokens":false,"subtitles":[
            {"text":" ","startMs":0,"durationMs":1},
            {"text":"Привет","startMs":32020.000000000004,"durationMs":4740.0,"speakerId":"0","tokens":[]}]}"""
        assertEquals("1\n00:00:32,020 --> 00:00:36,760\nПривет\n\n", toSrt(reply))
    }

    @Test
    fun `finds the line for the moment`() {
        val cues = Cues("1\r\n00:00:01,500 --> 00:00:02,000\r\nРаз\r\nдва\r\n\r\nмусор\n\n2\n01:00:00,000 --> 01:00:01,000\nТри\n")
        assertEquals(null, cues.at(1.4))
        assertEquals("Раз\nдва", cues.at(1.5))
        assertEquals(null, cues.at(2.0))
        assertEquals("Три", cues.at(3600.5))
        assertTrue(Cues("").isEmpty)
    }
}
