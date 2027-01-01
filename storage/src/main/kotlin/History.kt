package app.overdub.storage

import kotlinx.serialization.Serializable

/** Что переводить: ссылка или файл на телефоне. */
@Serializable
sealed interface Source {
    @Serializable
    data class Link(val address: String) : Source

    @Serializable
    data class File(val uri: String, val name: String) : Source
}

/**
 * С какими настройками переводить. Токена здесь нет, его место только в [Vault].
 * Хостинга тоже нет: он на перевод не влияет, и при повторе нужен тот, который выбран сейчас.
 */
@Serializable
data class Options(
    val from: String,
    val to: String,
    /** Громкость оригинала под переводом, от 0 до 1. */
    val volume: Float,
    val subtitles: Boolean,
    val lively: Boolean,
)

/** Место среди того, что отправили на перевод вместе: одним плейлистом или одним нажатием. */
@Serializable
data class Place(val batch: Long, val index: Int)

/** Адреса для просмотра. Живут они недолго, [taken] это время получения в миллисекундах. */
@Serializable
data class Stream(val tracks: List<String>, val voice: String, val taken: Long) {
    fun isLive(now: Long = System.currentTimeMillis()) = now - taken in 0..LIFETIME
}

/** Яндекс подписывает ссылки на озвучку на два часа, берём с запасом. */
private const val LIFETIME = 110 * 60_000L

/** Готовый перевод. */
@Serializable
data class Entry(
    val id: Long,
    val source: Source,
    val title: String,
    val options: Options,
    /** Когда перевод был готов впервые, в миллисекундах. */
    val finished: Long,
    val stream: Stream?,
    /** Скачанный ролик с уже сведённым звуком. */
    val saved: String? = null,
    val place: Place? = null,
    /** С какой секунды смотреть дальше. Ноль, если ролик ещё не начинали или уже досмотрели. */
    val position: Double = 0.0,
) {
    /** Адреса, которые ещё работают. Когда они устарели, перевод нужно запросить снова. */
    val live get() = stream?.takeIf(Stream::isLive)

    /** Есть ли в названии все слова из [query]. Ролик находится и по куску ссылки. */
    fun matches(query: String): Boolean {
        val asked = plain(query.trim())
        val name = plain(title)
        return asked.split(Regex("\\s+")).all { it in name } || source is Source.Link && asked in plain(source.address)
    }
}

private fun plain(text: String) = text.lowercase().replace('ё', 'е')

/** Запись, которую отправили на перевод, но ещё не перевели. */
@Serializable
data class Order(val source: Source, val title: String?, val options: Options, val place: Place, val error: String?)

@Serializable
data class Queue(
    /** Очередь остановили кнопкой, сама она не продолжится. */
    val paused: Boolean = false,
    val orders: List<Order> = emptyList(),
)
