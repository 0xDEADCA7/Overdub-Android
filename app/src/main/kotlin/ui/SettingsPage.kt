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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.BuildConfig
import app.overdub.ProxyAddress
import app.overdub.engine.Engine
import app.overdub.engine.ProxyCheck
import app.overdub.engine.SignIn
import app.overdub.engine.State
import app.overdub.engine.Update
import app.overdub.storage.PARALLEL
import app.overdub.storage.ProxyMode
import app.overdub.storage.QUALITIES
import app.overdub.words.Lang
import app.overdub.words.lang
import app.overdub.words.tr
import bitrix.ui.Avatar
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Dropdown
import bitrix.ui.Edge
import bitrix.ui.Field
import bitrix.ui.Gap
import bitrix.ui.Kind
import bitrix.ui.Presence
import bitrix.ui.Setting
import bitrix.ui.Switch
import bitrix.ui.Text

@Composable
fun SettingsPage(engine: Engine, state: State) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Edge, 0.dp, Edge, 8.dp), Arrangement.spacedBy(12.dp)) {
        Group(tr("Основные")) {
            Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(Bitrix.tokens.gap)) { Account(engine, state) }
            Connection(engine, state)
            Hostings(engine, state)
            Parallel(engine, state)
            Files(engine, state)
        }
        state.diskError?.let { Text(it, size = 14.sp, color = Bitrix.tokens.error, lines = 4) }
        Group(tr("Плеер")) {
            Setting(tr("Включать следующий ролик")) {
                Switch(state.prefs.autoplay, { on -> engine.changePrefs { it.copy(autoplay = on) } }, tr("Включать следующий ролик"))
            }
            Setting(tr("Жесты")) {
                Switch(state.prefs.gestures, { on -> engine.changePrefs { it.copy(gestures = on) } }, tr("Жесты"))
            }
        }
        Group(tr("Приложение")) {
            Setting(tr("Язык")) {
                Dropdown(LANGUAGES, lang.ordinal, { index -> engine.changePrefs { it.copy(lang = Lang.entries[index]) } }, tr("Язык"), Modifier.width(132.dp))
            }
            Updates(engine, state)
        }
    }

/** В порядке [Lang]. Каждый язык назван по-своему, чтобы его нашёл тот, кто не понимает остальных. */
private val LANGUAGES = listOf("Русский", "English")

@Composable
private fun Group(title: String, rows: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, 20.sp, FontWeight.SemiBold)
    Card(rows = true) { rows() }
}

@Composable
private fun Connection(engine: Engine, state: State) {
    val mode = state.prefs.proxy
    Setting(tr("Прокси")) {
        Dropdown(
            listOf(tr("Как в Android"), tr("Без прокси"), tr("Свой")),
            mode.ordinal,
            { index -> engine.changePrefs { it.copy(proxy = ProxyMode.entries[index]) } },
            tr("Прокси"),
            Modifier.width(156.dp),
        )
    }
    if (mode == ProxyMode.Custom) Proxy(engine, state)
}

@Composable
private fun Parallel(engine: Engine, state: State) = Setting(tr("Переводить одновременно")) {
    val counts = PARALLEL.toList()
    Dropdown(counts.map(Int::toString), counts.indexOf(state.prefs.parallel).coerceAtLeast(0), { index -> engine.changePrefs { it.copy(parallel = counts[index]) } }, tr("Переводить одновременно"), Modifier.width(84.dp))
}

@Composable
private fun Files(engine: Engine, state: State) {
    val prefs = state.prefs
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder -> folder?.let(engine::useFolder) }
    Setting(tr("Папка")) {
        Button(prefs.folder?.let(::folderName) ?: tr("Загрузки"), { picker.launch(null) }, height = 40.dp)
    }
    Setting(tr("Качество")) {
        val chosen = QUALITIES.indexOf(prefs.quality).coerceAtLeast(0)
        Dropdown(QUALITIES.map { "${it}p" }, chosen, { index -> engine.changePrefs { it.copy(quality = QUALITIES[index]) } }, tr("Качество при скачивании"), Modifier.width(124.dp))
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
        Button(tr("Проверить"), { engine.useProxy(address, check = true) }, kind = if (ready) Kind.Alt else Kind.Off, height = 40.dp)
        val check = state.proxyCheck.takeIf { address == state.proxyAddress } ?: ProxyCheck.No
        val (words, color) = when {
            !known && address.isNotEmpty() -> tr("Нужен вид socks5://адрес:порт или адрес:порт:логин:пароль") to t.muted
            check == ProxyCheck.Running -> tr("Проверяю") to t.muted
            check is ProxyCheck.Done && check.missing.isEmpty() -> tr("Работает: Яндекс и YouTube открываются") to t.ink
            check is ProxyCheck.Done -> tr("Через этот прокси не открывается: {}", check.missing.joinToString()) to t.error
            check is ProxyCheck.Failed -> check.error to t.error
            else -> "" to t.muted
        }
        if (words.isNotEmpty()) Text(words, size = 14.sp, color = color, lines = 3)
    }
}

@Composable
private fun Updates(engine: Engine, state: State) {
    val update = state.update
    val note = when (update) {
        Update.Idle -> ""
        Update.Checking -> tr("Проверяю")
        Update.NoReleases -> tr("Релизов ещё нет")
        Update.Latest -> tr("Последняя")
        is Update.Found -> tr("Вышла {}", update.version)
        is Update.Loading -> tr("Скачиваю {}: {} %", update.version, (update.part * 100).toInt())
        is Update.Failed -> update.error
    }
    Setting(tr("Версия {}", BuildConfig.VERSION_NAME), note = note) {
        when (update) {
            is Update.Found -> Small(tr("Обновить"), Kind.Main) { engine.updater.install(update.version) }
            Update.Checking, is Update.Loading -> Unit
            else -> Small(tr("Проверить")) { engine.updater.check() }
        }
    }
    Setting(tr("Узнавать о новых версиях")) {
        Switch(state.prefs.updates, { on -> engine.changePrefs { it.copy(updates = on) } }, tr("Узнавать о новых версиях"))
    }
}

/** Портрет, имя и вход. Аккаунт нужен только живым голосам. */
@Composable
private fun Account(engine: Engine, state: State) {
    val t = Bitrix.tokens
    val context = LocalContext.current
    val account = state.account
    val name = account?.login ?: tr("Аккаунт Яндекса")
    Row(horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
        Avatar(
            name,
            // У каждого логина свой рисунок, и он не меняется от запуска к запуску.
            face = if (account != null) name.fold(7L) { seed, letter -> seed * 31 + letter.code } else 0,
            presence = if (account != null) Presence.Online else Presence.Offline,
        )
        Column(Modifier.weight(1f)) {
            Text(name, weight = FontWeight.Medium)
            Text(if (account != null) tr("Живые голоса доступны") else tr("Для живых голосов"), size = 13.sp, color = t.muted, lines = 2)
        }
        when {
            account != null -> Small(tr("Выйти"), onClick = engine::signOut)
            state.signIn == null -> Small(tr("Войти"), Kind.Main) { browse(context, engine.startSignIn()) }
        }
    }
    state.signIn?.let { Code(engine, it) }
    state.signInError?.let { Text(it, size = 14.sp, color = t.error, lines = 4) }
}

@Composable
private fun Code(engine: Engine, signIn: SignIn) {
    val t = Bitrix.tokens
    val code = rememberTextFieldState()
    Text(tr("Войди на открывшейся странице Яндекса и вставь сюда код с неё."), size = 14.sp, color = t.muted, lines = 3)
    BitrixTheme(t.copy(height = 46.dp)) { Field(code, tr("Код"), Modifier.fillMaxWidth(), keyboard = KeyboardOptions(autoCorrectEnabled = false)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val ready = !signIn.busy && code.text.isNotBlank()
        Small(tr("Готово"), if (ready) Kind.Main else Kind.Off) { engine.finishSignIn(code.text.toString()) }
        Small(tr("Отмена"), if (signIn.busy) Kind.Off else Kind.Alt, engine::cancelSignIn)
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
    return name.ifEmpty { tr("Память телефона") }.let { if (it.length > 18) it.take(18) + "…" else it }
}
