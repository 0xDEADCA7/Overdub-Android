package app.overdub.youtube

import app.overdub.words.tr
import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Плейлист из ссылки. [withVideo]: ссылка ведёт на ролик, открытый внутри него. */
data class PlaylistLink(val id: String, val withVideo: Boolean) {
    companion object {
        fun find(link: String): PlaylistLink? {
            val url = link.trim().toHttpUrlOrNull() ?: return null
            val short = url.host == "youtu.be"
            if (!short && url.host != "youtube.com" && !url.host.endsWith(".youtube.com")) return null
            // На RD начинаются бесконечные миксы, которые YouTube подбирает сам.
            val id = url.queryParameter("list")?.takeIf { it.isNotEmpty() && !it.startsWith("RD") } ?: return null
            return PlaylistLink(id, short && url.encodedPath.length > 1 || url.queryParameter("v") != null)
        }
    }
}

/** Ссылки и названия роликов плейлиста. [unavailable]: закрытые, удалённые и ещё не вышедшие. */
class Playlist(val title: String, val videos: List<Pair<String, String>>, val unavailable: Int, val total: Int)

/** Больше роликов из одного плейлиста не берётся. */
const val PLAYLIST_LIMIT = 200

/** Вызывать не из главного потока. */
fun YouTube.playlist(link: PlaylistLink): Playlist {
    val address = "https://www.youtube.com/playlist?list=${link.id}"
    val info = PlaylistInfo.getInfo(ServiceList.YouTube, address)
    val items: MutableList<InfoItem> = info.relatedItems.toMutableList()
    var next = info.nextPage
    while (next != null && items.size < PLAYLIST_LIMIT) {
        val page = PlaylistInfo.getMoreItems(ServiceList.YouTube, address, next)
        items += page.items
        next = page.nextPage
    }
    val taken = items.take(PLAYLIST_LIMIT)
    // Без длительности приходят закрытые и удалённые ролики, эфиры и премьеры.
    val videos = taken.filterIsInstance<StreamInfoItem>().filter { it.duration > 0 }.map { it.url to it.name }
    if (videos.isEmpty()) throw IOException(tr("В плейлисте нет доступных роликов"))
    return Playlist(info.name, videos, taken.size - videos.size, maxOf(info.streamCount.toInt(), items.size))
}
