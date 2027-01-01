package app.overdub

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.overdub.words.tr
import okhttp3.OkHttpClient

/** Держит приложение живым, пока ролик играет в фоне, и показывает управление им. Сам плеер живёт в `Cinema`. */
@OptIn(UnstableApi::class)
class PlayService : MediaSessionService() {
    private val cinema get() = (application as OverdubApp).engine.cinema

    override fun onCreate() {
        super.onCreate()
        current = this
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.player).build().apply { setSmallIcon(R.drawable.ic_note) })
    }

    override fun onGetSession(controller: MediaSession.ControllerInfo) = cinema.remote.session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        cinema.remote.session?.let { if (!isSessionAdded(it)) addSession(it) }
        return super.onStartCommand(intent, flags, startId)
    }

    /** Приложение смахнули из списка недавних: зритель закончил. */
    override fun onTaskRemoved(rootIntent: Intent?) = cinema.close()

    override fun onDestroy() {
        current = null
        super.onDestroy()
    }

    companion object {
        internal var current: PlayService? = null
    }
}

/** Кнопки плеера на экране блокировки, в шторке и на наушниках. */
@OptIn(UnstableApi::class)
class Remote(private val context: Context, http: OkHttpClient) {
    // Обложка идёт через ту же сеть, что и всё остальное, иначе она обошла бы прокси.
    private val covers = CacheBitmapLoader(DataSourceBitmapLoader.Builder(context).setDataSourceFactory(OkHttpDataSource.Factory(http)).build())
    var session: MediaSession? = null
        private set

    /** Следующий ролик занимает место прошлого: без перерыва Android не успеет усыпить приложение. */
    fun show(player: Player) {
        session?.let { it.player = player } ?: run {
            session = MediaSession.Builder(context, player)
                .setSessionActivity(PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .setBitmapLoader(covers)
                .setMediaButtonPreferences(
                    listOf(
                        button(CommandButton.ICON_SKIP_BACK_10, Player.COMMAND_SEEK_BACK, tr("Назад на 10 секунд")),
                        button(CommandButton.ICON_SKIP_FORWARD_10, Player.COMMAND_SEEK_FORWARD, tr("Вперёд на 10 секунд")),
                    ),
                )
                .build()
        }
        try {
            context.startService(Intent(context, PlayService::class.java))
        } catch (_: IllegalStateException) {
            // Из фона Android новую службу не включает. Ролик всё равно играет, пока он не закроет приложение.
        }
    }

    fun hide() {
        val session = session ?: return
        this.session = null
        PlayService.current?.run {
            removeSession(session)
            stopSelf()
        }
        session.release()
    }

    private fun button(icon: Int, command: Int, name: String) = CommandButton.Builder(icon).setPlayerCommand(command).setDisplayName(name).build()
}
