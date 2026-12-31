package app.overdub

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.overdub.engine.Tab
import app.overdub.ui.MainScreen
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
        // YouTube может добавить к ссылке и название.
        val text = intent.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        text.split(Regex("\\s+")).firstOrNull { it.startsWith("http") }?.let(engine::receive)
    }

    override fun onStart() {
        super.onStart()
        engine.news.isSeen = true
        engine.resume()
    }

    override fun onStop() {
        super.onStop()
        engine.news.isSeen = false
        engine.cinema.leave()
    }

    companion object {
        /** Открыть очередь: так сюда ведут уведомления. */
        const val QUEUE = "app.overdub.QUEUE"
    }
}
