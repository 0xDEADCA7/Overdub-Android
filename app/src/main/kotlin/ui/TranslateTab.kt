package app.overdub.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.engine.Engine
import app.overdub.engine.Import
import app.overdub.engine.Page
import app.overdub.engine.State
import app.overdub.engine.Tab
import app.overdub.engine.describe
import app.overdub.engine.isLink
import app.overdub.storage.Source
import app.overdub.translation.Hosting
import app.overdub.translation.SOURCE_LANGUAGES
import app.overdub.translation.TARGET_LANGUAGES
import app.overdub.translation.isLivelySupported
import app.overdub.words.tr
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
    if (import is Import.Ask || import is Import.Loading || import is Import.Failed || (chosen.isEmpty() && report != null)) {
        return Message(engine, import, modifier)
    }
    val (title, hint) = when (chosen.size) {
        0 -> tr("Выбери видео или аудио") to tr("Нажми, чтобы открыть файлы телефона")
        1 -> chosen[0].name to tr("Нажми, чтобы добавить ещё")
        else -> tr("Выбрано: {}", chosen.size) to tr("{} и ещё {}", chosen[0].name.shorten(28), chosen.size - 1)
    }
    val typed = engine.link.text
    val wrong = tr("Пока открываются только ролики и плейлисты YouTube").takeIf { !isLink(typed) && typed.trim().startsWith("http") }
    Box(modifier) {
        DropZone(title, { picker.launch(arrayOf("video/*", "audio/*")) }, Modifier.fillMaxHeight(), wrong ?: report ?: hint)
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            if (chosen.size > 1) {
                BitrixTheme(Bitrix.tokens.copy(surface = Bitrix.tokens.border)) { Button(tr("Список"), { engine.open(Page.Chosen) }, height = 38.dp) }
            }
            if (chosen.isNotEmpty()) IconButton(Icon.Close, tr("Убрать"), { engine.hideAll(Tab.Translate) })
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
                    Text(tr("Этот ролик открыт из плейлиста. Что добавить?"), size = 14.sp, lines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(tr("Весь плейлист"), { engine.answer(import, true) }, kind = Kind.Main, height = 38.dp)
                        BitrixTheme(t.copy(surface = t.border)) { Button(tr("Ролик"), { engine.answer(import, false) }, height = 38.dp) }
                    }
                }
                is Import.Loading -> {
                    Text(import.words, size = 14.sp)
                    TileProgress(null, import.words)
                }
                is Import.Done -> Text(import.report, size = 14.sp, color = t.muted, lines = 4)
                is Import.Failed -> Text(import.error, size = 14.sp, color = t.error, lines = 4)
                Import.No -> Unit
            }
        }
        if (import !is Import.Loading) IconButton(Icon.Close, tr("Убрать"), engine::forgetImport, Modifier.align(Alignment.TopEnd).padding(8.dp))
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
                tr("Ссылка на YouTube"),
                Modifier.weight(1f),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onDone = { add() },
            )
            Button(tr("Добавить"), ::add, kind = if (ready) Kind.Main else Kind.Off, height = 46.dp)
        }
    }
}

@Composable
private fun Settings(engine: Engine, state: State) = BitrixTheme(Bitrix.tokens.copy(height = 42.dp)) {
    val prefs = state.prefs
    val width = Modifier.fillMaxWidth()
    Line(tr("С языка")) { Languages(SOURCE_LANGUAGES, prefs.from, tr("С языка"), width) { code -> engine.changePrefs { it.copy(from = code) } } }
    Line(tr("На язык")) { Languages(TARGET_LANGUAGES, prefs.to, tr("На язык"), width) { code -> engine.changePrefs { it.copy(to = code) } } }
    Line(tr("Оригинал")) {
        Choice(listOf(tr("Слышно"), tr("Убрать")), if (prefs.voiceOver) 0 else 1, { choice -> engine.changePrefs { it.copy(voiceOver = choice == 0) } }, tr("Голос оригинала"), width)
    }
    // Строка остаётся на месте, чтобы экран не прыгал под пальцем.
    if (prefs.voiceOver) {
        Volume(prefs.volume) { volume -> engine.changePrefs { it.copy(volume = volume) } }
    } else {
        Line(tr("Громкость")) { Text(tr("Без оригинала"), width, color = Bitrix.tokens.muted) }
    }
    Line(tr("Голоса")) {
        if (isLivelySupported(prefs.to)) {
            Choice(listOf(tr("Обычные"), tr("Живые")), if (prefs.lively) 1 else 0, { choice -> engine.changePrefs { it.copy(lively = choice == 1) } }, tr("Голоса"), width)
        } else {
            Text(tr("Только обычные"), width, color = Bitrix.tokens.muted)
        }
    }
    Line(tr("Субтитры")) { Switch(prefs.subtitles, { on -> engine.changePrefs { it.copy(subtitles = on) } }, tr("Субтитры")) }
    Line(tr("Хостинг"), tr(state.hosting.term)) {
        val all = state.hostings
        Dropdown(all.map(Hosting::title), all.indexOf(state.hosting), { index -> engine.changePrefs { it.copy(hosting = all[index].id) } }, tr("Хостинг"), width)
    }
}

@Composable
private fun Languages(all: List<Pair<String, String>>, code: String, label: String, modifier: Modifier, onPick: (String) -> Unit) =
    Dropdown(all.map { tr(it.second) }, all.indexOfFirst { it.first == code }.coerceAtLeast(0), { onPick(all[it].first) }, label, modifier)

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
private fun Volume(value: Float, onChange: (Float) -> Unit) =
    Row(Modifier.fillMaxWidth().height(ROW), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
        Text(tr("Громкость"), Modifier.width(NAMES), weight = FontWeight.Medium)
        // Дорожка начинается с отступа под ручку, сдвиг ставит её вровень с соседними строками.
        Slider(value, onChange, tr("Громкость оригинала"), Modifier.weight(1f).offset(x = (-12).dp), step = 0.01f)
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
        return Button(tr("Войти в Яндекс для живых голосов"), { engine.open(Page.Settings) }, modifier, Kind.Main)
    }
    val chosen = isLink(engine.link.text) || state.chosen.isNotEmpty()
    val ready = chosen && state.prefs.from != state.prefs.to && state.import !is Import.Loading
    Button(tr("Перевести"), {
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
    return Source.File(file.toString(), describe(context, file).first)
}

private fun String.shorten(limit: Int) = if (length <= limit) this else take(limit).trimEnd() + "…"
