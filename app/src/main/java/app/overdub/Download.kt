package app.overdub

import java.io.File
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request

/** Скачивает по частям: целиком одним запросом YouTube отдаёт файл в десятки раз медленнее. */
fun fetch(http: OkHttpClient, address: String, target: File): File {
    target.outputStream().use { output ->
        var from = 0L
        var refusals = 0
        while (true) {
            val request = Request.Builder().url(address).header("Range", "bytes=$from-${from + PART - 1}").build()
            val total = http.newCall(request).execute().use { response ->
                if (response.code == 403 && ++refusals < MAX_REFUSALS) return@use null
                if (!response.isSuccessful) throw IOException("Звук ролика не скачался, сайт ответил ${response.code}")
                from += response.body.byteStream().copyTo(output)
                // Сайт без поддержки частей присылает сразу всё.
                response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: from
            }
            // Только что выданный адрес YouTube начинает принимать не сразу.
            if (total == null) Thread.sleep(PAUSE) else if (from >= total) return target
        }
    }
}

/** Сколько байт просить за раз. */
const val PART = 8L * 1024 * 1024
private const val MAX_REFUSALS = 5
private const val PAUSE = 2000L
