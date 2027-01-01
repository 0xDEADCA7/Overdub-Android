package app.overdub.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import app.overdub.engine.Engine
import app.overdub.engine.Follow
import app.overdub.engine.Item
import app.overdub.engine.Saving
import app.overdub.engine.State
import app.overdub.engine.Status
import app.overdub.engine.Watching
import app.overdub.playback.DubPlayer
import app.overdub.playback.SKIP
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Dropdown
import bitrix.ui.Edge
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.Kind
import bitrix.ui.Slider
import bitrix.ui.Spinner
import bitrix.ui.Text
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

/** Что сейчас делает плеер. */
private class Playing(val dub: DubPlayer) {
    var isOn by mutableStateOf(dub.player.playWhenReady)
    var isWaiting by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var position by mutableDoubleStateOf(0.0)
    var duration by mutableDoubleStateOf(0.0)

    /** Стороны картинки. Ноль, если её в записи нет. */
    var shape by mutableFloatStateOf(0f)

    /** Куда ведут ползунок. Перематываем, когда его отпустят: каждая перемотка заново открывает ролик. */
    var dragged by mutableStateOf<Float?>(null)

    val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = read()

        override fun onVideoSizeChanged(size: VideoSize) = read()

        override fun onPlayerErrorChanged(problem: PlaybackException?) {
            error = when {
                problem == null -> null
                problem.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> tr("YouTube перестал отдавать ролик. Вернись назад и открой его ещё раз")
                else -> tr("Ролик не играет: {}", problem.cause?.message ?: problem.errorCodeName)
            }
        }
    }

    fun read() {
        val player = dub.player
        isOn = player.playWhenReady && player.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)
        isWaiting = player.playbackState == Player.STATE_BUFFERING
        val size = player.videoSize
        if (size.height > 0) shape = size.width * size.pixelWidthHeightRatio / size.height
        duration = dub.duration
        position = dub.position
    }

    fun toggle() {
        val player = dub.player
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.playerError != null) player.prepare()
        if (isOn) player.pause() else player.play()
    }

    /** Что только что сделал жест. Видно недолго. */
    var hint by mutableStateOf<String?>(null)
    var hints by mutableIntStateOf(0)
    private var skipped = 0
    private var usual: Float? = null

    /** Перематывает на [seconds]. Несколько нажатий подряд складываются. */
    fun skip(seconds: Int) {
        if (duration == 0.0) return
        skipped = if (hint != null && skipped * seconds > 0) skipped + seconds else seconds
        position = (dub.position + seconds).coerceIn(0.0, duration)
        dub.player.seekTo((position * 1000).toLong())
        hint = (if (skipped > 0) "+" else "−") + tr("{} с", abs(skipped))
        hints++
    }

    /** Ускоряет ролик, пока держат палец. */
    fun hurry() {
        if (!isOn) return
        usual = dub.player.playbackParameters.speed
        dub.player.setPlaybackSpeed(2f)
        skipped = 0
        hint = "2×"
    }

    fun calm() {
        usual?.let(dub.player::setPlaybackSpeed) ?: return
        usual = null
        hint = null
    }

    fun seek() {
        dragged?.let {
            position = it * duration
            dub.player.seekTo((position * 1000).toLong())
        }
        dragged = null
    }
}

@Composable
fun PlayerScreen(engine: Engine, state: State, watching: Watching) {
    val t = Bitrix.tokens
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var subtitles by rememberSaveable { mutableStateOf(false) }
    val playing = watching.dub?.let { dub -> remember(dub) { Playing(dub) } }
    if (playing != null) Follow(playing)
    SmallWindow(playing?.shape ?: 0f, playing?.isOn == true)
    if (isInSmallWindow()) {
        return Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            if (playing != null) Picture(playing)
            if (playing?.isWaiting != false) Spinner(tr("Загружаю ролик"), size = 40.dp)
        }
    }
    Fullscreen(fullscreen, (playing?.shape ?: 0f) >= 1f)
    BackHandler(fullscreen) { fullscreen = false }
    val item = state.item(watching.id)

    if (fullscreen) {
        var touched by remember { mutableIntStateOf(0) }
        var hidden by remember { mutableStateOf(false) }
        LaunchedEffect(touched, playing?.isOn, playing?.dragged) {
            hidden = false
            if (playing?.isOn != true || playing.dragged != null) return@LaunchedEffect
            delay(IDLE)
            hidden = true
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Screen(engine, state, watching, playing, subtitles, if (hidden) 0 else 132) { if (hidden) touched++ else hidden = true }
            if (!hidden && playing != null) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .displayCutoutPadding()
                        .padding(16.dp)
                        .widthIn(max = 720.dp)
                        .background(t.background.copy(alpha = 0.9f), RoundedCornerShape(28.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Seek(playing)
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        MainButtons(playing, Modifier.weight(1f))
                        if (watching.cues != null) Lit(tr("Субтитры"), subtitles) { subtitles = !subtitles }
                        Raised(tr("Свернуть"), { fullscreen = false })
                    }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = Gap), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
            IconButton(Icon.Back, tr("Назад"), engine.cinema::close, filled = true)
            Column(Modifier.weight(1f)) {
                Text(watching.title, weight = FontWeight.SemiBold)
                item?.let(::note)?.let { (words, isError) -> Text(words, size = 13.sp, color = if (isError) t.error else t.muted) }
            }
            // «Открыть» и «Поделиться» вместе сюда не помещаются, они есть в карточке.
            if (item != null && !item.hasFile) FileButtons(item, engine)
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
            Screen(engine, state, watching, playing, subtitles, 0) { playing?.toggle() }
        }
        if (playing != null) {
            Column(Modifier.widthIn(max = 640.dp).padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Seek(playing)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { MainButtons(playing, Modifier.weight(1f)) }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    if (watching.cues != null) Lit(tr("Субтитры"), subtitles, Modifier.weight(1f)) { subtitles = !subtitles }
                    Raised(tr("Во весь экран"), { fullscreen = true }, Modifier.weight(1f))
                }
                Volumes(engine, state, playing.dub)
            }
        }
    }
}

/** Слушает плеер, пока он на экране. */
@Composable
private fun Follow(playing: Playing) {
    DisposableEffect(playing) {
        playing.dub.player.addListener(playing.listener)
        playing.read()
        onDispose { playing.dub.player.removeListener(playing.listener) }
    }
    LaunchedEffect(playing) {
        while (true) {
            playing.position = playing.dub.position
            delay(200)
        }
    }
}

/** Прячет системные полосы и поворачивает телефон, если ролик [wide]. */
@Composable
private fun Fullscreen(on: Boolean, wide: Boolean) {
    val activity: Activity = LocalActivity.current ?: return
    DisposableEffect(on, wide) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (on) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
            if (wide) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (!on) return@onDispose
            bars.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
}

/** Картинка, субтитры и сообщения поверх неё. [covered]: сколько места снизу занимает управление. */
@Composable
private fun Screen(engine: Engine, state: State, watching: Watching, playing: Playing?, subtitles: Boolean, covered: Int, onTap: () -> Unit) {
    val t = Bitrix.tokens
    Box(Modifier.fillMaxSize().gestures(playing, state.prefs.gestures, onTap), Alignment.Center) {
        if (playing != null) Picture(playing)
        val problem = watching.error ?: playing?.error
        when {
            problem != null -> Message(problem, t.error)
            playing == null || playing.isWaiting -> Spinner(tr("Загружаю ролик"), size = 40.dp)
            playing.shape == 0f -> Message(watching.title, t.ink)
        }
        if (subtitles && playing != null) watching.cues?.at(playing.position)?.let { Caption(it, covered) }
        Offer(engine, state, watching.follow)
        if (playing != null) Hint(playing)
    }
}

@Composable
private fun Picture(playing: Playing) = key(playing) {
    AndroidView(
        { SurfaceView(it).also(playing.dub.player::setVideoSurfaceView) },
        // Без обрезки SurfaceView стирает всё, что нарисовано вокруг него.
        Modifier.aspectRatio(playing.shape.takeIf { it > 0 } ?: (16f / 9)).clipToBounds(),
        update = { it.keepScreenOn = playing.isOn },
    )
}

/** Двойное нажатие слева и справа перематывает, удержание ускоряет. */
@Composable
private fun Modifier.gestures(playing: Playing?, on: Boolean, onTap: () -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    return semantics {
        onClick(tr("Пауза")) {
            tap()
            true
        }
    }.pointerInput(playing, on) {
        // Без двойного нажатия одиночное срабатывает сразу.
        if (!on) return@pointerInput detectTapGestures { tap() }
        detectTapGestures(
            onPress = {
                tryAwaitRelease()
                playing?.calm()
            },
            onTap = { tap() },
            onLongPress = { playing?.hurry() },
            onDoubleTap = { playing?.skip(if (it.x < size.width / 2) -SKIP else SKIP) },
        )
    }
}

@Composable
private fun BoxScope.Hint(playing: Playing) {
    LaunchedEffect(playing.hints) {
        delay(HINT)
        if (playing.hint != "2×") playing.hint = null
    }
    val words = playing.hint ?: return
    Text(
        words,
        Modifier.align(Alignment.TopCenter).displayCutoutPadding().padding(top = Edge).background(Color.Black.copy(alpha = 0.63f), RoundedCornerShape(12.dp)).padding(14.dp, 7.dp),
        16.sp,
        FontWeight.SemiBold,
        Color.White,
    )
}

@Composable
private fun Message(words: String, color: Color) =
    Text(words, Modifier.padding(Edge).background(Color.Black.copy(alpha = 0.63f), RoundedCornerShape(12.dp)).padding(14.dp, 9.dp), 16.sp, FontWeight.Medium, color, 4, TextAlign.Center)

@Composable
private fun BoxScope.Caption(words: String, covered: Int) = Text(
    words,
    Modifier
        .align(Alignment.BottomCenter)
        .padding(horizontal = 16.dp)
        .padding(bottom = (covered + 12).dp)
        .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
        .padding(10.dp, 5.dp),
    18.sp,
    FontWeight.SemiBold,
    Color.White,
    5,
    TextAlign.Center,
)

/** Предложение включить следующий ролик поверх закончившегося. */
@Composable
private fun Offer(engine: Engine, state: State, follow: Follow) {
    val t = Bitrix.tokens
    val status = (follow as? Follow.Opening)?.let { state.item(it.id)?.status }
    val (words, title) = when (follow) {
        is Follow.Soon -> tr("Следующий через {} с", follow.seconds) to follow.title
        is Follow.Opening -> when (status) {
            is Status.Failed -> tr("Следующий не открылся")
            is Status.Running -> status.progress.words
            else -> tr("Открываю следующий")
        } to follow.title
        Follow.No, Follow.Declined -> return
    }
    Column(
        Modifier.padding(Edge).widthIn(max = 420.dp).background(t.background.copy(alpha = 0.92f), RoundedCornerShape(20.dp)).padding(24.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Text(words, size = 14.sp, color = if (status is Status.Failed) t.error else t.muted, lines = 2, align = TextAlign.Center)
        Text(title, size = 16.sp, weight = FontWeight.SemiBold, lines = 2, align = TextAlign.Center)
        if (follow is Follow.Soon) {
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                Small(tr("Включить"), Kind.Main) { engine.cinema.answer(true) }
                Raised(tr("Не включать"), { engine.cinema.answer(false) })
            }
        }
    }
}

@Composable
private fun Seek(playing: Playing) {
    val part = playing.dragged ?: if (playing.duration > 0) (playing.position / playing.duration).toFloat() else 0f
    Slider(part, { if (playing.duration > 0) playing.dragged = it }, tr("Перемотка"), onRelease = playing::seek)
}

/** Пауза, время и скорость. */
@Composable
private fun MainButtons(playing: Playing, space: Modifier) {
    val position = playing.dragged?.let { it * playing.duration } ?: playing.position
    Raised(if (playing.isOn) tr("Пауза") else tr("Играть"), playing::toggle)
    Text("${clock(position)} / ${clock(playing.duration)}", space, 14.sp, FontWeight.Medium)
    var speed by remember(playing) { mutableFloatStateOf(playing.dub.player.playbackParameters.speed) }
    Lifted {
        Dropdown(SPEEDS.map { it.second }, SPEEDS.indexOfFirst { it.first == speed }.coerceAtLeast(0), {
            speed = SPEEDS[it].first
            playing.dub.player.setPlaybackSpeed(speed)
        }, tr("Скорость"), Modifier.width(100.dp))
    }
}

/** Громкость каждой дорожки, которая есть у ролика. */
@Composable
private fun Volumes(engine: Engine, state: State, dub: DubPlayer) {
    val mixer = dub.mixer
    if (mixer == null) {
        var volume by remember(dub) { mutableFloatStateOf(dub.player.volume) }
        return Level(tr("Громкость"), volume) { volume = it; dub.player.volume = it }
    }
    var original by remember(dub) { mutableFloatStateOf(mixer.original) }
    var translation by remember(dub) { mutableFloatStateOf(mixer.translation) }
    Level(tr("Оригинал"), original) { original = it; mixer.original = it }
    Level(tr("Перевод"), translation) { translation = it; mixer.translation = it }
    // Уровень один на все ролики, с ним же ролик и скачается.
    Level(tr("Оригинал под голосом"), state.prefs.ducked) { value -> mixer.ducked = value; engine.changePrefs { it.copy(ducked = value) } }
}

@Composable
private fun Level(name: String, value: Float, onChange: (Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.width(164.dp), 14.sp, FontWeight.Medium)
    Slider(value, onChange, name, Modifier.weight(1f), step = 0.01f)
}

/** Управление на фоне плеера: заливка на тон светлее, чем на обычном экране. */
@Composable
private fun Lifted(content: @Composable () -> Unit) = BitrixTheme(Bitrix.tokens.copy(surface = Bitrix.tokens.border, height = 40.dp), content = content)

@Composable
private fun Raised(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Lifted { Button(text, onClick, modifier, height = 40.dp) }

@Composable
private fun Lit(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Lifted { Button(text, onClick, modifier, if (on) Kind.Main else Kind.Alt, 40.dp) }

/** Ход скачивания одной строкой под названием и признак ошибки. */
private fun note(item: Item): Pair<String, Boolean>? = when (val saving = item.saving) {
    is Saving.Running -> saving.progress.words to false
    is Saving.Failed -> tr("Не скачалось: {}", saving.error) to true
    Saving.No -> if (item.hasFile) tr("Сохранено на телефоне") to false else null
}

internal fun clock(seconds: Double): String {
    val whole = seconds.toInt().coerceAtLeast(0)
    val (hours, minutes) = whole / 3600 to whole / 60 % 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, whole % 60) else String.format(Locale.ROOT, "%d:%02d", minutes, whole % 60)
}

private val SPEEDS = listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×")

/** Через сколько миллисекунд покоя управление прячется во весь экран. */
private const val IDLE = 3000L

/** Сколько миллисекунд видно, на сколько перемотал жест. */
private const val HINT = 800L
