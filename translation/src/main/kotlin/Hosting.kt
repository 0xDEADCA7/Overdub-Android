package app.overdub.translation

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

/** Временные файлообменники: Яндексу нужна прямая ссылка, а не файл. Запись там доступна всем, у кого есть ссылка. */
@Serializable
enum class Hosting(val title: String, val term: String, internal val limit: Long) {
    TmpFiles("tmpfiles.org", "хранит час", 100L * 1024 * 1024),
    Lain("pomf.lain.la", "срок не указан", 1024L * 1024 * 1024),

    /** Адрес у него в настройках, см. [OwnHosting]. */
    Own("Свой", "из настроек", Long.MAX_VALUE),
}

/**
 * Хостинг, который добавили сами. Записан командой curl, как в описании API почти любого хостинга:
 * `curl -F "reqtype=fileupload" -F "fileToUpload=@cat.mp4" https://catbox.moe/user/api.php`.
 *
 * Один адрес без команды тоже подходит, файл тогда уходит в поле `file`: так принято у большинства.
 */
class OwnHosting(val address: String, val file: String, val extra: List<Pair<String, String>>, val headers: List<Pair<String, String>>) {
    companion object {
        fun parse(text: String): OwnHosting? {
            // Длинную команду переносят на новую строку обратной чертой.
            val words = WORD.findAll(text.replace(Regex("\\\\\\s"), " ")).map { it.value.replace(Regex("[\"']"), "") }.toList()
            val address = words.find { it.startsWith("https://") }?.toHttpUrlOrNull() ?: return null
            val (files, extra) = words.after('F', "--form", "--form-string").map { it.cut('=') }.partition { it.second.startsWith("@") }
            val file = if (words.size == 1) "file" else files.singleOrNull()?.first ?: return null
            return OwnHosting(address.toString(), file, extra, words.after('H', "--header").map { it.cut(':') })
        }

        /** Значения ключа [short]: он бывает отдельно, слитно со значением и вместе с другими, как в `-sF`. */
        private fun List<String>.after(short: Char, vararg long: String) = mapIndexedNotNull { index, word ->
            val value = if (word in long) "" else Regex("-\\w*?$short(.*)").matchEntire(word)?.groupValues?.get(1)
            value?.ifEmpty { getOrNull(index + 1) }
        }

        private fun String.cut(by: Char) = substringBefore(by).trim() to substringAfter(by, "").trim()

        private val WORD = Regex("(?:\"[^\"]*\"|'[^']*'|[^\\s\"'])+")
    }
}

class Uploader(http: OkHttpClient) {
    private val http = http.newBuilder().callTimeout(1, TimeUnit.HOURS).writeTimeout(1, TimeUnit.MINUTES).readTimeout(1, TimeUnit.MINUTES)
        // Запросам без имени программы pomf.lain.la отказывает.
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", "overdub-android").build()) }
        .build()

    /** Возвращает прямую ссылку на [sound]. */
    fun upload(sound: File, hosting: Hosting, own: OwnHosting?, onProgress: (Float) -> Unit): String {
        if (sound.length() > hosting.limit) {
            val (size, limit) = listOf(sound.length(), hosting.limit).map { it / 1024 / 1024 }
            throw IOException("Звук занимает $size МБ, а ${hosting.title} принимает до $limit МБ; выбери другой хостинг")
        }
        // Имя нейтральное: название ролика наружу не уходит.
        val body = Sending(sound, onProgress)
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
        val link = when (hosting) {
            Hosting.TmpFiles -> {
                form.addFormDataPart("expire", "3600").addFormDataPart("file", "audio.mp4", body)
                val reply = send("https://tmpfiles.org/api/v1/upload", form.build())
                val page = link(reply) { it.jsonObject["data"]!!.jsonObject["url"]!! }
                directLink(text(Request.Builder().url(page).build())) ?: throw IOException("На странице tmpfiles.org нет ссылки на скачивание")
            }
            Hosting.Lain -> {
                form.addFormDataPart("files[]", "audio.mp4", body)
                link(send("https://pomf.lain.la/upload.php", form.build())) { it.jsonObject["files"]!!.jsonArray[0].jsonObject["url"]!! }
            }
            Hosting.Own -> {
                if (own == null) throw IOException("Укажи адрес своего хостинга в настройках")
                own.extra.forEach { (name, value) -> form.addFormDataPart(name, value) }
                form.addFormDataPart(own.file, "audio.mp4", body)
                anyLink(send(own.address, form.build(), own.headers)) ?: throw IOException("Хостинг не вернул ссылку")
            }
        }
        check(link)
        return link
    }

    /** Отправляет на хостинг заголовок пустого ролика и смотрит, отдаёт ли он его обратно. */
    fun test(own: OwnHosting) {
        val file = File.createTempFile("test", ".mp4")
        try {
            file.writeBytes(byteArrayOf(0, 0, 0, 24) + "ftypmp42".toByteArray() + ByteArray(4) + "mp42isom".toByteArray())
            upload(file, Hosting.Own, own) {}
        } finally {
            file.delete()
        }
    }

    private fun send(address: String, form: RequestBody, headers: List<Pair<String, String>> = emptyList()): String =
        text(Request.Builder().url(address).post(form).apply { headers.forEach { (name, value) -> header(name, value) } }.build())

    private fun text(request: Request): String = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IOException("Хостинг отказал в загрузке (${response.code}), попробуй другой")
        response.body.string()
    }

    /** Хостинги иногда отдают вместо файла страницу, и Яндекс тогда отвечает невнятным «видео недоступно». Ловим это заранее. */
    private fun check(link: String) {
        http.newCall(Request.Builder().url(link).header("Range", "bytes=0-99").build()).execute().use { response ->
            if (!response.isSuccessful || response.body.contentType()?.type != "video") {
                throw IOException("Хостинг не отдаёт файл по прямой ссылке, попробуй другой")
            }
        }
    }
}

private fun link(reply: String, find: (JsonElement) -> JsonElement): String = try {
    find(Json.parseToJsonElement(reply)).jsonPrimitive.content
} catch (error: SerializationException) {
    throw IOException("Хостинг ответил не в том формате, попробуй другой", error)
} catch (error: RuntimeException) {
    throw IOException("Хостинг не вернул ссылку, попробуй другой", error)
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
