package app.overdub.storage

import app.overdub.translation.HOSTINGS
import app.overdub.translation.isLivelySupported
import app.overdub.words.Lang
import kotlinx.serialization.Serializable

enum class ProxyMode { System, Direct, Custom }

/** Настройки приложения. Адреса прокси здесь нет: в нём бывает пароль, поэтому он лежит в [Vault]. */
@Serializable
data class Prefs(
    /** Язык приложения. Пусто, если как в телефоне. */
    val lang: Lang? = null,
    val proxy: ProxyMode = ProxyMode.System,
    /** Папка, которую выбрали в системном окне. Пусто, если «Загрузки». */
    val folder: String? = null,
    /** Короткая сторона картинки, до которой скачивается ролик. */
    val quality: Int = 1080,
    /** Сколько роликов переводить одновременно. */
    val parallel: Int = 3,
    /** Громкость оригинала, от 0 до 1. */
    val original: Float = 0.15f,
    /** Какая доля громкости остаётся оригиналу, пока говорит перевод. */
    val ducked: Float = 0.35f,
    /** После конца ролика включать следующий из тех, что переводились вместе с ним. */
    val autoplay: Boolean = true,
    /** Перематывать двойным нажатием и ускорять удержанием. */
    val gestures: Boolean = true,
    /** Раз в день узнавать, не вышла ли новая версия. */
    val updates: Boolean = true,
    // Последний выбор на вкладке «Перевод».
    val from: String = "auto",
    val to: String = "ru",
    val lively: Boolean = false,
    /** Какой из хостингов в настройках. Сами они лежат в [Vault]: в них бывают ключи. */
    val hosting: String = HOSTINGS.first().id,
) {
    val options get() = Options(from, to, lively && isLivelySupported(to))
}

val QUALITIES = listOf(480, 720, 1080)
val PARALLEL = 1..5
