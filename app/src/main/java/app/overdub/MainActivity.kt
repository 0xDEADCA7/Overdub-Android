package app.overdub

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.overdub.ui.LinkScreen
import app.overdub.ui.PlayerScreen
import bitrix.ui.BitrixTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (savedInstanceState == null) take(intent)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val player = state.player
            BitrixTheme {
                if (player == null) {
                    LinkScreen(state, model.field, model::translate, model::cancel)
                } else {
                    BackHandler(onBack = model::closePlayer)
                    PlayerScreen(player, model::closePlayer)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    /** Ссылка, которой поделились из другого приложения. YouTube может добавить к ней и название. */
    private fun take(intent: Intent) {
        val text = intent.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val link = text.split(Regex("\\s+")).firstOrNull { it.startsWith("http") } ?: return
        model.cancel()
        model.closePlayer()
        model.field.setTextAndPlaceCursorAtEnd(link)
    }

    /** В этой версии плеер в фоне не играет. */
    override fun onStop() {
        super.onStop()
        model.state.value.player?.player?.pause()
    }
}
