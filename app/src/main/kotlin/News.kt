package app.overdub

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.overdub.engine.State
import app.overdub.words.tr

/**
 * Уведомления о готовых переводах, пока приложение свёрнуто.
 *
 * Рассказывать о каждом ролике из большого плейлиста незачем: важны первый, с него можно начать смотреть,
 * и конец всей очереди.
 */
class News(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var done = 0
    private var failed = 0

    /** Приложение на экране, и всё видно без уведомлений. */
    var isSeen = false

    init {
        nameChannels()
    }

    /** Названия видны в настройках Android. Повторный вызов меняет их вслед за языком приложения. */
    fun nameChannels() {
        manager.createNotificationChannel(NotificationChannel(READY, tr("Готовые переводы"), NotificationManager.IMPORTANCE_DEFAULT))
        manager.createNotificationChannel(NotificationChannel(WORK, tr("Ход перевода"), NotificationManager.IMPORTANCE_LOW))
    }

    fun add(title: String, translated: Boolean, state: State) {
        if (isSeen) return
        if (translated) done++ else failed++
        val waiting = if (state.paused) 0 else state.items.count { it.isPending && !it.lacksLogin(state.account) }
        val (heading, body) = message(done, failed, title, waiting) ?: return
        // Без разрешения Android молча ничего не покажет, приложению это не мешает.
        manager.notify(READY_ID, build(context, READY, heading, body).setAutoCancel(true).build())
    }

    fun forget() {
        done = 0
        failed = 0
        manager.cancel(READY_ID)
    }

    companion object {
        const val WORK = "work"
        private const val READY = "ready"
        private const val READY_ID = 2

        /** Уведомление, которое открывает очередь. */
        fun build(context: Context, channel: String, title: String, body: String): Notification.Builder {
            val open = Intent(context, MainActivity::class.java).setAction(MainActivity.QUEUE)
            return Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
        }
    }
}

/** Заголовок и текст уведомления, если рассказывать пора. [waiting]: сколько записей ещё переводится. */
internal fun message(done: Int, failed: Int, last: String, waiting: Int): Pair<String, String>? = when {
    done + failed == 1 -> (if (done == 1) tr("Перевод готов") else tr("Перевод не удался")) to (if (waiting > 0) "$last\n" + tr("В очереди ещё {}", waiting) else last)
    waiting > 0 -> null
    else -> tr("Очередь закончилась") to (if (failed > 0) tr("Готово: {}, с ошибкой {}", done, failed) else tr("Готово: {}", done))
}
