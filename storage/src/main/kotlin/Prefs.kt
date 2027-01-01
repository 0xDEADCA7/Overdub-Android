package app.overdub.storage

import app.overdub.translation.Hosting
import app.overdub.translation.isLivelySupported
import kotlinx.serialization.Serializable

enum class ProxyMode { System, Direct, Custom }

/** Настройки приложения. Адреса прокси здесь нет: в нём бывает пароль, поэтому он лежит в [Vault]. */
@Serializable
data class Prefs(
    val proxy: ProxyMode = ProxyMode.System,
    /** Папка, которую выбрали в системном окне. Пусто, если «Загрузки». */
    val folder: String? = null,
    /** Короткая сторона картинки, до которой скачивается ролик. */
    val quality: Int = 1080,
    /** Сколько роликов переводить одновременно. */
    val parallel: Int = 3,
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
    val voiceOver: Boolean = true,
    val volume: Float = 0.15f,
    val subtitles: Boolean = true,
    val lively: Boolean = false,
    val hosting: Hosting = Hosting.TmpFiles,
) {
    val options get() = Options(from, to, if (voiceOver) volume else 0f, hosting, subtitles, lively && isLivelySupported(to))
}

val QUALITIES = listOf(480, 720, 1080)
val PARALLEL = 1..5
