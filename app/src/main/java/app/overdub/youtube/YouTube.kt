package app.overdub.youtube

import java.io.IOException
import okhttp3.OkHttpClient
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

class YouTube(http: OkHttpClient) {
    init {
        NewPipe.init(HttpDownloader(http))
    }

    /** Узнаёт о ролике всё нужное. Вызывать не из главного потока. */
    fun open(link: String): Video {
        val info = StreamInfo.getInfo(ServiceList.YouTube, link)
        if (info.duration <= 0) throw IOException("Прямые эфиры не поддерживаются")
        // H.264 и AAC декодирует любой телефон.
        val sound = info.audioStreams.filter { it.playable() && it.format?.suffix == "m4a" && it.isOriginal() }
            .maxByOrNull { it.averageBitrate }
        val picture = info.videoOnlyStreams.filter { it.playable() && it.format?.suffix == "mp4" && it.codec.orEmpty().startsWith("avc") }
            .filter { minOf(it.width, it.height) <= MAX_SIDE }
            .maxByOrNull { it.width * it.height }
        if (picture != null && sound != null) {
            return Video(info.name, page(info.id), info.duration.toDouble(), picture.content, sound.content)
        }
        val whole = info.videoStreams.filter { it.playable() }.maxByOrNull { it.height }
            ?: throw IOException("YouTube не отдал ролик в подходящем виде")
        return Video(info.name, page(info.id), info.duration.toDouble(), whole.content, null)
    }
}

/** Похоже ли это на ссылку на ролик YouTube. */
fun isVideoLink(link: String): Boolean =
    runCatching { ServiceList.YouTube.streamLHFactory.acceptUrl(link.trim()) }.getOrDefault(false)

private fun page(id: String) = "https://youtu.be/$id"

private fun Stream.playable() = isUrl && deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP

/** У роликов с автоматическим дубляжом дорожек несколько, а переводить нужно ту, что записал автор. */
private fun org.schabi.newpipe.extractor.stream.AudioStream.isOriginal() =
    audioTrackType == null || audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL

/** Экрану телефона больше ни к чему. */
private const val MAX_SIDE = 1080
