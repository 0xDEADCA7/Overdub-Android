package app.overdub.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.overdub.Network
import app.overdub.News
import app.overdub.WorkService
import app.overdub.storage.Entry
import app.overdub.storage.JsonFile
import app.overdub.storage.Options
import app.overdub.storage.Place
import app.overdub.storage.Prefs
import app.overdub.storage.Queue
import app.overdub.storage.Source
import app.overdub.storage.Vault
import app.overdub.translation.AuthRequired
import app.overdub.translation.Login
import app.overdub.translation.HOSTINGS
import app.overdub.translation.Hosting
import app.overdub.translation.Uploader
import app.overdub.words.Lang
import app.overdub.words.lang
import app.overdub.words.tr
import app.overdub.youtube.PLAYLIST_LIMIT
import app.overdub.youtube.PlaylistLink
import app.overdub.youtube.YouTube
import app.overdub.youtube.isVideoLink
import app.overdub.youtube.playlist
import bitrix.ui.Toasts
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

/** Что сделать, когда адреса ролика обновятся. */
private enum class After { Nothing, Watch, Save }

/**
 * Всё, что приложение помнит и делает. Живёт дольше экрана, поэтому перевод идёт и в свёрнутом приложении.
 * Обращаться только из главного потока.
 */
class Engine(internal val context: Context) {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val network = Network()
    internal val youtube = YouTube(network.http)
    internal val work = Work(context, network, youtube)
    private val vault = Vault(File(context.filesDir, "vault"))
    private val phoneLang = if (context.resources.configuration.locales[0].language in RUSSIAN) Lang.Ru else Lang.En
    private val prefsFile = JsonFile(File(context.filesDir, "prefs.json"), Prefs.serializer(), Prefs(to = if (phoneLang == Lang.Ru) "ru" else "en"))
    private val queueFile = JsonFile(File(context.filesDir, "queue.json"), Queue.serializer(), Queue())
    private val historyFile = JsonFile(File(context.filesDir, "history.json"), ListSerializer(Entry.serializer()), emptyList())
    private val shared = Shared(context)
    private val disk = Dispatchers.IO.limitedParallelism(1)

    private val known = MutableStateFlow(load().also { lang = it.prefs.lang ?: phoneLang })
    val state = known.asStateFlow()

    /** Поле со ссылкой. */
    val link = TextFieldState()
    val toasts = Toasts()
    val cinema = Cinema(this)
    val news = News(context)
    val updater = Updater(this)

    private val works = mutableMapOf<Long, Job>()
    private val renewals = mutableMapOf<Long, Job>()
    private val savings = mutableMapOf<Long, Job>()
    private val after = mutableMapOf<Long, After>()

    /** «Перевести» нажали раньше, чем стало известно содержимое ссылки. */
    private var submitImport = false

    init {
        val now = state.value
        network.follow(now.prefs.proxy, now.proxyAddress)
        shared.sweep(now.items.map(Item::source))
        keep({ it.prefs }, prefsFile::write)
        keep(State::saved, queueFile::write)
        keep(State::hostings, vault::write)
        keep({ state -> state.items.mapNotNull(Item::entry) }, historyFile::write)
        checkFiles()
    }

    private fun load(): State {
        val queue = queueFile.read()
        val done = historyFile.read().map { Item(it.id, it.source, status = Status.Done, place = it.place, listed = false, entry = it) }
        val waiting = queue.orders.map {
            val status = it.error?.let(Status::Failed) ?: Status.Queued
            Item(Random.nextLong(), it.source, it.title, status, options = it.options, place = it.place)
        }
        return State(prefsFile.read(), done + waiting, paused = queue.paused, account = vault.readAccount(), proxyAddress = vault.read(PROXY).orEmpty(), hostings = vault.readHostings())
    }

    /** Записывает часть состояния на диск, когда она меняется. */
    private fun <T> keep(part: (State) -> T, write: (T) -> Unit) {
        scope.launch {
            state.map(part).distinctUntilChanged().drop(1).collect { value ->
                try {
                    withContext(disk) { write(value) }
                } catch (error: IOException) {
                    change { it.copy(diskError = tr("Не сохранилось на телефоне: {}", error.message)) }
                }
            }
        }
    }

    internal fun change(change: (State) -> State) = known.update(change)

    internal fun changeItem(id: Long, change: (Item) -> Item) =
        known.update { state -> state.copy(items = state.items.map { if (it.id == id) change(it) else it }) }

    fun changePrefs(change: (Prefs) -> Prefs) {
        known.update { it.copy(prefs = change(it.prefs)) }
        lang = state.value.prefs.lang ?: phoneLang
        news.nameChannels()
        network.follow(state.value.prefs.proxy, state.value.proxyAddress)
        pump()
    }

    fun open(tab: Tab) = change { it.copy(tab = tab, page = null, editing = null) }

    fun open(page: Page?) = change { it.copy(page = page, editing = it.editing.takeIf { page != null }) }

    /** Приложение на экране: можно продолжить то, что прервалось в прошлый раз. */
    fun resume() {
        news.forget()
        checkFiles()
        pump()
        updater.keep()
    }

    /** Скачанные ролики могли удалить или перенести без нас. */
    private fun checkFiles() {
        scope.launch {
            for (item in state.value.items) {
                val file = item.entry?.saved ?: continue
                val exists = withContext(Dispatchers.IO) { Shelf.exists(context, file) }
                if (exists != item.hasFile) changeItem(item.id) { it.copy(hasFile = exists) }
            }
        }
    }

    // Что выбрано на вкладке «Перевод».

    /** Не добавляет то, что уже выбрано. */
    private fun choose(source: Source, title: String? = null): Boolean {
        if (state.value.chosen.any { it.source == source }) return false
        change { it.copy(items = it.items + Item(Random.nextLong(), source, title)) }
        return true
    }

    fun addFiles(files: List<Source.File>) {
        change { it.copy(import = Import.No) }
        files.forEach { choose(it) }
    }

    fun addLink() {
        val address = link.text.trim().toString()
        link.clearText()
        submitImport = false
        change { it.copy(import = Import.No) }
        val list = PlaylistLink.find(address)
        when {
            list == null -> choose(Source.Link(address))
            list.withVideo -> change { it.copy(import = Import.Ask(address, list)) }
            else -> load(list)
        }
    }

    /** Ссылка, которой поделились из другого приложения. */
    fun receive(address: String) {
        cinema.close()
        link.setTextAndPlaceCursorAtEnd(address)
        open(Tab.Translate)
    }

    /** Файлы, которыми поделились из другого приложения. */
    fun receive(files: List<Uri>) {
        cinema.close()
        open(Tab.Translate)
        change { it.copy(import = Import.Loading(if (files.size > 1) tr("Копирую файлы") else tr("Копирую файл"))) }
        scope.launch {
            try {
                for (file in files) choose(runInterruptible(Dispatchers.IO) { shared.copy(file) })
                change { it.copy(import = Import.No) }
                submitImported()
            } catch (error: Exception) {
                submitImport = false
                change { it.copy(import = Import.Failed(tr("Файл не открылся: {}", explain(error)))) }
            }
        }
    }

    /** Ответ на вопрос о ролике, открытом из плейлиста. */
    fun answer(asked: Import.Ask, whole: Boolean) {
        change { it.copy(import = Import.No) }
        if (whole) {
            load(asked.playlist)
        } else {
            choose(Source.Link(asked.link))
            submitImported()
        }
    }

    fun forgetImport() {
        submitImport = false
        change { it.copy(import = Import.No) }
    }

    private fun load(list: PlaylistLink) {
        change { it.copy(import = Import.Loading(tr("Открываю плейлист"))) }
        scope.launch {
            try {
                val found = runInterruptible(Dispatchers.IO) { youtube.playlist(list) }
                val added = found.videos.count { (address, title) -> choose(Source.Link(address), title) }
                val taken = found.videos.size + found.unavailable
                var report = tr("Плейлист «{}»: добавлено роликов {}", found.title, added)
                if (found.unavailable > 0) report += tr(", недоступно {}", found.unavailable)
                if (found.total > taken) report += tr(". Взяты первые {} из {}", PLAYLIST_LIMIT, found.total)
                change { it.copy(import = Import.Done(report)) }
                if (submitImported() && found.total > added) toasts.push(tr("Добавлено в очередь: {} из {}", added, found.total))
            } catch (error: Exception) {
                submitImport = false
                change { it.copy(import = Import.Failed(tr("Плейлист не открылся: {}", explain(error)))) }
            }
        }
    }

    // Очередь.

    /** Кнопка «Перевести»: берёт и ссылку, которую ещё не добавили. */
    fun translate() {
        if (isLink(link.text)) addLink()
        submitImport = state.value.import is Import.Ask || state.value.import is Import.Loading
        if (!submitImport) submit()
    }

    /** Завершает «Перевести», если кнопка ждала содержимого ссылки. */
    private fun submitImported(): Boolean {
        val submit = submitImport && !state.value.needsLogin 
        submitImport = false
        if (submit) submit()
        return submit
    }

    /** Отправляет выбранное в очередь с нынешними настройками и показывает её. */
    private fun submit() {
        val options = state.value.prefs.options
        val batch = Random.nextLong()
        // То же самое уже ждёт перевода с теми же настройками.
        val fresh = state.value.chosen.filter { item -> state.value.items.none { it.isPending && it.source == item.source && it.options == options } }
        val places = fresh.withIndex().associate { (index, item) -> item.id to Place(batch, index) }
        change { state ->
            val items = state.items.filter { !it.isChosen || it.id in places }
                .map { item -> places[item.id]?.let { item.copy(options = options, place = it) } ?: item }
            state.copy(items = items, import = Import.No, paused = false, page = null, tab = Tab.Queue)
        }
        toasts.push(
            when (fresh.size) {
                0 -> tr("Уже в очереди")
                1 -> tr("Добавлено в очередь")
                else -> tr("Добавлено в очередь: {}", fresh.size)
            },
        )
        pump()
    }

    fun pause() {
        works.values.forEach(Job::cancel)
        // Запрос к молчащему сайту обрывается не сразу, а на экране остановка видна тут же.
        change { state -> state.copy(paused = true, items = state.items.map { if (it.id in works) it.copy(status = Status.Queued) else it }) }
    }

    fun proceed() {
        change { it.copy(paused = false) }
        pump()
    }

    /** Запускает следующие записи из очереди, пока есть свободные места. */
    private fun pump() {
        val now = state.value
        if (!now.paused) {
            now.queue.filter { it.status == Status.Queued && it.id !in works && !it.lacksLogin(now.account) }
                .take((now.prefs.parallel - works.size).coerceAtLeast(0))
                .forEach { item -> works.run(item.id) { translate(item.id, item.source, item.options!!, Status.Queued) } }
        }
        WorkService.keep(context, isBusy)
    }

    val isBusy get() = works.isNotEmpty() || renewals.isNotEmpty() || savings.isNotEmpty()

    private fun MutableMap<Long, Job>.run(id: Long, work: suspend () -> Unit) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                work()
            } catch (error: Exception) {
                // Ошибки работы уже записаны, досюда доходит только отмена.
                if (!isCancelled()) throw error
            } finally {
                remove(id)
                pump()
            }
        }
        put(id, job)
        job.start()
    }

    /** Переводит запись и отмечает, чем это кончилось. [stopped] это состояние после отмены. */
    private suspend fun translate(id: Long, source: Source, options: Options, stopped: Status) {
        val isNew = state.value.item(id)?.entry == null
        changeItem(id) { it.copy(status = Status.Running(Progress(tr("Начинаю")))) }
        val status = try {
            val done = work.translate(source, options, state.value.account?.token, state.value.hosting, { title -> changeItem(id) { it.copy(title = title) } }) { progress ->
                changeItem(id) { it.copy(status = Status.Running(progress)) }
            }
            done.subtitles?.let { words -> withContext(disk) { subtitles(id).apply { parentFile?.mkdirs() }.writeText(words) } }
            changeItem(id) { item ->
                val entry = item.entry?.copy(stream = done.stream)
                    ?: Entry(id, source, done.title, options, System.currentTimeMillis(), done.stream, place = item.place)
                item.copy(entry = entry, warning = done.warning)
            }
            if (isNew) news.add(done.title, true, state.value)
            Status.Done
        } catch (error: Exception) {
            if (isCancelled()) {
                changeItem(id) { it.copy(status = stopped) }
                throw error
            }
            if (error is AuthRequired) signOut()
            changeItem(id) { it.copy(status = Status.Failed(explain(error, (it.status as? Status.Running)?.progress?.words))) }
            if (isNew) state.value.item(id)?.let { news.add(it.name, false, state.value) }
            return
        }
        changeItem(id) { it.copy(status = status) }
    }

    fun retry(id: Long) {
        changeItem(id) { it.copy(status = Status.Queued) }
        proceed()
    }

    /** Убирает запись со вкладки. Готовое остаётся в истории. */
    fun hide(id: Long) = hide { it.id == id }

    fun hideAll(tab: Tab) = hide { if (tab == Tab.Translate) it.isChosen else it.isQueued }

    private fun hide(which: (Item) -> Boolean) {
        val gone = state.value.items.filter(which).map(Item::id).toSet()
        gone.forEach { works[it]?.cancel() }
        state.value.items.filter { it.id in gone && it.entry == null }.forEach { shared.remove(it.source) }
        change { state ->
            state.copy(import = Import.No, items = state.items.filter { it.id !in gone || it.entry != null }.map { if (it.id in gone) it.copy(listed = false) else it })
        }
    }

    // Готовые переводы.

    /** Убирает записи из истории. Скачанные ролики не трогает. */
    fun forget(ids: List<Long>) {
        ids.forEach { id ->
            stop(id)
            subtitles(id).delete()
            state.value.item(id)?.let { shared.remove(it.source) }
        }
        change { state -> state.copy(items = state.items.filter { it.id !in ids }) }
    }

    fun stop(id: Long) {
        after.remove(id)
        renewals[id]?.cancel()
        savings[id]?.cancel()
    }

    fun watch(id: Long) {
        val item = state.value.item(id) ?: return
        if (item.entry?.live != null || item.hasFile) cinema.open(id) else renew(id, After.Watch)
    }

    /** Готовит ролик заранее, но не открывает. */
    internal fun prepare(id: Long) {
        val item = state.value.item(id) ?: return
        if (item.entry?.live == null && !item.hasFile && item.status == Status.Done) renew(id, After.Nothing)
    }

    /** Зритель ушёл из плеера: следующий ролик больше не должен открыться сам. */
    internal fun forgetPlans(id: Long) {
        after.remove(id)
    }

    /** Адреса живут недолго, поэтому старый ролик запрашивается заново с прежними настройками. */
    private fun renew(id: Long, then: After) {
        after[id] = then
        if (id in renewals) return
        val entry = state.value.item(id)?.entry ?: return
        if (entry.options.lively && state.value.account == null) {
            changeItem(id) { it.copy(status = Status.Failed(tr("Ролик озвучен живыми голосами: сначала войди в Яндекс в настройках"))) }
            return
        }
        renewals.run(id) {
            changeItem(id) { it.copy(renewing = true) }
            try {
                translate(id, entry.source, entry.options, Status.Done)
            } finally {
                changeItem(id) { it.copy(renewing = false) }
            }
            if (state.value.item(id)?.status == Status.Done) {
                when (after.remove(id)) {
                    // Пока адреса обновлялись, зритель мог открыть другой ролик.
                    After.Watch -> if (state.value.watching.let { it == null || (it.follow as? Follow.Opening)?.id == id }) cinema.open(id)
                    After.Save -> save(id)
                    After.Nothing, null -> Unit
                }
            }
        }
        WorkService.keep(context, true)
    }

    fun save(id: Long) {
        val entry = state.value.item(id)?.entry ?: return
        val stream = entry.live ?: return renew(id, After.Save)
        if (id in savings) return
        savings.run(id) {
            val saving = try {
                val file = work.save(entry, stream, readSubtitles(id), state.value.prefs) { progress -> changeItem(id) { it.copy(saving = Saving.Running(progress)) } }
                changeItem(id) { it.copy(entry = it.entry?.copy(saved = file.toString()), hasFile = true) }
                Saving.No
            } catch (error: Exception) {
                if (isCancelled()) Saving.No else Saving.Failed(explain(error))
            }
            changeItem(id) { it.copy(saving = saving) }
        }
        WorkService.keep(context, true)
    }

    private fun subtitles(id: Long) = File(context.filesDir, "subtitles/$id.srt")

    internal suspend fun readSubtitles(id: Long): String? = withContext(disk) { subtitles(id).takeIf(File::exists)?.readText() }

    // Аккаунт и прокси.

    /** Возвращает адрес страницы входа для браузера. */
    fun startSignIn(): String {
        val login = Login()
        change { it.copy(signIn = SignIn(login), signInError = null) }
        return login.address
    }

    fun finishSignIn(code: String) {
        val signIn = state.value.signIn ?: return
        change { it.copy(signIn = signIn.copy(busy = true), signInError = null) }
        scope.launch {
            try {
                val account = runInterruptible(Dispatchers.IO) { signIn.login.finish(network.http, code) }
                withContext(disk) { vault.write(account) }
                change { it.copy(account = account, signIn = null) }
                pump()
            } catch (error: Exception) {
                change { it.copy(signIn = signIn, signInError = explain(error)) }
            }
        }
    }

    fun cancelSignIn() = change { it.copy(signIn = null, signInError = null) }

    fun signOut() {
        vault.removeAccount()
        change { it.copy(account = null) }
    }

    /** Берёт адрес из поля целиком: пока его печатают, он ещё не действует. */
    fun useProxy(address: String, check: Boolean) {
        if (address != state.value.proxyAddress) {
            change { it.copy(proxyAddress = address, proxyCheck = ProxyCheck.No) }
            scope.launch(disk) { runCatching { if (address.isEmpty()) vault.remove(PROXY) else vault.write(PROXY, address) } }
        }
        network.follow(state.value.prefs.proxy, address)
        if (!check) return
        change { it.copy(proxyCheck = ProxyCheck.Running) }
        scope.launch {
            val result = try {
                ProxyCheck.Done(runInterruptible(Dispatchers.IO) { network.unreachable() })
            } catch (error: Exception) {
                ProxyCheck.Failed(explain(error))
            }
            // За время проверки адрес могли сменить.
            change { if (it.proxyAddress == address) it.copy(proxyCheck = result) else it }
        }
    }

    /** Открывает хостинг для правки, а без него заводит новый. */
    fun editHosting(hosting: Hosting?) =
        change { it.copy(page = Page.Hosting, editing = hosting ?: Hosting(UUID.randomUUID().toString(), "", ""), hostingCheck = null) }

    fun saveHosting(hosting: Hosting, isMain: Boolean) {
        val all = state.value.hostings
        val hostings = if (all.any { it.id == hosting.id }) all.map { if (it.id == hosting.id) hosting else it } else all + hosting
        val main = state.value.hosting.id
        val chosen = if (isMain) hosting.id else if (main == hosting.id) hostings.first { it.id != main }.id else main
        change { it.copy(hostings = hostings, prefs = it.prefs.copy(hosting = chosen), page = Page.Settings) }
    }

    fun removeHosting(id: String) = change { state -> state.copy(hostings = state.hostings.filter { it.id != id }, page = Page.Settings) }

    /** Возвращает хостинги, с которыми приложение ставится. Добавленные остаются. */
    fun restoreHostings() = change { state -> state.copy(hostings = HOSTINGS + state.hostings.filter { own -> HOSTINGS.none { it.id == own.id } }) }

    fun checkHosting(hosting: Hosting) {
        change { it.copy(hostingCheck = HostingCheck(hosting, Check.Running)) }
        scope.launch {
            val result = try {
                runInterruptible(Dispatchers.IO) { Uploader(network.http).test(hosting) }
                Check.Done
            } catch (error: Exception) {
                Check.Failed(explain(error))
            }
            change { if (it.hostingCheck?.hosting == hosting) it.copy(hostingCheck = HostingCheck(hosting, result)) else it }
        }
    }

    /** Папка для роликов из системного окна. Доступ к ней остаётся и после перезапуска. */
    fun useFolder(folder: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(folder, flags)
        changePrefs { it.copy(folder = folder.toString()) }
    }
}

/** На телефонах с этими языками приложение говорит по-русски, на остальных по-английски. */
private val RUSSIAN = setOf("ru", "be", "kk")

/** Отмена обрывает запрос, и он падает с ошибкой сети, которая ничего не значит. */
internal suspend fun isCancelled() = !currentCoroutineContext().isActive

/** Похоже ли это на ссылку, которую приложение умеет открывать. */
fun isLink(text: CharSequence): Boolean = isVideoLink(text.toString()) || PlaylistLink.find(text.toString()) != null

private const val PROXY = "proxy"
