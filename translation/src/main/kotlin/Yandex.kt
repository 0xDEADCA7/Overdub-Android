package app.overdub.translation

import app.overdub.words.tr
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Что Яндекс ответил на просьбу перевести. */
sealed interface Reply {
    data class Ready(val voice: String, val lively: Boolean) : Reply

    /** Перевод ещё готовится. Внутри примерный остаток в секундах, если он известен. */
    data class Waiting(val seconds: Int?) : Reply

    /** Окончательный отказ с причиной: повторять тот же запрос бесполезно. */
    data class Refused(val reason: String) : Reply

    /** Яндекс не смог сам взять звук со страницы и просит прислать его. */
    data object AudioRequested : Reply

    /** Для этой записи есть только обычные голоса. */
    data object LivelyUnavailable : Reply

    /** Нет входа в Яндекс, или он больше не действует. */
    data object AuthRequired : Reply
}

/**
 * Клиент закадрового перевода Яндекс.Браузера. Запросы блокирующие, вызывать не из главного потока.
 *
 * То же самое делает `yandex.rs` в версии для Windows: когда Яндекс что-то меняет, править нужно оба файла.
 */
class Yandex(http: OkHttpClient) {
    private val http = http.newBuilder().callTimeout(40, TimeUnit.SECONDS).build()
    private var session: Session? = null

    /** [token] аккаунта Яндекса включает живые голоса. */
    fun translate(url: String, duration: Double, from: String, to: String, token: String?): Reply {
        val request = TranslationRequest(
            url = url,
            // На повторный запрос с false сервер отвечает 400, поэтому флаг всегда true.
            firstRequest = true,
            duration = duration,
            unknown0 = true,
            language = from,
            forceSourceLang = from != "auto",
            responseLanguage = to,
            unknown2 = true,
            configVersion = 2,
            useLivelyVoice = token != null,
        )
        val raw = signedPost(TRANSLATE_PATH, "Vtrans", ProtoBuf.encodeToByteArray(request), token)
        return interpret(ProtoBuf.decodeFromByteArray<TranslationResponse>(raw))
    }

    /** Пусто, если субтитры ещё готовятся. */
    fun subtitles(url: String, from: String): List<SubtitleTrack>? {
        val raw = signedPost(SUBTITLES_PATH, "Vsubs", ProtoBuf.encodeToByteArray(SubtitlesRequest(url, from)), null)
        return ProtoBuf.decodeFromByteArray<SubtitlesResponse>(raw).takeUnless { it.waiting }?.tracks
    }

    fun text(address: String): String =
        http.newCall(Request.Builder().url(address).header("User-Agent", USER_AGENT).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException(tr("Яндекс ответил {}", response.code))
            response.body.string()
        }

    private fun signedPost(path: String, kind: String, body: ByteArray, token: String?): ByteArray {
        val session = session()
        val signed = "${session.uuid}:$path:$COMPONENT_VERSION"
        val headers = mutableMapOf(
            "$kind-Signature" to sign(body),
            "Sec-$kind-Sk" to session.secretKey,
            "Sec-$kind-Token" to "${sign(signed.toByteArray())}:$signed",
        )
        if (token != null) headers["Authorization"] = "OAuth $token"
        return post(path, body, headers)
    }

    /** Одна на все переводы, а они идут одновременно. */
    @Synchronized
    private fun session(): Session = session?.takeIf { System.nanoTime() < it.validUntil } ?: openSession().also { session = it }

    private fun openSession(): Session {
        val uuid = ByteArray(16).also(SecureRandom()::nextBytes).hex().uppercase()
        val body = ProtoBuf.encodeToByteArray(SessionRequest(uuid, MODULE))
        val raw = post("/session/create", body, mapOf("Vtrans-Signature" to sign(body)))
        val response = ProtoBuf.decodeFromByteArray<SessionResponse>(raw)
        if (response.secretKey.isEmpty() || response.expires <= 0) throw IOException(tr("Яндекс вернул пустую сессию"))
        // Обновляем чуть раньше срока, чтобы сессия не истекла посреди запроса.
        val lifetime = TimeUnit.SECONDS.toNanos((response.expires - 60L).coerceAtLeast(1))
        return Session(uuid, response.secretKey, System.nanoTime() + lifetime)
    }

    private fun post(path: String, body: ByteArray, headers: Map<String, String>): ByteArray {
        val request = Request.Builder()
            .url(HOST + path)
            .header("User-Agent", USER_AGENT)
            .header("Accept", PROTOBUF)
            .header("Accept-Language", "en")
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .post(body.toRequestBody(PROTOBUF.toMediaType()))
        headers.forEach { (name, value) -> request.header(name, value) }
        return http.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException(tr("Сервер перевода Яндекса ответил {}", response.code))
            response.body.bytes()
        }
    }

    private class Session(val uuid: String, val secretKey: String, val validUntil: Long)
}

internal fun interpret(response: TranslationResponse): Reply = when {
    response.status != 1 && response.message.orEmpty().contains("обычная озвучка", ignoreCase = true) -> Reply.LivelyUnavailable
    response.status == 1 -> response.url?.takeIf(String::isNotEmpty)?.let { Reply.Ready(it, response.isLivelyVoice) }
        ?: throw IOException(tr("Яндекс сообщил о готовности, но не прислал озвучку"))
    // 5: готова только часть озвучки, полная придёт со статусом 1.
    response.status in listOf(2, 3, 5) -> Reply.Waiting(response.remainingTime?.takeIf { it >= 0 })
    response.status == 0 -> Reply.Refused(response.message ?: tr("причина не указана"))
    response.status == 6 -> Reply.AudioRequested
    response.status == 7 -> Reply.AuthRequired
    else -> throw IOException(tr("Неизвестный статус перевода: {}", response.status))
}

internal fun sign(data: ByteArray): String =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(HMAC_KEY.toByteArray(), algorithm))
        doFinal(data).hex()
    }

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

private const val HOST = "https://api.browser.yandex.ru"
private const val TRANSLATE_PATH = "/video-translation/translate"
private const val SUBTITLES_PATH = "/video-subtitles/get-subtitles"
private const val MODULE = "video-translation"
private const val HMAC_KEY = "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf"
private const val COMPONENT_VERSION = "26.12.1.2556"
private const val PROTOBUF = "application/x-protobuf"
private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
    "Chrome/156.0.0.0 YaBrowser/26.12.0.0 Safari/537.36"
