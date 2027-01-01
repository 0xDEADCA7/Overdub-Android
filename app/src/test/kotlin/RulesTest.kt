package app.overdub

import app.overdub.engine.Item
import app.overdub.engine.Progress
import app.overdub.engine.Status
import app.overdub.engine.bookmark
import app.overdub.engine.explain
import app.overdub.engine.fileName
import app.overdub.engine.following
import app.overdub.engine.isNewer
import app.overdub.engine.tagged
import app.overdub.storage.Entry
import app.overdub.storage.Options
import app.overdub.storage.Place
import app.overdub.storage.ProxyMode
import app.overdub.storage.Source
import java.io.IOException
import java.net.Proxy
import java.net.SocketException
import javax.net.ssl.SSLException
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val options = Options("auto", "ru", 0.15f, "TmpFiles", subtitles = true, lively = false)

    private fun item(id: Long, batch: Long, index: Int, done: Boolean, status: Status = Status.Done) = Item(
        id, Source.Link("$id"), status = status, options = options, place = Place(batch, index),
        entry = if (done) Entry(id, Source.Link("$id"), "$id", options, 0, null) else null,
    )

    @Test
    fun `next one comes from the same batch in order`() {
        val items = listOf(item(1, 7, 0, true), item(2, 8, 1, true), item(4, 7, 2, true), item(3, 7, 1, true))
        assertEquals(3L, following(items, 1)?.id)
        assertEquals(4L, following(items, 3)?.id)
        assertEquals(null, following(items, 4))
    }

    @Test
    fun `waits for a translation but skips a failed one`() {
        assertEquals(null, following(listOf(item(1, 7, 0, true), item(2, 7, 1, false, Status.Queued), item(3, 7, 2, true)), 1))
        assertEquals(3L, following(listOf(item(1, 7, 0, true), item(2, 7, 1, false, Status.Failed("")), item(3, 7, 2, true)), 1)?.id)
    }

    @Test
    fun `barely started and finished videos begin again`() {
        assertEquals(0.0, bookmark(9.0, 600.0), 0.0)
        assertEquals(300.0, bookmark(300.0, 600.0), 0.0)
        assertEquals(0.0, bookmark(590.0, 600.0), 0.0)
    }

    @Test
    fun `titles become valid file names`() {
        assertEquals("Что Где Когда финал 1.5", fileName("Что? Где/Когда: \"финал\"\n1.5..."))
        assertEquals("Ролик", fileName(" ?? "))
        assertEquals(100, fileName("я".repeat(300)).length)
    }

    @Test
    fun `tells about the first video and the end of the queue`() {
        assertEquals("Перевод готов" to "А\nВ очереди ещё 2", message(1, 0, "А", 2))
        assertEquals(null, message(2, 0, "Б", 1))
        assertEquals("Очередь закончилась" to "Готово: 2, с ошибкой 1", message(2, 1, "В", 0))
    }

    @Test
    fun `proxy address is read in every common form`() {
        fun read(text: String) = ProxyAddress.parse(text)?.let { listOf(it.type, it.host, it.port, it.login, it.password) }
        assertEquals(listOf(Proxy.Type.HTTP, "1.2.3.4", 8080, null, null), read(" 1.2.3.4:8080 "))
        assertEquals(listOf(Proxy.Type.HTTP, "1.2.3.4", 8080, "me", "pa+ss"), read("1.2.3.4:8080:me:pa+ss"))
        assertEquals(listOf(Proxy.Type.SOCKS, "host.ru", 1080, "me", "p@s+s"), read("socks5://me:p%40s+s@host.ru:1080/"))
        for (wrong in listOf("", "host", "host:0", "host:99999", "ftp://host:1", ":80", "a b:80")) assertEquals(wrong, null, read(wrong))
    }

    @Test
    fun `nothing goes past a broken proxy`() {
        val network = Network()
        network.follow(ProxyMode.Custom, "oops")
        val error = assertThrows(IOException::class.java) { network.http.newCall(Request.Builder().url("http://127.0.0.1:1/").build()).execute() }
        assertTrue("прокси" in error.message!!)
    }

    @Test
    fun `versions are compared as numbers`() {
        assertTrue(isNewer("0.10.0", "0.9.9"))
        assertTrue(isNewer("1.0.0", "0.99.0"))
        for ((found, current) in listOf("0.2.0" to "0.2.0", "0.1.9" to "0.2.0", "1.0" to "0.2.0", "1.0.0-beta" to "0.2.0")) assertFalse(found, isNewer(found, current))
    }

    @Test
    fun `release page tells the version`() {
        val page = "https://github.com/0xDEADCA7/Overdub-Android/releases"
        assertEquals("1.2.3", tagged("$page/tag/v1.2.3"))
        for (other in listOf(page, "$page/tag/v1.2.3-beta", "$page/tag/1.2.3", "https://evil.example/releases/tag/v1.2.3")) assertEquals(other, null, tagged(other))
    }

    @Test
    fun `lost connection names the step and the site`() {
        val lost = runCatching { Network().http.newCall(Request.Builder().url("https://missing.invalid/").build()).execute() }.exceptionOrNull()!!
        assertEquals(
            "Связь оборвалась на шаге «Загружаю на хостинг: 45 %». Сайт missing.invalid не нашёлся. Выбери другой хостинг или попробуй с VPN, а если он включён, то без него",
            explain(lost, Progress("Загружаю на хостинг", 0.45f).words),
        )
        assertTrue(explain(SiteError("a.b", SSLException("handshake"))).startsWith("Сайт a.b не установил защищённое соединение."))
        assertTrue(explain(SocketException("Connection reset")).startsWith("Сайт оборвал соединение."))
        // Отказ самого сайта это не обрыв связи, и шаг ни при чём.
        assertEquals("Хостинг отказал", explain(IOException("Хостинг отказал"), "Загружаю"))
    }
}
