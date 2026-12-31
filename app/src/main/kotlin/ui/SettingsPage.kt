package app.overdub.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.ProxyAddress
import app.overdub.engine.Engine
import app.overdub.engine.ProxyCheck
import app.overdub.engine.SignIn
import app.overdub.engine.State
import app.overdub.storage.PARALLEL
import app.overdub.storage.ProxyMode
import app.overdub.storage.QUALITIES
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Dropdown
import bitrix.ui.Edge
import bitrix.ui.Field
import bitrix.ui.Gap
import bitrix.ui.Identity
import bitrix.ui.Kind
import bitrix.ui.Presence
import bitrix.ui.Setting
import bitrix.ui.Switch
import bitrix.ui.Text

@Composable
fun SettingsPage(engine: Engine, state: State) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Edge, 0.dp, Edge, Edge), Arrangement.spacedBy(8.dp)) {
        Card { Account(engine, state) }
        Card(rows = true) { Files(engine, state) }
        state.diskError?.let { Text(it, size = 14.sp, color = Bitrix.tokens.error, lines = 4) }
        Card(rows = true) { Playback(engine, state) }
    }

@Composable
private fun Files(engine: Engine, state: State) {
    val prefs = state.prefs
    Setting("Прокси") {
        Dropdown(
            listOf("Как в Android", "Без прокси", "Свой"),
            prefs.proxy.ordinal,
            { index -> engine.changePrefs { it.copy(proxy = ProxyMode.entries[index]) } },
            "Прокси",
            Modifier.width(168.dp),
        )
    }
    if (prefs.proxy == ProxyMode.Custom) Proxy(engine, state)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder -> folder?.let(engine::useFolder) }
    Setting("Папка") {
        Button(prefs.folder?.let(::folderName) ?: "Загрузки", { picker.launch(null) }, height = 40.dp)
    }
    Setting("Качество") {
        val chosen = QUALITIES.indexOf(prefs.quality).coerceAtLeast(0)
        Dropdown(QUALITIES.map { "${it}p" }, chosen, { index -> engine.changePrefs { it.copy(quality = QUALITIES[index]) } }, "Качество при скачивании", Modifier.width(124.dp))
    }
    Setting("Переводить одновременно") {
        val counts = PARALLEL.toList()
        Dropdown(counts.map(Int::toString), counts.indexOf(prefs.parallel).coerceAtLeast(0), { index -> engine.changePrefs { it.copy(parallel = counts[index]) } }, "Переводить одновременно", Modifier.width(84.dp))
    }
}

@Composable
private fun Playback(engine: Engine, state: State) {
    Volume("Оригинал под голосом", state.prefs.ducked) { value -> engine.changePrefs { it.copy(ducked = value) } }
    Setting("Включать следующий ролик") {
        Switch(state.prefs.autoplay, { on -> engine.changePrefs { it.copy(autoplay = on) } }, "Включать следующий ролик")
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
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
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
            else -> "Подходят HTTP и SOCKS5, с паролем и без" to t.muted
        }
        Text(words, size = 14.sp, color = color, lines = 3)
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
        Identity(
            name,
            if (account != null) "Живые голоса доступны" else "Нужен для живых голосов",
            Modifier.weight(1f),
            // У каждого логина свой рисунок, и он не меняется от запуска к запуску.
            if (account != null) name.fold(7L) { seed, letter -> seed * 31 + letter.code } else 0,
            if (account != null) Presence.Online else Presence.Offline,
        )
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
