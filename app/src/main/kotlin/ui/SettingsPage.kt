package app.overdub.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.BuildConfig
import app.overdub.ProxyAddress
import app.overdub.engine.Check
import app.overdub.engine.Engine
import app.overdub.engine.ProxyCheck
import app.overdub.engine.SignIn
import app.overdub.engine.State
import app.overdub.engine.Update
import app.overdub.storage.PARALLEL
import app.overdub.storage.ProxyMode
import app.overdub.storage.QUALITIES
import app.overdub.translation.OwnHosting
import bitrix.ui.Avatar
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Dropdown
import bitrix.ui.Edge
import bitrix.ui.Field
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.Kind
import bitrix.ui.Presence
import bitrix.ui.Setting
import bitrix.ui.Switch
import bitrix.ui.Text

@Composable
fun SettingsPage(engine: Engine, state: State) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Edge, 0.dp, Edge, 8.dp), Arrangement.spacedBy(16.dp)) {
        Group("Основные") {
            Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(Bitrix.tokens.gap)) { Account(engine, state) }
            Connection(engine, state)
            // С главного экрана сюда приходят именно за ним, тогда он уже раскрыт.
            var hosting by rememberSaveable { mutableStateOf(state.needsHosting) }
            val turn by animateFloatAsState(if (hosting) 90f else -90f)
            Setting("Свой хостинг", Modifier.clickable(null, null, role = Role.DropdownList) { hosting = !hosting }) {
                // Стрелка стоит под стрелками выпадающих списков.
                Icon(Icon.Back, Modifier.padding(end = 10.dp).rotate(turn))
            }
            AnimatedVisibility(hosting) { OwnHosting(engine, state) }
            Parallel(engine, state)
            Files(engine, state)
        }
        state.diskError?.let { Text(it, size = 14.sp, color = Bitrix.tokens.error, lines = 4) }
        Group("Плеер") {
            Setting("Включать следующий ролик") {
                Switch(state.prefs.autoplay, { on -> engine.changePrefs { it.copy(autoplay = on) } }, "Включать следующий ролик")
            }
            Setting("Жесты") {
                Switch(state.prefs.gestures, { on -> engine.changePrefs { it.copy(gestures = on) } }, "Жесты")
            }
        }
        Group("Приложение") { Updates(engine, state) }
    }

@Composable
private fun Group(title: String, rows: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, 20.sp, FontWeight.SemiBold)
    Card(rows = true) { rows() }
}

@Composable
private fun Connection(engine: Engine, state: State) {
    val mode = state.prefs.proxy
    Setting("Прокси") {
        Dropdown(
            listOf("Как в Android", "Без прокси", "Свой"),
            mode.ordinal,
            { index -> engine.changePrefs { it.copy(proxy = ProxyMode.entries[index]) } },
            "Прокси",
            Modifier.width(156.dp),
        )
    }
    if (mode == ProxyMode.Custom) Proxy(engine, state)
}

@Composable
private fun Parallel(engine: Engine, state: State) = Setting("Переводить одновременно") {
    val counts = PARALLEL.toList()
    Dropdown(counts.map(Int::toString), counts.indexOf(state.prefs.parallel).coerceAtLeast(0), { index -> engine.changePrefs { it.copy(parallel = counts[index]) } }, "Переводить одновременно", Modifier.width(84.dp))
}

@Composable
private fun Files(engine: Engine, state: State) {
    val prefs = state.prefs
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder -> folder?.let(engine::useFolder) }
    Setting("Папка") {
        Button(prefs.folder?.let(::folderName) ?: "Загрузки", { picker.launch(null) }, height = 40.dp)
    }
    Setting("Качество") {
        val chosen = QUALITIES.indexOf(prefs.quality).coerceAtLeast(0)
        Dropdown(QUALITIES.map { "${it}p" }, chosen, { index -> engine.changePrefs { it.copy(quality = QUALITIES[index]) } }, "Качество при скачивании", Modifier.width(124.dp))
    }
}

@Composable
private fun Proxy(engine: Engine, state: State) {
    val t = Bitrix.tokens
    val field = rememberTextFieldState(state.proxyAddress)
    val address = field.text.trim().toString()
    val known = ProxyAddress.parse(address) != null
    // Недописанный адрес не должен потеряться, когда со страницы уйдут.
    DisposableEffect(Unit) { onDispose { engine.useProxy(field.text.trim().toString(), check = false) } }
    Column(Modifier.padding(top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        BitrixTheme(t.copy(height = 46.dp)) {
            Field(field, "socks5://127.0.0.1:1080", Modifier.fillMaxWidth(), keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
        }
        val ready = known && state.proxyCheck != ProxyCheck.Running
        Button("Проверить", { engine.useProxy(address, check = true) }, kind = if (ready) Kind.Alt else Kind.Off, height = 40.dp)
        val check = state.proxyCheck.takeIf { address == state.proxyAddress } ?: ProxyCheck.No
        val (words, color) = when {
            !known && address.isNotEmpty() -> "Нужен вид socks5://адрес:порт или адрес:порт:логин:пароль" to t.muted
            check == ProxyCheck.Running -> "Проверяю" to t.muted
            check is ProxyCheck.Done && check.missing.isEmpty() -> "Работает: Яндекс и YouTube открываются" to t.ink
            check is ProxyCheck.Done -> "Через этот прокси не открывается: ${check.missing.joinToString()}" to t.error
            check is ProxyCheck.Failed -> check.error to t.error
            else -> "" to t.muted
        }
        if (words.isNotEmpty()) Text(words, size = 14.sp, color = color, lines = 3)
    }
}

@Composable
private fun OwnHosting(engine: Engine, state: State) {
    val t = Bitrix.tokens
    val field = rememberTextFieldState(state.hostingAddress)
    val address = field.text.trim().toString()
    val known = OwnHosting.parse(address) != null
    DisposableEffect(Unit) { onDispose { engine.useHosting(field.text.trim().toString(), check = false) } }
    Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        BitrixTheme(t.copy(height = 46.dp)) {
            Field(field, "Команда curl", Modifier.fillMaxWidth(), keyboard = KeyboardOptions(autoCorrectEnabled = false))
        }
        val ready = known && state.hostingCheck != Check.Running
        var help by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Small("Проверить", if (ready) Kind.Alt else Kind.Off) { engine.useHosting(address, check = true) }
            Small("Как это?") { help = true }
        }
        if (help) HostingHelp(onExample = { field.setTextAndPlaceCursorAtEnd(it); help = false }, onClose = { help = false })
        val check = state.hostingCheck.takeIf { address == state.hostingAddress } ?: Check.No
        val (words, color) = when {
            !known && address.isNotEmpty() -> "Это не похоже на команду загрузки файла. Нажми «Как это?», там написано, где её взять" to t.muted
            check == Check.Running -> "Отправляю пробный файл" to t.muted
            check == Check.Done -> "Работает" to t.ink
            check is Check.Failed -> check.error to t.error
            else -> "" to t.muted
        }
        if (words.isNotEmpty()) Text(words, size = 14.sp, color = color, lines = 5)
    }
}

@Composable
private fun Updates(engine: Engine, state: State) {
    val update = state.update
    val note = when (update) {
        Update.Idle -> ""
        Update.Checking -> "Проверяю"
        Update.NoReleases -> "Релизов ещё нет"
        Update.Latest -> "Последняя"
        is Update.Found -> "Вышла ${update.version}"
        is Update.Loading -> "Скачиваю ${update.version}: ${(update.part * 100).toInt()} %"
        is Update.Failed -> update.error
    }
    Setting("Версия ${BuildConfig.VERSION_NAME}", note = note) {
        when (update) {
            is Update.Found -> Small("Обновить", Kind.Main) { engine.updater.install(update.version) }
            Update.Checking, is Update.Loading -> Unit
            else -> Small("Проверить") { engine.updater.check() }
        }
    }
    Setting("Узнавать о новых версиях") {
        Switch(state.prefs.updates, { on -> engine.changePrefs { it.copy(updates = on) } }, "Узнавать о новых версиях")
    }
}

/** Портрет, имя и вход. Аккаунт нужен только живым голосам. */
@Composable
private fun Account(engine: Engine, state: State) {
    val t = Bitrix.tokens
    val context = LocalContext.current
    val account = state.account
    val name = account?.login ?: "Аккаунт Яндекса"
    Row(horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
        Avatar(
            name,
            // У каждого логина свой рисунок, и он не меняется от запуска к запуску.
            face = if (account != null) name.fold(7L) { seed, letter -> seed * 31 + letter.code } else 0,
            presence = if (account != null) Presence.Online else Presence.Offline,
        )
        Column(Modifier.weight(1f)) {
            Text(name, weight = FontWeight.Medium)
            Text(if (account != null) "Живые голоса доступны" else "Для живых голосов", size = 13.sp, color = t.muted, lines = 2)
        }
        when {
            account != null -> Small("Выйти", onClick = engine::signOut)
            state.signIn == null -> Small("Войти", Kind.Main) { browse(context, engine.startSignIn()) }
        }
    }
    state.signIn?.let { Code(engine, it) }
    state.signInError?.let { Text(it, size = 14.sp, color = t.error, lines = 4) }
}

@Composable
private fun Code(engine: Engine, signIn: SignIn) {
    val t = Bitrix.tokens
    val code = rememberTextFieldState()
    Text("Войди на открывшейся странице Яндекса и вставь сюда код с неё.", size = 14.sp, color = t.muted, lines = 3)
    BitrixTheme(t.copy(height = 46.dp)) { Field(code, "Код", Modifier.fillMaxWidth(), keyboard = KeyboardOptions(autoCorrectEnabled = false)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val ready = !signIn.busy && code.text.isNotBlank()
        Small("Готово", if (ready) Kind.Main else Kind.Off) { engine.finishSignIn(code.text.toString()) }
        Small("Отмена", if (signIn.busy) Kind.Off else Kind.Alt, engine::cancelSignIn)
    }
}

private fun browse(context: Context, address: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
        // На телефоне нет браузера. Войти без него нельзя, остальное работает и так.
    }
}

/** Последняя часть пути: `primary:Movies/Overdub` это «Overdub». */
private fun folderName(folder: String): String {
    val path = DocumentsContract.getTreeDocumentId(Uri.parse(folder))
    val name = path.substringAfterLast(':').substringAfterLast('/')
    return name.ifEmpty { "Память телефона" }.let { if (it.length > 18) it.take(18) + "…" else it }
}
