package app.overdub.translation

import java.io.IOException
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class YandexTest {
    /** Те же байты проверяет тест в версии для Windows. */
    @Test
    fun `request matches the wire format`() {
        val request = TranslationRequest(
            url = "u", firstRequest = true, duration = 1.0, unknown0 = true,
            language = "en", responseLanguage = "ru", unknown2 = true, configVersion = 2,
        )
        val expected = "1a017528013100000000 0000f03f3801 4202656e 72027275 7801 800102".replace(" ", "")
        assertArrayEquals(expected.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), ProtoBuf.encodeToByteArray(request))
    }

    @Test
    fun `partial voice is not treated as ready`() {
        assertEquals(Reply.Waiting(30), interpret(TranslationResponse(url = "https://part", status = 5, remainingTime = 30)))
    }

    @Test
    fun `failure keeps the reason`() {
        assertEquals(Reply.Refused("нет речи"), interpret(TranslationResponse(message = "нет речи")))
        assertThrows(IOException::class.java) { interpret(TranslationResponse(status = 1)) }
    }

    @Test
    fun `direct link is taken from the page`() {
        val page = """<a class="download" href="https://tmpfiles.org/dl/1/audio.mp4?a=1&amp;b=2">"""
        assertEquals("https://tmpfiles.org/dl/1/audio.mp4?a=1&b=2", directLink(page))
    }

    @Test
    fun `lively voices are asked for and may be missing`() {
        val request = TranslationRequest("u", true, 1.0, true, "en", false, "ru", true, 2, useLivelyVoice = true)
        assertArrayEquals(byteArrayOf(0x90.toByte(), 1, 1), ProtoBuf.encodeToByteArray(request).takeLast(3).toByteArray())
        assertEquals(Reply.LivelyUnavailable, interpret(TranslationResponse(message = "Доступна только Обычная озвучка")))
        assertEquals(Reply.Ready("v", true), interpret(TranslationResponse(url = "v", status = 1, isLivelyVoice = true)))
        assertEquals(Reply.AuthRequired, interpret(TranslationResponse(status = 7)))
    }
}
