package app.overdub

import app.overdub.storage.ProxyMode
import app.overdub.words.tr
import java.io.IOException
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request

/** Через что приложение ходит в сеть. Все запросы идут через [http], поэтому правила у них одни. */
class Network {
    private sealed interface Route {
        data object System : Route
        data object Direct : Route
        data class Custom(val proxy: ProxyAddress) : Route

        /** Прокси выбран, но адреса нет. Запросы не выполняются, чтобы не уйти в сеть мимо него. */
        data object Broken : Route
    }

    @Volatile private var route: Route = Route.System
    private val system: ProxySelector? = ProxySelector.getDefault()

    private val selector = object : ProxySelector() {
        override fun select(uri: URI): List<Proxy> = when (val route = route) {
            Route.System -> system?.select(uri) ?: listOf(Proxy.NO_PROXY)
            is Route.Custom -> listOf(Proxy(route.proxy.type, InetSocketAddress.createUnresolved(route.proxy.host, route.proxy.port)))
            Route.Direct, Route.Broken -> listOf(Proxy.NO_PROXY)
        }

        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
    }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .proxySelector(selector)
        .proxyAuthenticator { _, response ->
            val proxy = (route as? Route.Custom)?.proxy
            // Второй раз с тем же паролем не пробуем.
            if (proxy?.login == null || response.request.header("Proxy-Authorization") != null) return@proxyAuthenticator null
            response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(proxy.login, proxy.password.orEmpty())).build()
        }
        .addInterceptor { chain ->
            if (route == Route.Broken) throw IOException(tr("В настройках выбран свой прокси, но его адрес не указан или написан с ошибкой"))
            try {
                chain.proceed(chain.request())
            } catch (error: IOException) {
                throw SiteError(chain.request().url.host, error)
            }
        }
        .build()

    init {
        // Пароль для SOCKS5 спрашивает сама Java.
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                val proxy = (route as? Route.Custom)?.proxy ?: return null
                if (proxy.login == null || requestingPort != proxy.port) return null
                return PasswordAuthentication(proxy.login, proxy.password.orEmpty().toCharArray())
            }
        })
    }

    fun follow(mode: ProxyMode, address: String) {
        val next = when (mode) {
            ProxyMode.System -> Route.System
            ProxyMode.Direct -> Route.Direct
            ProxyMode.Custom -> ProxyAddress.parse(address)?.let(Route::Custom) ?: Route.Broken
        }
        if (next == route) return
        route = next
        // Иначе запросы ещё несколько минут шли бы по старым соединениям.
        Thread { http.connectionPool.evictAll() }.start()
    }

    /** Сайты, до которых сейчас не достучаться. Вызывать не из главного потока. */
    fun unreachable(): List<String> {
        val quick = http.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        return listOf("api.browser.yandex.ru" to "https://api.browser.yandex.ru/", "youtube.com" to "https://www.youtube.com/generate_204")
            .filter { (_, address) ->
                try {
                    quick.newCall(Request.Builder().url(address).build()).execute().close()
                    false
                } catch (_: IOException) {
                    true
                }
            }
            .map { it.first }
    }
}

/** Запрос к [site] не удался из-за связи. Сами ошибки Java сайт не называют. */
class SiteError(val site: String, override val cause: IOException) : IOException(cause.message, cause)

/** Понимает адрес со схемой и без неё, а ещё вид `адрес:порт:логин:пароль`, в котором прокси обычно продают. */
class ProxyAddress(val type: Proxy.Type, val host: String, val port: Int, val login: String?, val password: String?) {
    companion object {
        fun parse(text: String): ProxyAddress? {
            val scheme = text.trim().substringBefore("://", "http").lowercase()
            val type = when (scheme) {
                "http" -> Proxy.Type.HTTP
                "socks", "socks5", "socks5h" -> Proxy.Type.SOCKS
                else -> return null
            }
            val rest = text.trim().substringAfter("://").trimEnd('/')
            val parts = rest.substringAfterLast('@').split(':')
            val port = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            if (parts[0].isEmpty() || parts[0].any(Char::isWhitespace)) return null
            return when {
                parts.size == 4 && '@' !in rest -> ProxyAddress(type, parts[0], port, parts[2], parts[3])
                parts.size != 2 -> null
                '@' !in rest -> ProxyAddress(type, parts[0], port, null, null)
                else -> {
                    val user = rest.substringBeforeLast('@')
                    ProxyAddress(type, parts[0], port, plain(user.substringBefore(':')), plain(user.substringAfter(':', "")))
                }
            }
        }

        /** Плюс в пароле остаётся плюсом. */
        private fun plain(text: String) = try {
            URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")
        } catch (_: IllegalArgumentException) {
            text
        }
    }
}
