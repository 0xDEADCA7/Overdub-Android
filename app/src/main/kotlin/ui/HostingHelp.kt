package app.overdub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Edge
import bitrix.ui.Kind
import bitrix.ui.Text

/** Объясняет, где взять команду для [app.overdub.translation.parseCurl]. */
@Composable
internal fun HostingHelp(onClose: () -> Unit) {
    // У окна своя плотность, без масштаба главного экрана.
    val density = LocalDensity.current
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            Card(Modifier.padding(Edge)) {
                Text(tr("Как добавить хостинг"), Modifier.semantics { heading() }, 20.sp, FontWeight.SemiBold)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                    Part(tr("Зачем это")) {
                        Words(tr("Чтобы перевести твой файл, Яндексу нужна ссылка на него. Поэтому Overdub загружает звук на сайт для файлов, то есть на хостинг. Если стандартные не подходят, добавь свой."))
                    }
                    Part(tr("Готовой командой")) {
                        STEPS.forEachIndexed { index, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${index + 1}", Modifier.width(10.dp), color = Bitrix.tokens.muted)
                                Words(tr(step))
                            }
                        }
                    }
                    Part(tr("Если команды на сайте нет")) {
                        Words(tr("Открой «Конструктор» и перенеси в него данные со страницы «API». Часто хватает одного адреса, а ключ и куки нужны, только если сайт их требует."))
                    }
                }
                Button(tr("Понятно"), onClose, Modifier.padding(top = 8.dp).fillMaxWidth(), Kind.Main, 48.dp)
            }
        }
    }
}

@Composable
private fun Part(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, weight = FontWeight.Medium)
    content()
}

@Composable
private fun Words(text: String) = Text(text, color = Bitrix.tokens.muted, lines = 8)

private val STEPS = listOf(
    "На сайте хостинга найди страницу «API»",
    "Скопируй с неё команду загрузки файла, она начинается со слова curl",
    "Вставь команду в поле как есть и нажми «Проверить»",
)
