package app.overdub.translation

import app.overdub.words.tr
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Аккаунт Яндекса, нужен только живым голосам. Токен не должен попадать в журнал, поэтому это не data class. */
@Serializable
class Account(val token: String, val login: String?, private val expires: Long) {
    val isValid get() = expires > System.currentTimeMillis() / 1000
}

/**
 * Начатый вход через Яндекс ID: адрес для браузера и секрет, без которого код бесполезен.
 *
 * Пароль вводится на сайте Яндекса, сюда попадает только одноразовый код.
 */
class Login {
    private val verifier = encode(ByteArray(32).also(SecureRandom()::nextBytes))

    val address: String = "https://oauth.yandex.ru/authorize".toHttpUrl().newBuilder()
        .addQueryParameter("client_id", CLIENT_ID)
        .addQueryParameter("response_type", "code")
        .addQueryParameter("redirect_uri", REDIRECT)
        .addQueryParameter("force_confirm", "1")
        .addQueryParameter("code_challenge", challenge(verifier))
        .addQueryParameter("code_challenge_method", "S256")
        .build().toString()

    /** Меняет код на доступ. Вызывать не из главного потока. */
    fun finish(http: OkHttpClient, input: String): Account {
        val code = extractCode(input) ?: throw IOException(tr("Вставь код со страницы Яндекса"))
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("client_id", CLIENT_ID)
            .add("redirect_uri", REDIRECT)
            .add("code_verifier", verifier)
            .build()
        val body = http.newCall(Request.Builder().url("https://oauth.yandex.ru/token").post(form).build()).execute().use { it.body.string() }
        val (token, lifetime) = parseToken(body)
        return Account(token, login(http, token), System.currentTimeMillis() / 1000 + lifetime)
    }
}

/** Имя нужно только для показа, поэтому его отсутствие не мешает входу. */
private fun login(http: OkHttpClient, token: String): String? = try {
    val request = Request.Builder().url("https://login.yandex.ru/info?format=json").header("Authorization", "OAuth $token")
    http.newCall(request.build()).execute().use { json.decodeFromString<Info>(it.body.string()).login }
} catch (_: IOException) {
    null
} catch (_: SerializationException) {
    null
}

@Serializable
private class Info(val login: String? = null)

@Suppress("PropertyName")
@Serializable
private class Grant(val access_token: String? = null, val expires_in: Long = 0, val error: String? = null)

internal fun parseToken(body: String): Pair<String, Long> {
    val grant = try {
        json.decodeFromString<Grant>(body)
    } catch (error: SerializationException) {
        throw IOException(tr("Яндекс ID ответил не в том формате"), error)
    }
    if (!grant.access_token.isNullOrEmpty()) return grant.access_token to grant.expires_in
    throw IOException(
        when (grant.error) {
            "invalid_grant", "bad_verification_code" -> tr("Код не подошёл или устарел, начни вход заново")
            else -> tr("Яндекс не выдал доступ: {}", grant.error ?: tr("причина не указана"))
        },
    )
}

/** Принимает и сам код, и целиком скопированный адрес страницы с ним. */
internal fun extractCode(input: String): String? {
    val text = input.trim()
    val address = text.toHttpUrlOrNull()
    return (if (address != null) address.queryParameter("code") else text)?.takeIf(String::isNotEmpty)
}

internal fun challenge(verifier: String): String = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

private val json = Json { ignoreUnknownKeys = true }

// Своей регистрации в Яндексе у Overdub нет: на странице входа видно имя другого приложения.
private const val CLIENT_ID = "1666fbe22f3749c581002a4f97b2592d"
private const val REDIRECT = "https://oauth.yandex.ru/verification_code"
