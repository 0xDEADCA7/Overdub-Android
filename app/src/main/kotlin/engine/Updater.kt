package app.overdub.engine

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import app.overdub.BuildConfig
import app.overdub.OverdubApp
import app.overdub.words.tr
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.Request

/**
 * Обновление самого приложения из релизов на GitHub.
 *
 * Отдельно проверять скачанное незачем: Android поставит его, только если подпись та же, что у этой версии.
 */
class Updater(private val engine: Engine) {
    private val http = engine.network.http
    private var checked = 0L

    /** Проверяет само, не чаще раза в день. У сборки из исходников другая подпись, заменить её нечем. */
    fun keep() {
        val isFresh = checked > 0 && System.currentTimeMillis() - checked < PERIOD
        if (!BuildConfig.DEBUG && engine.state.value.prefs.updates && !isFresh) check()
    }

    fun check() {
        if (engine.state.value.update.let { it is Update.Checking || it is Update.Loading }) return
        checked = System.currentTimeMillis()
        change(Update.Checking)
        engine.scope.launch {
            val found = try {
                when (val version = runInterruptible(Dispatchers.IO, ::latest)) {
                    null -> Update.NoReleases
                    else -> if (isNewer(version, BuildConfig.VERSION_NAME)) Update.Found(version) else Update.Latest
                }
            } catch (error: Exception) {
                Update.Failed(explain(error))
            }
            change(found)
            if (found is Update.Found && engine.state.value.page != Page.Settings) engine.toasts.push(tr("Вышла версия {}, она в настройках", found.version))
        }
    }

    /** Номер последнего релиза. Его видно по адресу, на который ведёт страница, а у API GitHub есть лимит запросов. */
    private fun latest(): String? = http.newCall(Request.Builder().url("$SOURCE/releases/latest").build()).execute().use { response ->
        if (!response.isSuccessful && response.code != 404) throw IOException(tr("GitHub ответил ошибкой {}", response.code))
        tagged(response.request.url.toString())
    }

    /** Скачивает версию и отдаёт Android. Он закроет приложение, поэтому посреди перевода этого не делаем. */
    fun install(version: String) {
        if (engine.isBusy) {
            engine.toasts.push(tr("Сначала дождись конца перевода"))
            return
        }
        change(Update.Loading(version, 0f))
        engine.scope.launch {
            try {
                runInterruptible(Dispatchers.IO) { download(version) }
                // Дальше спрашивает сам Android. Об отказе он сообщает не всегда, поэтому кнопка остаётся.
                change(Update.Found(version))
            } catch (error: Exception) {
                change(Update.Failed(explain(error)))
            }
        }
    }

    private fun download(version: String) {
        val context = engine.context
        val installer = context.packageManager.packageInstaller
        // От прошлой попытки, если в ней передумали.
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(context.packageName) })
        try {
            installer.openSession(id).use { session ->
                http.newCall(Request.Builder().url("$SOURCE/releases/download/v$version/$ASSET").build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException(tr("GitHub не отдал обновление ({})", response.code))
                    val size = response.body.contentLength()
                    session.openWrite(ASSET, 0, size).use { output ->
                        val input = response.body.byteStream()
                        val piece = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val count = input.read(piece)
                            if (count < 0) break
                            output.write(piece, 0, count)
                            done += count
                            if (size > 0) change(Update.Loading(version, done.toFloat() / size))
                        }
                        session.fsync(output)
                    }
                }
                val reply = Intent(context, InstallReceiver::class.java)
                // Ответ дописывает в это намерение сам Android, поэтому оно изменяемое.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(context, id, reply, flags).intentSender)
            }
        } catch (error: Exception) {
            runCatching { installer.abandonSession(id) }
            throw error
        }
    }

    /** Ответ Android об установке. */
    internal fun answer(intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { engine.context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> change(Update.Failed(tr("Android не поставил обновление: {}", intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))))
        }
    }

    private fun change(update: Update) = engine.change { it.copy(update = update) }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = (context.applicationContext as OverdubApp).engine.updater.answer(intent)
}

internal fun tagged(address: String): String? = address.substringAfter("$SOURCE/releases/tag/v", "").takeIf { parse(it) != null }

internal fun isNewer(found: String, current: String): Boolean {
    val (one, two) = (parse(found) ?: return false) to (parse(current) ?: return false)
    return one.zip(two).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}

/** Только обычные номера вида 1.2.3. */
private fun parse(version: String): List<Int>? = version.split('.').map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 }

private const val SOURCE = "https://github.com/0xDEADCA7/Overdub-Android"
private const val ASSET = "overdub.apk"
private const val PERIOD = 24 * 60 * 60_000L
