package app.overdub

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import app.overdub.engine.Tab
import app.overdub.ui.MainScreen
import app.overdub.ui.openSmallWindow
import bitrix.ui.BitrixTheme

class MainActivity : ComponentActivity() {
    private val engine get() = (application as OverdubApp).engine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        if (savedInstanceState == null) take(intent)
        setContent { BitrixTheme { MainScreen(engine) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        if (intent.action == QUEUE) return engine.open(Tab.Queue)
        val files = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (files.isNotEmpty()) return engine.receive(files)
        // YouTube может добавить к ссылке и название.
        val text = intent.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        text.split(Regex("\\s+")).firstOrNull { it.startsWith("http") }?.let(engine::receive)
    }

    override fun onStart() {
        super.onStart()
        engine.news.isSeen = true
        engine.resume()
        engine.cinema.back()
    }

    override fun onStop() {
        super.onStop()
        engine.news.isSeen = false
        engine.cinema.leave()
    }

    /** С Android 12 окошко открывается само: об этом сказано в `SmallWindow`. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && engine.cinema.isShowing) openSmallWindow()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // Окошко закрыли крестиком, а не развернули.
        if (!isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.CREATED) engine.cinema.pause()
    }

    companion object {
        /** Открыть очередь: так сюда ведут уведомления. */
        const val QUEUE = "app.overdub.QUEUE"
    }
}
