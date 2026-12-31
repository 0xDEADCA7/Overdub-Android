package app.overdub

import app.overdub.translation.Hosting
import app.overdub.translation.Translator
import app.overdub.translation.Yandex
import app.overdub.youtube.YouTube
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

    @Test
    fun `video gets a voice`() = runBlocking {
        val link: String? = System.getProperty("live")
        assumeNotNull(link)
        val video = YouTube(http).open(link!!)
        println("${video.title}: ${video.duration} с, отдельный звук: ${video.sound != null}")
        for (address in listOfNotNull(video.picture, video.sound)) {
            val part = Request.Builder().url(address).header("Range", "bytes=0-9").build()
            http.newCall(part).execute().use { println("поток: ${it.code} ${it.header("Content-Range")}"); assertEquals(206, it.code) }
        }
        val sound = { fetch(http, video.sound ?: video.picture, File.createTempFile("sound", ".mp4")) }
        val voice = Translator(Yandex(http), Hosting(http))
            .voice(video.page, video.duration, "auto", "ru", sound) { println("этап: $it") }
        http.newCall(Request.Builder().url(voice).build()).execute().use { println("озвучка: ${it.code} ${it.body.contentType()} ${it.body.contentLength()}") }
    }
}
