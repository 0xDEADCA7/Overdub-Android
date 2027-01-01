package app.overdub

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import app.overdub.engine.Saving
import app.overdub.engine.State
import app.overdub.engine.Status
import app.overdub.words.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Держит приложение живым, пока оно переводит или сохраняет ролик. Сама работа идёт в `Engine`. */
class WorkService : Service() {
    private val scope = CoroutineScope(Job() + Dispatchers.Main.immediate)
    private lateinit var lock: PowerManager.WakeLock

    override fun onCreate() {
        super.onCreate()
        current = this
        val engine = (application as OverdubApp).engine
        // Иначе с погашенным экраном телефон заснёт между вопросами к Яндексу.
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "overdub:work")
        lock.acquire(LIMIT)
        val manager = getSystemService(NotificationManager::class.java)
        scope.launch {
            engine.state.map(::words).distinctUntilChanged().collect { words ->
                manager.notify(ID, note(words))
                // Чаще Android всё равно не показывает.
                delay(1000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as OverdubApp).engine
        val note = note(words(engine.state.value))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(ID, note)
        }
        // Работа могла закончиться раньше, чем служба успела начаться.
        if (!engine.isBusy) stopSelf()
        return START_NOT_STICKY
    }

    private fun note(words: String) = News.build(this, News.WORK, tr("Перевожу"), words).setOngoing(true).setOnlyAlertOnce(true).build()

    /** Android даёт такой службе шесть часов в сутки. Остальное продолжится, когда приложение откроют. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        (application as OverdubApp).engine.pause()
        stopSelf()
    }

    override fun onDestroy() {
        current = null
        scope.cancel()
        if (lock.isHeld) lock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        private const val ID = 1
        private const val LIMIT = 6 * 60 * 60_000L
        private var current: WorkService? = null
        private var wanted = false

        /** Включает службу, когда есть работа, и выключает, когда её не стало. */
        fun keep(context: Context, busy: Boolean) {
            // Службу, которая ещё не началась, останавливать нельзя: она закончит сама, как только увидит, что работы нет.
            if (!busy) current?.stopSelf()
            if (busy && !wanted) {
                try {
                    context.startForegroundService(Intent(context, WorkService::class.java))
                } catch (_: IllegalStateException) {
                    // Из фона Android службу не включает. Работа всё равно идёт, пока он не закроет приложение.
                }
            }
            wanted = busy
        }
    }
}

private fun words(state: State): String {
    val working = state.items.firstNotNullOfOrNull { item ->
        val progress = (item.status as? Status.Running)?.progress ?: (item.saving as? Saving.Running)?.progress
        progress?.let { "${item.name}\n${it.words}" }
    }
    val waiting = state.items.count { it.isPending && it.status == Status.Queued }
    return listOfNotNull(working, tr("В очереди ещё {}", waiting).takeIf { waiting > 0 && !state.paused }).joinToString("\n")
}
