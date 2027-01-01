package app.overdub.translation

import app.overdub.words.tr
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

/** Параметр запроса или заголовок. */
@Serializable
data class Param(val name: String, val value: String)

/**
 * Хостинг для звука: Яндексу нужна прямая ссылка, а не файл. Запись там доступна всем, у кого есть ссылка.
 *
 * Файл уходит формой в поле [file], рядом с ним [fields]. Список хостингов меняют в настройках, и в [headers] бывает ключ,
 * поэтому вне хранилища секретов на хостинг ссылаются по [id].
 */
@Serializable
data class Hosting(
    val id: String,
    val title: String,
    val address: String,
    val file: String = "file",
    val fields: List<Param> = emptyList(),
    val headers: List<Param> = emptyList(),
    /** Сколько там лежит файл, если это известно. */
    val term: String = "",
    val limit: Long = Long.MAX_VALUE,
) {
    val host get() = address.toHttpUrlOrNull()?.host.orEmpty()

    /** Указано всё, без чего файл не отправить. */
    val isReady get() = address.startsWith("https://") && host.isNotEmpty() && file.isNotBlank()
}

/** С ними приложение работает сразу. */
val HOSTINGS = listOf(
    Hosting("TmpFiles", "tmpfiles.org", "https://tmpfiles.org/api/v1/upload", fields = listOf(Param("expire", "3600")), term = "хранит час", limit = 100L * 1024 * 1024),
    Hosting("Lain", "pomf.lain.la", "https://pomf.lain.la/upload.php", "files[]", term = "срок не указан", limit = 1024L * 1024 * 1024),
    Hosting(
        "Litterbox", "litterbox", "https://litterbox.catbox.moe/resources/internals/api.php", "fileToUpload",
        listOf(Param("reqtype", "fileupload"), Param("time", "1h")), term = "хранит час", limit = 1024L * 1024 * 1024,
    ),
    // Сервер в Москве: выручает, когда до зарубежных не достучаться.
    Hosting("FileLinks", "filelinks.ru", "https://filelinks.ru/", term = "хранит 30 дней"),
)

class Uploader(http: OkHttpClient) {
    private val http = http.newBuilder().callTimeout(1, TimeUnit.HOURS).writeTimeout(1, TimeUnit.MINUTES).readTimeout(1, TimeUnit.MINUTES)
        // Запросам без имени программы pomf.lain.la отказывает.
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", "overdub-android").build()) }
        .build()

    /** Возвращает прямую ссылку на [sound]. */
    fun upload(sound: File, hosting: Hosting, onProgress: (Float) -> Unit): String {
        if (sound.length() > hosting.limit) {
            val (size, limit) = listOf(sound.length(), hosting.limit).map { it / 1024 / 1024 }
            throw IOException(tr("Звук занимает {} МБ, а {} принимает до {} МБ; выбери другой хостинг", size, hosting.title, limit))
        }
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
        hosting.fields.forEach { form.addFormDataPart(it.name, it.value) }
        // Имя нейтральное: название ролика наружу не уходит.
        form.addFormDataPart(hosting.file, "audio.mp4", Sending(sound, onProgress))
        val request = Request.Builder().url(hosting.address).post(form.build())
        hosting.headers.forEach { request.header(it.name, it.value) }
        val found = anyLink(text(request.build())) ?: throw IOException(tr("Хостинг не вернул ссылку, попробуй другой"))
        // tmpfiles.org отвечает ссылкой на страницу, а файл лежит по другой.
        val link = if (found.toHttpUrlOrNull()?.host != "tmpfiles.org") found else {
            directLink(text(Request.Builder().url(found).build())) ?: throw IOException(tr("На странице tmpfiles.org нет ссылки на скачивание"))
        }
        check(link)
        return link
    }

    /** Отправляет на хостинг заголовок пустого ролика и смотрит, отдаёт ли он его обратно. */
    fun test(hosting: Hosting) {
        val file = File.createTempFile("test", ".mp4")
        try {
            file.writeBytes(byteArrayOf(0, 0, 0, 24) + "ftypmp42".toByteArray() + ByteArray(4) + "mp42isom".toByteArray())
            upload(file, hosting) {}
        } finally {
            file.delete()
        }
    }

    private fun text(request: Request): String = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IOException(tr("Хостинг отказал в загрузке ({}), попробуй другой", response.code))
        response.body.string()
    }

    /** Хостинги иногда отдают вместо файла страницу, и Яндекс тогда отвечает невнятным «видео недоступно». Ловим это заранее. */
    private fun check(link: String) {
        http.newCall(Request.Builder().url(link).header("Range", "bytes=0-99").build()).execute().use { response ->
            // Тип файла называют не все, но страница это всегда текст.
            if (!response.isSuccessful || response.body.contentType()?.type == "text") {
                throw IOException(tr("Хостинг не отдаёт файл по прямой ссылке, попробуй другой"))
            }
        }
    }
}

/** Ссылка из ответа любого вида: простым текстом или внутри JSON. Ссылка на сам файл важнее ссылок на страницу и на удаление. */
internal fun anyLink(reply: String): String? {
    val links = Regex("https?://[^\\s\"'<>\\\\]+").findAll(reply.replace("\\/", "/")).map { it.value }.toList()
    return links.find { it.endsWith(".mp4") } ?: links.firstOrNull()
}

internal fun directLink(html: String): String? =
    Regex("https://tmpfiles\\.org/dl/[^\"]+").find(html)?.value?.replace("&amp;", "&")

/** Файл, который по дороге сообщает, какая его доля уже отправлена. */
private class Sending(private val file: File, private val onProgress: (Float) -> Unit) : RequestBody() {
    override fun contentType() = "video/mp4".toMediaType()

    override fun contentLength() = file.length()

    override fun writeTo(sink: BufferedSink) {
        file.source().use { source ->
            var sent = 0L
            while (true) {
                val count = source.read(sink.buffer, PIECE)
                if (count == -1L) return
                sink.emitCompleteSegments()
                sent += count
                onProgress(sent.toFloat() / file.length())
            }
        }
    }
}

private const val PIECE = 256L * 1024
