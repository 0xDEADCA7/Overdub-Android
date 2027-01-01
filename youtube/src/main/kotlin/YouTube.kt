package app.overdub.youtube

import app.overdub.words.tr
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Ролик и адреса, по которым его можно смотреть. Адреса живут несколько часов. */
data class Video(
    val title: String,
    /** Короткий адрес страницы, по нему ролик узнаёт Яндекс. */
    val page: String,
    /** В секундах. */
    val duration: Double,
    val picture: String,
    /** Отдельный поток со звуком. Пусто, если звук есть уже в [picture]. */
    val sound: String?,
)

class YouTube(private val http: OkHttpClient) {
    init {
        NewPipe.init(HttpDownloader(http))
    }

    /**
     * Узнаёт о ролике всё нужное. Картинка будет не выше [side] по короткой стороне. Вызывать не из главного потока.
     *
     * Примерно каждый четвёртый раз YouTube выдаёт адреса, по которым отдаёт только начало, а дальше отвечает 403.
     * Ждать бесполезно, помогают новые адреса.
     */
    fun open(link: String, side: Int = MAX_SIDE): Video {
        repeat(ATTEMPTS) {
            val video = find(link, side)
            if (listOfNotNull(video.picture, video.sound).all(::serves)) return video
        }
        throw IOException(tr("YouTube не отдаёт этот ролик целиком, попробуй позже"))
    }

    /** Отдаёт ли YouTube больше, чем самое начало. Сами данные не скачивает. */
    fun serves(address: String): Boolean {
        val request = Request.Builder().url(address).header("User-Agent", BROWSER).header("Range", "bytes=0-${PART - 1}").build()
        val call = http.newCall(request)
        return call.execute().use { response -> response.isSuccessful.also { call.cancel() } }
    }

    private fun find(link: String, side: Int): Video {
        val info = StreamInfo.getInfo(ServiceList.YouTube, link)
        if (info.duration <= 0) throw IOException(tr("Прямые эфиры не поддерживаются"))
        // H.264 и AAC декодирует любой телефон.
        val sound = info.audioStreams.filter { it.playable() && it.format?.suffix == "m4a" && it.isOriginal() }
            .maxByOrNull { it.averageBitrate }
        val picture = info.videoOnlyStreams.filter { it.playable() && it.format?.suffix == "mp4" && it.codec.orEmpty().startsWith("avc") }
            .filter { minOf(it.width, it.height) <= side }
            .maxByOrNull { it.width * it.height }
        if (picture != null && sound != null) {
            return Video(info.name, page(info.id), info.duration.toDouble(), picture.content, sound.content)
        }
        val whole = info.videoStreams.filter { it.playable() }.maxByOrNull { it.height }
            ?: throw IOException(tr("YouTube не отдал ролик в подходящем виде"))
        return Video(info.name, page(info.id), info.duration.toDouble(), whole.content, null)
    }
}

/** Похоже ли это на ссылку на ролик YouTube. */
fun isVideoLink(link: String): Boolean =
    runCatching { ServiceList.YouTube.streamLHFactory.acceptUrl(link.trim()) }.getOrDefault(false)

/** Обложка ролика, если [link] ведёт на YouTube. */
fun cover(link: String): String? =
    runCatching { "https://i.ytimg.com/vi/${ServiceList.YouTube.streamLHFactory.fromUrl(link).id}/hqdefault.jpg" }.getOrNull()

private fun page(id: String) = "https://youtu.be/$id"

private fun Stream.playable() = isUrl && deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP

/** У роликов с автоматическим дубляжом дорожек несколько, а переводить нужно ту, что записал автор. */
private fun org.schabi.newpipe.extractor.stream.AudioStream.isOriginal() =
    audioTrackType == null || audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL

private const val ATTEMPTS = 6

/** Экрану телефона больше ни к чему. */
private const val MAX_SIDE = 1080
