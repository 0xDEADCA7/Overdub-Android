package app.overdub

import app.overdub.translation.HOSTINGS
import app.overdub.translation.Order
import app.overdub.translation.Stage
import app.overdub.translation.Translator
import app.overdub.translation.Uploader
import app.overdub.translation.Yandex
import app.overdub.youtube.PlaylistLink
import app.overdub.youtube.YouTube
import app.overdub.youtube.fetch
import app.overdub.youtube.playlist
import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Test

/** Настоящие YouTube и Яндекс, поэтому запускается только по просьбе: `./gradlew test -Plive=<ссылка>`. */
class LiveTest {
    private val http = OkHttpClient()
    private val translator = Translator(Yandex(http), Uploader(http))
    private val order = Order("auto", "ru", HOSTINGS.first(), null)
    private val link: String? = System.getProperty("live")

    @Test
    fun `video gets a voice and subtitles`() = runBlocking {
        assumeNotNull(link)
        val video = YouTube(http).open(link!!)
        println("${video.title}: ${video.duration} с, отдельный звук: ${video.sound != null}")
        for (address in listOfNotNull(video.picture, video.sound)) {
            val part = Request.Builder().url(address).header("Range", "bytes=0-9").build()
            http.newCall(part).execute().use { println("поток: ${it.code} ${it.header("Content-Range")}"); assertEquals(206, it.code) }
        }
        val sound = suspend { fetch(http, video.sound ?: video.picture, File.createTempFile("sound", ".mp4")) }
        val voice = translator.voice(video.page, video.duration, order, sound) { report(it) }
        http.newCall(Request.Builder().url(voice.address).build()).execute().use { println("озвучка: ${it.code} ${it.body.contentType()} ${it.body.contentLength()}") }
        println(translator.subtitles(voice.link, order) {}.take(200))
    }

    /** Так переводятся файлы: Яндекс получает звук с хостинга. */
    @Test
    fun `uploaded sound gets a voice`() = runBlocking {
        assumeNotNull(link)
        val video = YouTube(http).open(link!!)
        val sound = suspend { fetch(http, video.sound!!, File.createTempFile("sound", ".mp4")) }
        val voice = translator.voice(null, video.duration, order, sound) { report(it) }
        println("озвучка файла готова: ${voice.address.isNotEmpty()}")
    }

    /** Отвечают ли хостинги, с которыми приложение ставится. */
    @Test
    fun `hostings take a file`() {
        assumeNotNull(link)
        for (hosting in HOSTINGS) println("${hosting.title}: ${runCatching { Uploader(http).test(hosting) }.exceptionOrNull() ?: "работает"}")
    }

    @Test
    fun `playlist opens`() {
        val found = System.getProperty("live")?.let(PlaylistLink::find)
        assumeNotNull(found)
        val list = YouTube(http).playlist(found!!)
        println("${list.title}: ${list.videos.size} из ${list.total}, недоступно ${list.unavailable}; ${list.videos.first()}")
    }

    private var last: Stage? = null

    /** Доли сменяются сотни раз, поэтому печатается только новый этап. */
    private fun report(stage: Stage) {
        if (stage::class != last?.let { it::class }) println("этап: $stage")
        last = stage
    }
}
