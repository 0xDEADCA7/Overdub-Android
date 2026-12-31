package app.overdub.translation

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
    data class Ready(val voice: String) : Reply

    /** Перевод ещё готовится. Внутри примерный остаток в секундах, если он известен. */
    data class Waiting(val seconds: Int?) : Reply

    /** Окончательный отказ с причиной: повторять тот же запрос бесполезно. */
    data class Refused(val reason: String) : Reply

    /** Яндекс не смог сам взять звук со страницы и просит прислать его. */
    data object AudioRequested : Reply
}

/**
 * Клиент закадрового перевода Яндекс.Браузера. Запросы блокирующие, вызывать не из главного потока.
 *
 * То же самое делает `yandex.rs` в версии для Windows: когда Яндекс что-то меняет, править нужно оба файла.
 */
class Yandex(http: OkHttpClient) {
    private val http = http.newBuilder().callTimeout(40, TimeUnit.SECONDS).build()
    private var session: Session? = null

    fun translate(url: String, duration: Double, from: String, to: String): Reply {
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
        )
        val body = ProtoBuf.encodeToByteArray(request)
        val session = session?.takeIf { System.nanoTime() < it.validUntil } ?: openSession().also { session = it }
        val signed = "${session.uuid}:$TRANSLATE_PATH:$COMPONENT_VERSION"
        val headers = mapOf(
            "Vtrans-Signature" to sign(body),
            "Sec-Vtrans-Sk" to session.secretKey,
            "Sec-Vtrans-Token" to "${sign(signed.toByteArray())}:$signed",
        )
        return interpret(ProtoBuf.decodeFromByteArray<TranslationResponse>(post(TRANSLATE_PATH, body, headers)))
    }

    private fun openSession(): Session {
        val uuid = ByteArray(16).also(SecureRandom()::nextBytes).hex().uppercase()
        val body = ProtoBuf.encodeToByteArray(SessionRequest(uuid, MODULE))
        val raw = post("/session/create", body, mapOf("Vtrans-Signature" to sign(body)))
        val response = ProtoBuf.decodeFromByteArray<SessionResponse>(raw)
        if (response.secretKey.isEmpty() || response.expires <= 0) throw IOException("Яндекс вернул пустую сессию")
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
            if (!response.isSuccessful) throw IOException("Сервер перевода Яндекса ответил ${response.code}")
            response.body.bytes()
        }
    }

    private class Session(val uuid: String, val secretKey: String, val validUntil: Long)
}

internal fun interpret(response: TranslationResponse): Reply = when (response.status) {
    1 -> response.url?.takeIf(String::isNotEmpty)?.let(Reply::Ready)
        ?: throw IOException("Яндекс сообщил о готовности, но не прислал озвучку")
    // 5: готова только часть озвучки, полная придёт со статусом 1.
    2, 3, 5 -> Reply.Waiting(response.remainingTime?.takeIf { it >= 0 })
    0 -> Reply.Refused(response.message ?: "причина не указана")
    6 -> Reply.AudioRequested
    else -> throw IOException("Неизвестный статус перевода: ${response.status}")
}

internal fun sign(data: ByteArray): String =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(HMAC_KEY.toByteArray(), algorithm))
        doFinal(data).hex()
    }

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

private const val HOST = "https://api.browser.yandex.ru"
private const val TRANSLATE_PATH = "/video-translation/translate"
private const val MODULE = "video-translation"
private const val HMAC_KEY = "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf"
private const val COMPONENT_VERSION = "26.12.1.2556"
private const val PROTOBUF = "application/x-protobuf"
private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
    "Chrome/156.0.0.0 YaBrowser/26.12.0.0 Safari/537.36"
