package app.overdub.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.engine.Engine
import app.overdub.engine.Import
import app.overdub.engine.Page
import app.overdub.engine.State
import app.overdub.engine.Tab
import app.overdub.engine.isLink
import app.overdub.storage.Source
import app.overdub.translation.Hosting
import app.overdub.translation.SOURCE_LANGUAGES
import app.overdub.translation.TARGET_LANGUAGES
import app.overdub.translation.isLivelySupported
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Choice
import bitrix.ui.DropZone
import bitrix.ui.Dropdown
import bitrix.ui.Edge
import bitrix.ui.Field
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.Kind
import bitrix.ui.Slider
import bitrix.ui.Switch
import bitrix.ui.Text
import bitrix.ui.TileProgress
import kotlin.math.roundToInt

/** Весь перевод помещается на экран без прокрутки, а свободное место забирает зона файлов. */
@Composable
fun TranslateTab(engine: Engine, state: State) {
    Column(Modifier.fillMaxSize().padding(horizontal = Edge)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).height(IntrinsicSize.Max).padding(bottom = 8.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Files(engine, state, Modifier.weight(1f))
                LinkRow(engine)
                Card(rows = true) { Column(Modifier.padding(vertical = 12.dp)) { Settings(engine, state) } }
            }
        }
        ActionButton(engine, state)
    }
}

/** Названия стоят в одном столбце, управление в другом: у строк общие края, высота и ширина. */
private val NAMES = 92.dp
private val ROW = 54.dp

/** Место для файлов. Здесь же видно, что выбрано и что происходит со ссылкой. */
@Composable
private fun Files(engine: Engine, state: State, modifier: Modifier) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        engine.addFiles(files.map { keep(context, it) })
    }
    val chosen = state.chosen
    val import = state.import
    val report = (import as? Import.Done)?.report
    if (import is Import.Ask || import == Import.Loading || import is Import.Failed || (chosen.isEmpty() && report != null)) {
        return Message(engine, import, modifier)
    }
    val (title, hint) = when (chosen.size) {
        0 -> "Выбери видео или аудио" to "Нажми, чтобы открыть файлы телефона"
        1 -> chosen[0].name to "Нажми, чтобы добавить ещё"
        else -> "Выбрано: ${chosen.size}" to "${chosen[0].name.shorten(28)} и ещё ${chosen.size - 1}"
    }
    val typed = engine.link.text
    val wrong = "Пока открываются только ролики и плейлисты YouTube".takeIf { !isLink(typed) && typed.trim().startsWith("http") }
    Box(modifier) {
        DropZone(title, { picker.launch(arrayOf("video/*", "audio/*")) }, Modifier.fillMaxHeight(), wrong ?: report ?: hint)
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            if (chosen.size > 1) {
                BitrixTheme(Bitrix.tokens.copy(surface = Bitrix.tokens.border)) { Button("Список", { engine.open(Page.Chosen) }, height = 38.dp) }
            }
            if (chosen.isNotEmpty()) IconButton(Icon.Close, "Убрать", { engine.hideAll(Tab.Translate) })
        }
    }
}

/** Вместо приглашения выбрать файлы: вопрос о плейлисте, ход загрузки, ошибка. */
@Composable
private fun Message(engine: Engine, import: Import, modifier: Modifier) {
    val t = Bitrix.tokens
    Box(modifier.fillMaxWidth().heightIn(min = 108.dp).background(t.surface, RoundedCornerShape(28.dp))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 24.dp, top = 20.dp, end = 52.dp, bottom = 20.dp), Arrangement.spacedBy(t.gap)) {
            when (import) {
                is Import.Ask -> {
                    Text("Этот ролик открыт из плейлиста. Что добавить?", size = 14.sp, lines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button("Весь плейлист", { engine.answer(import, true) }, kind = Kind.Main, height = 38.dp)
                        BitrixTheme(t.copy(surface = t.border)) { Button("Ролик", { engine.answer(import, false) }, height = 38.dp) }
                    }
                }
                Import.Loading -> {
                    Text("Открываю плейлист", size = 14.sp)
                    TileProgress(null, "Открываю плейлист")
                }
                is Import.Done -> Text(import.report, size = 14.sp, color = t.muted, lines = 4)
                is Import.Failed -> Text(import.error, size = 14.sp, color = t.error, lines = 4)
                Import.No -> Unit
            }
        }
        if (import != Import.Loading) IconButton(Icon.Close, "Убрать", engine::forgetImport, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

@Composable
private fun LinkRow(engine: Engine) {
    val focus = LocalFocusManager.current
    val ready = isLink(engine.link.text)
    fun add() {
        if (!ready) return
        focus.clearFocus()
        engine.addLink()
    }
    BitrixTheme(Bitrix.tokens.copy(height = 46.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(
                engine.link,
                "Ссылка на YouTube",
                Modifier.weight(1f),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onDone = { add() },
            )
            Button("Добавить", ::add, kind = if (ready) Kind.Main else Kind.Off, height = 46.dp)
        }
    }
}

@Composable
private fun Settings(engine: Engine, state: State) = BitrixTheme(Bitrix.tokens.copy(height = 42.dp)) {
    val prefs = state.prefs
    val width = Modifier.fillMaxWidth()
    Line("С языка") { Languages(SOURCE_LANGUAGES, prefs.from, "С языка", width) { code -> engine.changePrefs { it.copy(from = code) } } }
    Line("На язык") { Languages(TARGET_LANGUAGES, prefs.to, "На язык", width) { code -> engine.changePrefs { it.copy(to = code) } } }
    Line("Оригинал") {
        Choice(listOf("Слышно", "Убрать"), if (prefs.voiceOver) 0 else 1, { choice -> engine.changePrefs { it.copy(voiceOver = choice == 0) } }, "Голос оригинала", width)
    }
    // Строка остаётся на месте, чтобы экран не прыгал под пальцем.
    if (prefs.voiceOver) {
        Volume("Громкость", prefs.volume, Modifier.height(ROW), NAMES) { volume -> engine.changePrefs { it.copy(volume = volume) } }
    } else {
        Line("Громкость") { Text("Без оригинала", width, color = Bitrix.tokens.muted) }
    }
    Line("Голоса") {
        if (isLivelySupported(prefs.to)) {
            Choice(listOf("Обычные", "Живые"), if (prefs.lively) 1 else 0, { choice -> engine.changePrefs { it.copy(lively = choice == 1) } }, "Голоса", width)
        } else {
            Text("Только обычные", width, color = Bitrix.tokens.muted)
        }
    }
    Line("Субтитры") { Switch(prefs.subtitles, { on -> engine.changePrefs { it.copy(subtitles = on) } }, "Субтитры") }
    Line("Хостинг", prefs.hosting.term) {
        Dropdown(Hosting.entries.map(Hosting::title), prefs.hosting.ordinal, { index -> engine.changePrefs { it.copy(hosting = Hosting.entries[index]) } }, "Хостинг", width)
    }
}

@Composable
private fun Languages(all: List<Pair<String, String>>, code: String, label: String, modifier: Modifier, onPick: (String) -> Unit) =
    Dropdown(all.map { it.second }, all.indexOfFirst { it.first == code }.coerceAtLeast(0), { onPick(all[it].first) }, label, modifier)

@Composable
private fun Line(title: String, note: String = "", control: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().height(ROW), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
        Column(Modifier.width(NAMES)) {
            Text(title, weight = FontWeight.Medium)
            if (note.isNotEmpty()) Text(note, size = 12.sp, color = Bitrix.tokens.muted)
        }
        Box(Modifier.weight(1f), Alignment.CenterEnd) { control() }
    }

@Composable
internal fun Volume(name: String, value: Float, modifier: Modifier = Modifier, nameWidth: Dp = 104.dp, onChange: (Float) -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
        Text(name, Modifier.width(nameWidth), weight = FontWeight.Medium, lines = 2)
        // Дорожка начинается с отступа под ручку, сдвиг ставит её вровень с соседними строками.
        Slider(value, onChange, name, Modifier.weight(1f).offset(x = (-12).dp), step = 0.01f)
        Text("${(value * 100).roundToInt()} %", Modifier.width(40.dp), weight = FontWeight.Medium, align = TextAlign.End)
    }

@Composable
private fun ActionButton(engine: Engine, state: State) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    // О конце перевода сообщит уведомление, но без ответа на этот вопрос перевод тоже идёт.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    if (state.needsLogin) {
        return Button("Войти в Яндекс для живых голосов", { engine.open(Page.Settings) }, modifier, Kind.Main)
    }
    val chosen = isLink(engine.link.text) || state.chosen.isNotEmpty()
    val ready = chosen && state.prefs.from != state.prefs.to && state.import != Import.Loading
    Button("Перевести", {
        focus.clearFocus()
        engine.translate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }, modifier, if (ready) Kind.Main else Kind.Off)
}

/** Запоминает файл так, чтобы его можно было открыть и после перезапуска. */
private fun keep(context: Context, file: Uri): Source.File {
    context.contentResolver.takePersistableUriPermission(file, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val name = context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    return Source.File(file.toString(), name ?: "Файл")
}

private fun String.shorten(limit: Int) = if (length <= limit) this else take(limit).trimEnd() + "…"
