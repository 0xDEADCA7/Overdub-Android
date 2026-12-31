package app.overdub.ui

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import app.overdub.player.DubPlayer
import bitrix.ui.Bitrix
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Edge
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.Kind
import bitrix.ui.Slider
import bitrix.ui.Spinner
import bitrix.ui.Text
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(dub: DubPlayer, onClose: () -> Unit) {
    val t = Bitrix.tokens
    val player = dub.player
    var playing by remember(dub) { mutableStateOf(player.playWhenReady) }
    var waiting by remember(dub) { mutableStateOf(true) }
    var error by remember(dub) { mutableStateOf<String?>(null) }
    var shape by remember(dub) { mutableFloatStateOf(16f / 9) }
    var position by remember(dub) { mutableFloatStateOf(0f) }
    var dragged by remember(dub) { mutableStateOf<Float?>(null) }
    val duration = dub.video.duration.toFloat()

    DisposableEffect(dub) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.playWhenReady && player.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)
                waiting = player.playbackState == Player.STATE_BUFFERING
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.height > 0) shape = size.width * size.pixelWidthHeightRatio / size.height
            }

            override fun onPlayerErrorChanged(problem: PlaybackException?) {
                error = when {
                    problem == null -> null
                    problem.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "YouTube перестал отдавать ролик. Вернись назад и открой его ещё раз"
                    else -> "Ролик не играет: ${problem.cause?.message ?: problem.errorCodeName}"
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(dub) {
        while (true) {
            position = player.currentPosition / 1000f
            delay(200)
        }
    }
    fun toggle() {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.playerError != null) player.prepare()
        if (playing) player.pause() else player.play()
    }

    Column(Modifier.fillMaxSize().background(t.background).systemBarsPadding()) {
        Row(Modifier.padding(horizontal = Edge, vertical = Gap), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
            IconButton(Icon.Back, "Назад", onClose, filled = true)
            Text(dub.video.title, weight = FontWeight.Medium, lines = 2)
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black), Alignment.Center) {
            AndroidView(
                { SurfaceView(it).also(player::setVideoSurfaceView) },
                // Без обрезки SurfaceView стирает всё, что нарисовано вокруг него.
                Modifier.aspectRatio(shape).clipToBounds().clickable(onClickLabel = "Пауза") { toggle() },
                update = { it.keepScreenOn = playing },
            )
            val problem = error
            if (problem != null) {
                Text(problem, Modifier.background(Color.Black.copy(alpha = 0.7f)).padding(Edge), size = 14.sp, color = t.error, lines = 4)
            } else if (waiting) {
                Spinner("Загружаю ролик", size = 40.dp)
            }
        }
        Column(Modifier.padding(horizontal = Edge, vertical = Gap)) {
            val part = dragged ?: (position / duration)
            // Каждая перемотка заново открывает ролик, поэтому она одна, в конце движения.
            Slider(part, { dragged = it }, "Перемотка", onRelease = {
                dragged?.let { position = it * duration; player.seekTo((position * 1000).toLong()) }
                dragged = null
            })
            Row(Modifier.fillMaxWidth().padding(bottom = Gap), verticalAlignment = Alignment.CenterVertically) {
                Text("${clock(part * duration)} / ${clock(duration)}", Modifier.weight(1f), size = 14.sp, color = t.muted)
                Button(if (playing) "Пауза" else "Играть", ::toggle, kind = Kind.Main, height = 44.dp)
            }
            Card {
                Volume("Оригинал", dub.mixer.original) { dub.mixer.original = it }
                Volume("Перевод", dub.mixer.translation) { dub.mixer.translation = it }
                Volume("Оригинал под голосом", dub.mixer.ducked) { dub.mixer.ducked = it }
            }
        }
    }
}

@Composable
private fun Volume(name: String, initial: Float, onChange: (Float) -> Unit) {
    var value by remember { mutableFloatStateOf(initial) }
    Column {
        Row {
            Text(name, Modifier.weight(1f), weight = FontWeight.Medium)
            Text("${(value * 100).roundToInt()} %", size = 14.sp, color = Bitrix.tokens.muted)
        }
        Slider(value, { value = it; onChange(it) }, name)
    }
}

private fun clock(seconds: Float): String {
    val whole = seconds.toInt()
    val (hours, minutes) = whole / 3600 to whole / 60 % 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, whole % 60) else String.format(Locale.ROOT, "%d:%02d", minutes, whole % 60)
}
