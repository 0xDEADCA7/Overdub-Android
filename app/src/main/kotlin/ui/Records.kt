package app.overdub.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.engine.Engine
import app.overdub.engine.Item
import app.overdub.engine.Progress
import app.overdub.engine.Saving
import app.overdub.engine.State
import app.overdub.engine.Status
import app.overdub.engine.Tab
import app.overdub.storage.Entry
import app.overdub.storage.Source
import app.overdub.translation.TARGET_LANGUAGES
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Edge
import bitrix.ui.EmptyState
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.Kind
import bitrix.ui.Search
import bitrix.ui.Text
import bitrix.ui.TileProgress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Предупреждение: всё получилось, но не совсем так. */
private val Warn = Color(0xFFF0C36E)

@Composable
fun ChosenPage(engine: Engine, state: State) = Records {
    item { Summary(tr("Выбрано: {}", state.chosen.size)) { Small(tr("Убрать все")) { engine.hideAll(Tab.Translate) } } }
    cards(state.chosen, Tab.Translate, engine, state)
}

@Composable
fun QueueTab(engine: Engine, state: State) {
    val queue = state.queue
    if (queue.isEmpty()) return Empty(tr("Очередь пуста"), tr("Здесь появится то, что ты отправишь на перевод."), Icon.Plus)
    val failed = queue.count(Item::hasFailed)
    val pending = queue.any(Item::isPending)
    Records {
        problem(state)
        item {
            Summary(tr("Готово {} из {}", queue.count { it.entry != null }, queue.size) + if (failed > 0) tr(", с ошибкой {}", failed) else "") {
                if (pending && !state.paused) {
                    Small(tr("Остановить"), onClick = engine::pause)
                } else {
                    if (pending) Small(tr("Продолжить"), Kind.Main, engine::proceed)
                    Small(tr("Убрать все")) { engine.hideAll(Tab.Queue) }
                }
            }
        }
        cards(queue, Tab.Queue, engine, state)
    }
}

@Composable
fun HistoryTab(engine: Engine, state: State) {
    val history = state.history
    val search = rememberTextFieldState()
    var asking by remember { mutableStateOf(false) }
    if (history.isEmpty()) return Empty(tr("История пуста"), tr("Здесь появятся переведённые ролики и файлы."), Icon.Folder)
    val query = search.text.toString()
    val found = if (query.isBlank()) history else history.filter { it.entry!!.matches(query) }
    Records {
        problem(state)
        item { Search(search, tr("Найти в истории"), tr("Очистить поиск")) }
        if (found.isEmpty()) item { EmptyState(tr("Ничего не нашлось"), tr("Поиск идёт по названиям и ссылкам.")) }
        cards(found, Tab.History, engine, state)
        // Кнопка убирает всю историю, а рядом с найденным это непонятно.
        if (query.isBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (asking) {
                        Text(tr("Убрать все записи? Скачанные ролики останутся."), size = 14.sp, color = Bitrix.tokens.muted, lines = 2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Small(tr("Очистить"), Kind.Main) {
                                asking = false
                                engine.forget(history.map(Item::id))
                            }
                            Small(tr("Отмена")) { asking = false }
                        }
                    } else {
                        Small(tr("Очистить историю")) { asking = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun Records(content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Edge, 0.dp, Edge, Edge), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

private fun LazyListScope.problem(state: State) {
    state.diskError?.let { item { Text(it, size = 14.sp, color = Bitrix.tokens.error, lines = 4) } }
}

private fun LazyListScope.cards(all: List<Item>, tab: Tab, engine: Engine, state: State) =
    items(all, key = Item::id) { ItemCard(it, tab, engine, state) }

@Composable
private fun Empty(title: String, detail: String, icon: Icon) =
    Box(Modifier.fillMaxSize().padding(Edge), Alignment.Center) { EmptyState(title, detail, icon = icon) }

@Composable
private fun Summary(words: String, buttons: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(words, Modifier.weight(1f), weight = FontWeight.Medium, color = Bitrix.tokens.muted, lines = 2)
    buttons()
}

@Composable
internal fun Small(text: String, kind: Kind = Kind.Alt, onClick: () -> Unit) = Button(text, onClick, kind = kind, height = 40.dp)

/** Карточка записи, одна и та же на всех вкладках. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemCard(item: Item, tab: Tab, engine: Engine, state: State) = Card {
    val t = Bitrix.tokens
    val entry = item.entry
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(end = 36.dp), Arrangement.spacedBy(6.dp)) {
            Text(item.name, size = 16.sp, weight = FontWeight.SemiBold, lines = 2)
            if (tab == Tab.History && entry != null) Text(details(entry), size = 14.sp, color = t.muted, lines = 2)
        }
        if (!item.renewing) {
            // Крестик выше строки названия и не должен её раздвигать.
            Box(Modifier.matchParentSize().offset(x = 12.dp, y = (-10).dp).wrapContentSize(Alignment.TopEnd, unbounded = true)) {
                IconButton(Icon.Close, tr("Убрать"), { if (tab == Tab.History) engine.forget(listOf(item.id)) else engine.hide(item.id) })
            }
        }
    }
    ItemStatus(item, tab, state)
    if (entry == null && !item.hasFailed) return@Card
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        when {
            item.renewing -> Small(tr("Остановить")) { engine.stop(item.id) }
            entry == null -> Small(tr("Повторить")) { engine.retry(item.id) }
            else -> {
                Small(if (entry.position > 0) tr("Досмотреть") else tr("Смотреть"), Kind.Main) { engine.watch(item.id) }
                FileButtons(item, engine)
            }
        }
    }
}

/** Кнопки готового ролика: одни и те же в карточках и в плеере. */
@Composable
internal fun FileButtons(item: Item, engine: Engine) {
    val context = LocalContext.current
    val file = item.entry?.saved
    when {
        item.renewing -> Unit
        item.saving is Saving.Running -> Small(tr("Отменить")) { engine.stop(item.id) }
        item.hasFile && file != null -> {
            Small(tr("Открыть")) { show(context, file, Intent.ACTION_VIEW) }
            Small(tr("Поделиться")) { show(context, file, Intent.ACTION_SEND) }
        }
        else -> Small(tr("Скачать")) { engine.save(item.id) }
    }
}

@Composable
private fun ItemStatus(item: Item, tab: Tab, state: State) {
    val t = Bitrix.tokens
    when (val status = item.status) {
        Status.Queued -> when {
            tab == Tab.Translate -> Unit
            item.lacksLogin(state.account) -> Note(tr("Ждёт входа в Яндекс: войди в аккаунт в настройках"), Warn)
            else -> Note(tr("В очереди"), t.muted)
        }
        is Status.Running -> Running(status.progress)
        Status.Done -> if (tab == Tab.Queue) Note(tr("Готово, можно смотреть"), t.muted)
        is Status.Failed -> Note(status.error, t.error)
    }
    when (val saving = item.saving) {
        Saving.No -> Unit
        is Saving.Running -> Running(saving.progress)
        is Saving.Failed -> Note(tr("Не скачалось: {}", saving.error), t.error)
    }
    if (item.hasFile) Note(tr("Сохранено на телефоне"), t.muted)
    item.warning?.let { Note(it, Warn) }
}

@Composable
private fun Running(progress: Progress) {
    Note(progress.words, Bitrix.tokens.ink)
    TileProgress(progress.part, progress.words)
}

@Composable
private fun Note(words: String, color: Color) = Text(words, size = 14.sp, color = color, lines = 5)

/** Подпись записи в истории: когда, откуда и как переведено. */
private fun details(entry: Entry): String = listOfNotNull(
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").format(Instant.ofEpochMilli(entry.finished).atZone(ZoneId.systemDefault())),
    if (entry.source is Source.Link) "YouTube" else tr("файл"),
    TARGET_LANGUAGES.find { it.first == entry.options.to }?.let { tr(it.second) },
    tr("живые голоса").takeIf { entry.options.lively },
).joinToString(" · ")

private fun show(context: Context, file: String, action: String) {
    val address = Uri.parse(file)
    val type = context.contentResolver.getType(address)
    val intent = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (action == Intent.ACTION_SEND) intent.setType(type).putExtra(Intent.EXTRA_STREAM, address) else intent.setDataAndType(address, type)
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        // Открыть нечем, и система уже сказала об этом сама.
    }
}
