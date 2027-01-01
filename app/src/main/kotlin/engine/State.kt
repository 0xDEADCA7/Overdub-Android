package app.overdub.engine

import app.overdub.playback.DubPlayer
import app.overdub.storage.Entry
import app.overdub.storage.Options
import app.overdub.storage.Order
import app.overdub.storage.Place
import app.overdub.storage.Prefs
import app.overdub.storage.Queue
import app.overdub.storage.Source
import app.overdub.translation.Account
import app.overdub.translation.Cues
import app.overdub.translation.HOSTINGS
import app.overdub.translation.Hosting
import app.overdub.translation.Login
import app.overdub.translation.Stage
import app.overdub.words.tr
import app.overdub.youtube.PlaylistLink

/** Чем занята работа. [part] от 0 до 1, если долю можно посчитать. */
data class Progress(val label: String, val part: Float? = null) {
    val words get() = if (part == null) label else "$label: ${(part * 100).toInt()} %"

    companion object {
        fun of(stage: Stage) = when (stage) {
            Stage.Opening -> Progress(tr("Открываю ссылку"))
            is Stage.Downloading -> Progress(tr("Яндекс не берёт ссылку, достаю звук"), stage.part)
            is Stage.Preparing -> Progress(tr("Готовлю звук"), stage.part)
            is Stage.Uploading -> Progress(tr(UPLOADING), stage.part)
            is Stage.Translating -> Progress(
                when (val seconds = stage.seconds) {
                    null -> tr("Яндекс переводит")
                    in 0..59 -> tr("Яндекс переводит, осталось около {} с", seconds)
                    else -> tr("Яндекс переводит, осталось около {} мин", (seconds + 59) / 60)
                },
            )
            Stage.Subtitles -> Progress(tr("Забираю субтитры"))
        }
    }
}

internal const val UPLOADING = "Загружаю на хостинг"

sealed interface Status {
    data object Queued : Status
    data class Running(val progress: Progress) : Status
    data object Done : Status
    data class Failed(val error: String) : Status
}

/** Сохранение на телефон ролика, который уже можно смотреть. */
sealed interface Saving {
    data object No : Saving
    data class Running(val progress: Progress) : Saving
    data class Failed(val error: String) : Saving
}

data class Item(
    val id: Long,
    val source: Source,
    /** Название, пока готового перевода ещё нет. */
    val title: String? = null,
    val status: Status = Status.Queued,
    val saving: Saving = Saving.No,
    /** С какими настройками переводить. Пусто, пока запись не отправлена в очередь. */
    val options: Options? = null,
    val place: Place? = null,
    /** Показывать ли на вкладках «Перевод» и «Очередь». */
    val listed: Boolean = true,
    /** Готовый перевод. Он же лежит в истории на диске. */
    val entry: Entry? = null,
    val warning: String? = null,
    /** Перевод запрашивается снова, потому что прежние адреса устарели. */
    val renewing: Boolean = false,
    /** Лежит ли скачанный ролик на своём месте. */
    val hasFile: Boolean = false,
) {
    val name
        get() = entry?.title ?: title ?: when (source) {
            is Source.Link -> source.address
            is Source.File -> source.name
        }
    val isChosen get() = listed && options == null
    val isQueued get() = listed && options != null

    /** Ждёт перевода или переводится. */
    val isPending get() = isQueued && entry == null && status !is Status.Failed
    val hasFailed get() = entry == null && status is Status.Failed

    fun lacksLogin(account: Account?) = account == null && options?.lively == true

    /** Как эта запись хранится в очереди на диске. Готовые лежат уже в истории. */
    fun toOrder(): Order? {
        if (!isQueued || entry != null) return null
        return Order(source, title, options!!, place!!, (status as? Status.Failed)?.error)
    }
}

/** Что происходит с плейлистом из последней ссылки. */
sealed interface Import {
    data object No : Import

    /** Ссылка на ролик внутри плейлиста: непонятно, что из них нужно. */
    data class Ask(val link: String, val playlist: PlaylistLink) : Import

    /** [words]: чем занято приложение. */
    data class Loading(val words: String) : Import
    data class Done(val report: String) : Import
    data class Failed(val error: String) : Import
}

enum class Tab(val title: String) { Translate("Перевод"), Queue("Очередь"), History("История") }

/** Страница поверх вкладок, с неё возвращаются кнопкой «Назад». */
enum class Page(val title: String, val parent: Page? = null) {
    Settings("Настройки"),
    Hosting("Хостинг", Settings),

    /** Всё, что выбрано, но ещё не отправлено на перевод. */
    Chosen("Выбранное"),
}

/** Что будет после конца ролика. */
sealed interface Follow {
    data object No : Follow
    data class Soon(val id: Long, val title: String, val seconds: Int) : Follow
    data class Opening(val id: Long, val title: String) : Follow

    /** Зритель отказался. */
    data object Declined : Follow
}

/** Открытый плеер. Пока [dub] пуст, ролик загружается. */
data class Watching(
    val id: Long,
    val title: String,
    val dub: DubPlayer? = null,
    val cues: Cues? = null,
    val error: String? = null,
    val follow: Follow = Follow.No,
)

data class SignIn(val login: Login, val busy: Boolean = false)

sealed interface ProxyCheck {
    data object No : ProxyCheck
    data object Running : ProxyCheck
    data class Done(val missing: List<String>) : ProxyCheck
    data class Failed(val error: String) : ProxyCheck
}

/** Проверка хостинга. Она относится только к тем полям, с которыми началась. */
data class HostingCheck(val hosting: Hosting, val result: Check)

sealed interface Check {
    data object Running : Check
    data object Done : Check
    data class Failed(val error: String) : Check
}

/** Обновление самого приложения. */
sealed interface Update {
    data object Idle : Update
    data object Checking : Update

    /** Релизов ещё не было. */
    data object NoReleases : Update
    data object Latest : Update
    data class Found(val version: String) : Update
    data class Loading(val version: String, val part: Float) : Update
    data class Failed(val error: String) : Update
}

data class State(
    val prefs: Prefs = Prefs(),
    val items: List<Item> = emptyList(),
    val tab: Tab = Tab.Translate,
    val page: Page? = null,
    val import: Import = Import.No,
    val paused: Boolean = false,
    val watching: Watching? = null,
    val account: Account? = null,
    val signIn: SignIn? = null,
    val signInError: String? = null,
    val proxyAddress: String = "",
    val proxyCheck: ProxyCheck = ProxyCheck.No,
    val hostings: List<Hosting> = HOSTINGS,
    /** Хостинг, который сейчас правят. Нового ещё нет в [hostings]. */
    val editing: Hosting? = null,
    val hostingCheck: HostingCheck? = null,
    val update: Update = Update.Idle,
    /** Почему очередь, история или настройки не сохранились. */
    val diskError: String? = null,
) {
    val chosen get() = items.filter(Item::isChosen)
    val queue get() = items.filter(Item::isQueued)
    val history get() = items.filter { it.entry != null }.sortedByDescending { it.entry!!.finished }

    /** Без входа живых голосов не будет. */
    val needsLogin get() = prefs.options.lively && account == null

    /** Выбранный хостинг могли удалить. */
    val hosting get() = hostings.find { it.id == prefs.hosting } ?: hostings.first()

    fun item(id: Long) = items.find { it.id == id }
    fun saved() = Queue(paused, items.mapNotNull(Item::toOrder))
}

/** Ролик, который идёт после [id] в той же пачке. Если его ещё не перевели, перескакивать через него нельзя. */
fun following(items: List<Item>, id: Long): Item? {
    val place = items.find { it.id == id }?.place ?: return null
    return items
        .filter { it.place?.batch == place.batch && it.place.index > place.index && !it.hasFailed }
        .minByOrNull { it.place!!.index }
        ?.takeIf { it.entry != null }
}

/** Место, с которого стоит продолжить. Едва начатый и досмотренный ролик пойдут сначала. */
fun bookmark(position: Double, duration: Double) = if (position < BEGUN || position > duration - CREDITS) 0.0 else position

private const val BEGUN = 10.0
private const val CREDITS = 15.0
