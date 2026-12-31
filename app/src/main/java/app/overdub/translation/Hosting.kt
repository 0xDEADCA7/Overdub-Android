package app.overdub.translation

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

/** tmpfiles.org: Яндексу нужна прямая ссылка на звук, а не сам файл. Там он хранится час и доступен всем, у кого есть ссылка. */
class Hosting(http: OkHttpClient) {
    private val http = http.newBuilder().callTimeout(10, TimeUnit.MINUTES).build()

    fun upload(sound: File): String {
        // Имя нейтральное: название ролика наружу не уходит.
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("expire", "3600")
            .addFormDataPart("file", "audio.mp4", sound.asRequestBody("video/mp4".toMediaType()))
            .build()
        val reply = text(Request.Builder().url("https://tmpfiles.org/api/v1/upload").post(form).build())
        val page = PAGE.find(reply)?.groupValues?.get(1)?.replace("\\/", "/") ?: throw IOException("Хостинг не вернул ссылку")
        return directLink(text(Request.Builder().url(page).build()))
            ?: throw IOException("На странице tmpfiles.org нет ссылки на скачивание")
    }

    private fun text(request: Request): String = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IOException("Хостинг ответил ${response.code}")
        response.body.string()
    }
}

internal fun directLink(html: String): String? =
    Regex("https://tmpfiles\\.org/dl/[^\"]+").find(html)?.value?.replace("&amp;", "&")

private val PAGE = Regex("\"url\"\\s*:\\s*\"([^\"]+)\"")
