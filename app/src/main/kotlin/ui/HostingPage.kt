package app.overdub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.engine.Check
import app.overdub.engine.Engine
import app.overdub.engine.State
import app.overdub.translation.COOKIE
import app.overdub.translation.Hosting
import app.overdub.translation.KEY
import app.overdub.translation.Param
import app.overdub.translation.parseCurl
import app.overdub.translation.toCurl
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.BitrixTheme
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Edge
import bitrix.ui.Field
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.Kind
import bitrix.ui.Setting
import bitrix.ui.Switch
import bitrix.ui.Tab
import bitrix.ui.Tabs
import bitrix.ui.Text

/** Правит один хостинг: командой curl или по полям. Это две записи одного и того же, между ними можно переключаться. */
@Composable
internal fun HostingPage(engine: Engine, state: State, origin: Hosting) {
    val draft = remember { Draft(origin) }
    val isNew = state.hostings.none { it.id == origin.id }
    var isMain by remember { mutableStateOf(origin.id == state.hosting.id) }
    val hosting = draft.read()
    Column(Modifier.fillMaxSize().padding(Edge, 0.dp, Edge, 8.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            Card(rows = true) {
                Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) { Line(tr("Название"), draft.title, hosting?.host?.ifEmpty { null } ?: tr("Мой хостинг")) }
                Setting(tr("По умолчанию")) { Switch(isMain, { isMain = it }, tr("Использовать по умолчанию")) }
            }
            Tabs(listOf(Tab(tr("Готовый curl")), Tab(tr("Конструктор"))), draft.tab, draft::show)
            Card { if (draft.tab == CURL) Command(draft) else Form(draft) }
            if (!isNew && state.hostings.size > 1) Remove { engine.removeHosting(origin.id) }
        }
        Status(hosting, draft, state)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val check = state.hostingCheck
            val isBusy = check?.hosting == hosting && check?.result == Check.Running
            Button(tr("Проверить"), { hosting?.let(engine::checkHosting) }, Modifier.weight(1f), if (hosting == null || isBusy) Kind.Off else Kind.Alt)
            Button(tr("Сохранить"), { hosting?.let { engine.saveHosting(it, isMain) } }, Modifier.weight(1f), if (hosting == null) Kind.Off else Kind.Main)
        }
    }
}

@Composable
private fun Command(draft: Draft) {
    var help by remember { mutableStateOf(false) }
    Field(draft.curl, "curl -F \"file=@file.mp4\" https://…", keyboard = PLAIN, lines = 6)
    Row { Small(tr("Как это?")) { help = true } }
    if (help) HostingHelp { help = false }
}

@Composable
private fun Form(draft: Draft) {
    Line(tr("Адрес"), draft.address, "https://…", KeyboardType.Uri)
    Line(tr("Поле файла"), draft.file, "file")
    Line(tr("Ключ"), draft.key, "Bearer …")
    Line(tr("Куки"), draft.cookie, tr("имя=значение; …"))
    Params(tr("Параметры"), draft.fields)
    Params(tr("Заголовки"), draft.headers)
}

/** Подпись слева, поле справа. */
@Composable
private fun Line(title: String, text: TextFieldState, hint: String, type: KeyboardType = KeyboardType.Text) =
    Row(horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.width(92.dp), weight = FontWeight.Medium)
        Input(text, hint, Modifier.weight(1f), type)
    }

@Composable
private fun Input(text: TextFieldState, hint: String, modifier: Modifier, type: KeyboardType = KeyboardType.Text) =
    BitrixTheme(Bitrix.tokens.copy(height = 42.dp)) { Field(text, hint, modifier, keyboard = PLAIN.copy(keyboardType = type)) }

@Composable
private fun Params(title: String, rows: MutableList<Pair<TextFieldState, TextFieldState>>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), weight = FontWeight.Medium)
        IconButton(Icon.Plus, tr("Добавить: {}", title), { rows += TextFieldState() to TextFieldState() }, filled = true)
    }
    for (row in rows) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Input(row.first, tr("имя"), Modifier.weight(1f))
            Input(row.second, tr("значение"), Modifier.weight(1f))
            IconButton(Icon.Close, tr("Убрать"), { rows -= row })
        }
    }
}

/** Вместе с хостингом пропадёт и ключ, поэтому переспрашивает. */
@Composable
private fun Remove(onRemove: () -> Unit) {
    var isSure by remember { mutableStateOf(false) }
    Row { Small(if (isSure) tr("Точно удалить") else tr("Удалить хостинг")) { if (isSure) onRemove() else isSure = true } }
}

@Composable
private fun Status(hosting: Hosting?, draft: Draft, state: State) {
    val t = Bitrix.tokens
    val result = state.hostingCheck?.takeIf { it.hosting == hosting }?.result
    val (words, color) = when {
        hosting == null && draft.isEmpty -> return
        hosting == null && draft.tab == CURL -> tr("Это не похоже на команду загрузки файла. Нажми «Как это?», там написано, где её взять") to t.muted
        hosting == null -> tr("Нужен адрес, который начинается с https://") to t.muted
        result == Check.Running -> tr("Отправляю пробный файл") to t.muted
        result == Check.Done -> tr("Работает") to t.ink
        result is Check.Failed -> result.error to t.error
        else -> return
    }
    Text(words, size = 14.sp, color = color, lines = 4)
}

/** Хостинг, пока его правят. */
private class Draft(private val origin: Hosting) {
    val title = TextFieldState(origin.title)
    val curl = TextFieldState(if (origin.isReady) origin.toCurl() else "")
    val address = TextFieldState()
    val file = TextFieldState()
    val key = TextFieldState()
    val cookie = TextFieldState()
    val fields = mutableStateListOf<Pair<TextFieldState, TextFieldState>>()
    val headers = mutableStateListOf<Pair<TextFieldState, TextFieldState>>()
    var tab by mutableIntStateOf(if (origin.isReady) FORM else CURL)
        private set

    val isEmpty get() = (if (tab == CURL) curl else address).text.isBlank()

    init {
        fill(origin)
    }

    /** Переключает запись и переносит в неё то, что уже введено в другой. */
    fun show(next: Int) {
        val hosting = read()
        if (next != tab && hosting != null) if (next == CURL) curl.setTextAndPlaceCursorAtEnd(hosting.toCurl()) else fill(hosting)
        tab = next
    }

    /** Пусто, если отправить файл по этим данным нельзя. */
    fun read(): Hosting? {
        val request = if (tab == CURL) parseCurl(curl.text.toString()) else collect().takeIf(Hosting::isReady)
        if (request == null) return null
        // Срок и предел известны только для запроса, с которым приложение ставится: срок часто задают параметром.
        val isSame = request.address == origin.address && request.fields == origin.fields
        return request.copy(
            id = origin.id, title = title.trimmed().ifEmpty { request.host },
            term = if (isSame) origin.term else "", limit = if (isSame) origin.limit else Long.MAX_VALUE,
        )
    }

    private fun collect() = Hosting(
        "", "", address.trimmed(), file.trimmed().ifEmpty { "file" }, fields.read(),
        listOf(Param(KEY, key.trimmed()), Param(COOKIE, cookie.trimmed())).filter { it.value.isNotEmpty() } + headers.read(),
    )

    private fun fill(hosting: Hosting) {
        val (special, other) = hosting.headers.partition { it.name.equals(KEY, true) || it.name.equals(COOKIE, true) }
        address.setTextAndPlaceCursorAtEnd(hosting.address)
        file.setTextAndPlaceCursorAtEnd(hosting.file)
        key.setTextAndPlaceCursorAtEnd(special.find { it.name.equals(KEY, true) }?.value.orEmpty())
        cookie.setTextAndPlaceCursorAtEnd(special.find { it.name.equals(COOKIE, true) }?.value.orEmpty())
        for ((rows, params) in listOf(fields to hosting.fields, headers to other)) {
            rows.clear()
            rows += params.map { TextFieldState(it.name) to TextFieldState(it.value) }
        }
    }
}

private fun TextFieldState.trimmed() = text.trim().toString()

private fun List<Pair<TextFieldState, TextFieldState>>.read() = map { Param(it.first.trimmed(), it.second.trimmed()) }.filter { it.name.isNotEmpty() }

private val PLAIN = KeyboardOptions(autoCorrectEnabled = false)
private const val CURL = 0
private const val FORM = 1
