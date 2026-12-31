package app.overdub.engine

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException

/** Ошибка словами, которые помогут что-то сделать. */
fun explain(error: Throwable): String = when (error) {
    is UnknownHostException -> "Нет связи с интернетом"
    is InterruptedIOException -> "Сайт слишком долго не отвечает"
    is ConnectException -> "Не удалось связаться с сайтом"
    is IOException -> error.message ?: "Нет связи с сайтом"
    is ContentNotAvailableException -> "YouTube не отдаёт этот ролик: он удалён, закрыт или доступен не всем"
    is ExtractionException -> "YouTube не открыл ролик: ${error.message}"
    is SecurityException -> "Нет доступа к файлу, выбери его ещё раз"
    else -> "Не получилось: ${error.message ?: error.javaClass.simpleName}"
}
