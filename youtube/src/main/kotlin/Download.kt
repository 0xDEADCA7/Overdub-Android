package app.overdub.youtube

import app.overdub.words.tr
import java.io.File
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Скачивает по частям: целиком одним запросом YouTube отдаёт файл в десятки раз медленнее.
 * [onProgress] получает долю от 0 до 1.
 */
fun fetch(http: OkHttpClient, address: String, target: File, onProgress: (Float) -> Unit = {}): File {
    target.outputStream().use { output ->
        var from = 0L
        while (true) {
            val request = Request.Builder().url(address).header("Range", "bytes=$from-${from + PART - 1}").build()
            val total = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException(tr("Не скачалось, сайт ответил {}", response.code))
                // Сайт без поддержки частей присылает сразу всё.
                val size = response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: response.body.contentLength()
                val input = response.body.byteStream()
                val buffer = ByteArray(PIECE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    from += count
                    if (size > 0) onProgress(from.toFloat() / size)
                }
                size
            }
            if (from >= total) return target
        }
    }
}

/** Сколько байт просить за раз. */
const val PART = 8L * 1024 * 1024
private const val PIECE = 256 * 1024
