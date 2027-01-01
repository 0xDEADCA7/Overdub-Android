package app.overdub.engine

import app.overdub.SiteError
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
            val place = if (step != null) "Связь оборвалась на шаге «$step». " else ""
            // Хостинг легко сменить, а другие сайты заменить нечем.
            val advice = if (step?.startsWith(UPLOADING) == true) "Выбери другой хостинг или попробуй" else "Проверь интернет или попробуй"
            "$place$lost. $advice с VPN, а если он включён, то без него"
        }
        error is IOException -> error.message ?: "Нет связи с сайтом"
        error is ContentNotAvailableException -> "YouTube не отдаёт этот ролик: он удалён, закрыт или доступен не всем"
        error is ExtractionException -> "YouTube не открыл ролик: ${error.message}"
        error is SecurityException -> "Нет доступа к файлу, выбери его ещё раз"
        else -> "Не получилось: ${error.message ?: error.javaClass.simpleName}"
    }
}

/** Что случилось со связью. Пусто, если дело не в ней. */
private fun lost(error: Throwable): String? {
    val site = (error as? SiteError)?.site?.let { "Сайт $it" } ?: "Сайт"
    return when (if (error is SiteError) error.cause else error) {
        is UnknownHostException -> "$site не нашёлся"
        is InterruptedIOException -> "$site слишком долго не отвечает"
        is ConnectException -> "$site не принимает соединение"
        is SSLException -> "$site не установил защищённое соединение"
        // Остальное от самого запроса или обрыв посреди скачивания.
        is SocketException, is EOFException, is ProtocolException, is StreamResetException -> "$site оборвал соединение"
        else -> if (error is SiteError) "$site оборвал соединение" else null
    }
}
