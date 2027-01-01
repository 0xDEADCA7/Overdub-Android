package app.overdub.engine

import android.net.Uri
import android.os.PowerManager
import androidx.media3.common.Player
import app.overdub.Remote
import app.overdub.playback.About
import app.overdub.playback.DubPlayer
import app.overdub.playback.Web
import app.overdub.storage.Entry
import app.overdub.storage.Source
import app.overdub.storage.Stream
import app.overdub.translation.Cues
import app.overdub.youtube.BROWSER
import app.overdub.youtube.PART
import app.overdub.youtube.cover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Всё вокруг открытого плеера: где зритель остановился и что включить, когда ролик закончится. */
class Cinema(private val engine: Engine) {
    private val web = Web(engine.network.http, BROWSER, PART)
    private var show: Job? = null

    /** Управление с экрана блокировки и из шторки. */
    val remote = Remote(engine.context, engine.network.http)

    /** Прошлый ролик. Живёт, пока открывается следующий: без него пропало бы управление, а с ним и работа в фоне. */
    private var previous: DubPlayer? = null

    /** Не даёт телефону заснуть между роликами. Пока ролик играет, об этом заботится сам плеер. */
    private val lock = engine.context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "overdub:next")
        .apply { setReferenceCounted(false) }

    fun open(id: Long) {
        val item = engine.state.value.item(id) ?: return
        val entry = item.entry ?: return
        // Следующий ролик из пачки перенимает то, что зритель настроил в прошлом.
        val last = engine.state.value.watching?.dub?.let { Taste(it.player.playbackParameters.speed, it.mixer?.original, it.mixer?.translation) }
        finish()?.let {
            previous?.close()
            previous = it
        }
        engine.change { it.copy(watching = Watching(id, entry.title)) }
        show = engine.scope.launch {
            try {
                val dub = load(entry, item.hasFile)
                dub.mixer?.let {
                    it.original = last?.original ?: entry.options.volume
                    it.translation = last?.translation ?: 1f
                    it.ducked = engine.state.value.prefs.ducked
                }
                last?.let { dub.player.setPlaybackSpeed(it.speed) }
                if (!engine.news.isSeen) dub.showPicture(false)
                change { it.copy(dub = dub) }
                remote.show(dub.player)
                forgetPrevious()
                lock.release()
                val cues = engine.readSubtitles(id)?.let(::Cues)?.takeUnless(Cues::isEmpty)
                change { it.copy(cues = cues) }
                attend(id, dub)
            } catch (error: Exception) {
                if (isCancelled()) return@launch
                lock.release()
                change { it.copy(error = explain(error)) }
            }
        }
    }

    private suspend fun load(entry: Entry, hasFile: Boolean): DubPlayer {
        val stream = entry.live
        val about = About(entry.title, (entry.source as? Source.Link)?.let { cover(it.address) }?.let(Uri::parse))
        // В скачанном ролике озвучка уже сведена со звуком.
        if (stream == null) {
            check(hasFile)
            return DubPlayer(engine.context, web, about, listOf(Uri.parse(entry.saved)), null, entry.position)
        }
        val fresh = refresh(entry, stream)
        val voice = engine.work.voice(fresh.voice)
        engine.scope.launch(Dispatchers.IO) { runCatching(voice::decode) }
        return DubPlayer(engine.context, web, about, fresh.tracks.map(Uri::parse), voice, entry.position)
    }

    /** YouTube выдаёт адреса только для нынешнего подключения: после смены Wi-Fi на мобильную сеть нужны новые. */
    private suspend fun refresh(entry: Entry, stream: Stream): Stream {
        val source = entry.source as? Source.Link ?: return stream
        val tracks = runInterruptible(Dispatchers.IO) {
            if (stream.tracks.all(engine.youtube::serves)) return@runInterruptible stream.tracks
            engine.youtube.open(source.address).let { listOfNotNull(it.picture, it.sound) }
        }
        return stream.copy(tracks = tracks).also { new ->
            if (new != stream) engine.changeItem(entry.id) { it.copy(entry = it.entry?.copy(stream = new)) }
        }
    }

    /** Следит за роликом, пока его не закроют. */
    private suspend fun attend(id: Long, dub: DubPlayer) {
        var marked = 0
        while (true) {
            delay(TICK)
            if (++marked % MARKING == 0) mark(id, dub)
            if (!engine.state.value.prefs.autoplay || dub.duration == 0.0) continue
            val next = following(engine.state.value.items, id) ?: continue
            if (dub.duration - dub.position < AHEAD) engine.prepare(next.id)
            follow(next, dub.player.playbackState == Player.STATE_ENDED)
        }
    }

    private suspend fun follow(next: Item, ended: Boolean) {
        val follow = engine.state.value.watching?.follow
        when {
            !ended -> if (follow != Follow.No) change { it.copy(follow = Follow.No) }
            follow != Follow.No -> Unit
            // Отказаться некому: экран погашен или приложение свёрнуто.
            !engine.news.isSeen -> follow(next.id, next.name)
            else -> {
                for (left in PAUSE downTo 1) {
                    change { it.copy(follow = Follow.Soon(next.id, next.name, left)) }
                    delay(1000)
                    if (engine.state.value.watching?.follow !is Follow.Soon) return
                }
                follow(next.id, next.name)
            }
        }
    }

    private fun follow(id: Long, title: String) {
        lock.acquire(LIMIT)
        change { it.copy(follow = Follow.Opening(id, title)) }
        // Открывает следующий ролик не эта корутина: вместе с прошлым роликом закончится и она.
        engine.scope.launch { engine.watch(id) }
    }

    /** Зритель не стал ждать следующего ролика или отказался от него. */
    fun answer(now: Boolean) {
        val soon = engine.state.value.watching?.follow
        if (now && soon is Follow.Soon) return follow(soon.id, soon.title)
        if (soon is Follow.Opening) engine.forgetPlans(soon.id)
        change { it.copy(follow = Follow.Declined) }
    }

    fun close() {
        val dub = finish()
        engine.change { it.copy(watching = null) }
        remote.hide()
        dub?.close()
        forgetPrevious()
        lock.release()
    }

    /** Заканчивает просмотр и отдаёт плеер, который ещё надо закрыть. */
    private fun finish(): DubPlayer? {
        show?.cancel()
        val watching = engine.state.value.watching ?: return null
        (watching.follow as? Follow.Opening)?.let { engine.forgetPlans(it.id) }
        return watching.dub?.also {
            mark(watching.id, it)
            it.player.pause()
            it.showPicture(false)
        }
    }

    private fun forgetPrevious() {
        previous?.close()
        previous = null
    }

    /** Приложение свернули или погасили экран. Дальше ролик играет без картинки. */
    fun leave() {
        val watching = engine.state.value.watching ?: return
        watching.dub?.let {
            mark(watching.id, it)
            it.showPicture(false)
        }
    }

    /** Приложение снова на экране. */
    fun back() {
        engine.state.value.watching?.dub?.showPicture(true)
    }

    fun pause() {
        engine.state.value.watching?.dub?.player?.pause()
    }

    /** Играет ли сейчас ролик, на который есть смысл смотреть в окошке. */
    val isShowing get() = engine.state.value.watching?.dub?.player?.let { it.isPlaying && it.videoSize.height > 0 } == true

    /** Записывает в историю место, на котором сейчас ролик. */
    private fun mark(id: Long, dub: DubPlayer) {
        if (dub.duration == 0.0) return
        val position = bookmark(dub.position, dub.duration)
        engine.changeItem(id) { it.copy(entry = it.entry?.copy(position = position)) }
    }

    private fun change(change: (Watching) -> Watching) = engine.change { it.copy(watching = it.watching?.let(change)) }
}

private class Taste(val speed: Float, val original: Float?, val translation: Float?)

/** Как часто смотреть на ролик, в миллисекундах, и через сколько таких раз записывать место в нём. */
private const val TICK = 500L
private const val MARKING = 60

/** За сколько секунд до конца заранее обновить адреса следующего ролика: это занимает минуты. */
private const val AHEAD = 300.0

/** Сколько секунд ждать перед следующим роликом, чтобы его успели отменить. */
private const val PAUSE = 5

/** Сколько миллисекунд следующий ролик может открываться с погашенным экраном: адреса обновляются минутами. */
private const val LIMIT = 10 * 60_000L
