package app.overdub.engine

import app.overdub.SiteError
import app.overdub.words.tr
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import okhttp3.internal.http2.StreamResetException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException

/** Ошибка словами, которые помогут что-то сделать. [step] это то, чем приложение было занято: при обрыве связи важно, где он случился. */
fun explain(error: Throwable, step: String? = null): String {
    val lost = lost(error)
    return when {
        lost != null -> {
            val place = if (step != null) tr("Связь оборвалась на шаге «{}». ", step) else ""
            // Хостинг легко сменить, а другие сайты заменить нечем.
            val advice = if (step?.startsWith(tr(UPLOADING)) == true) tr("Выбери другой хостинг или попробуй с VPN, а если он включён, то без него") else tr("Проверь интернет или попробуй с VPN, а если он включён, то без него")
            "$place$lost. $advice"
        }
        error is IOException -> error.message ?: tr("Нет связи с сайтом")
        error is ContentNotAvailableException -> tr("YouTube не отдаёт этот ролик: он удалён, закрыт или доступен не всем")
        error is ExtractionException -> tr("YouTube не открыл ролик: {}", error.message)
        error is SecurityException -> tr("Нет доступа к файлу, выбери его ещё раз")
        else -> tr("Не получилось: {}", error.message ?: error.javaClass.simpleName)
    }
}

/** Что случилось со связью. Пусто, если дело не в ней. */
private fun lost(error: Throwable): String? {
    val site = (error as? SiteError)?.site?.let { tr("Сайт {}", it) } ?: tr("Сайт")
    return when (if (error is SiteError) error.cause else error) {
        is UnknownHostException -> tr("{} не нашёлся", site)
        is InterruptedIOException -> tr("{} слишком долго не отвечает", site)
        is ConnectException -> tr("{} не принимает соединение", site)
        is SSLException -> tr("{} не установил защищённое соединение", site)
        // Остальное от самого запроса или обрыв посреди скачивания.
        is SocketException, is EOFException, is ProtocolException, is StreamResetException -> tr("{} оборвал соединение", site)
        else -> if (error is SiteError) tr("{} оборвал соединение", site) else null
    }
}
