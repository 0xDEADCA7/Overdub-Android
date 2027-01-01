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
import bitrix.ui.Bitrix
import bitrix.ui.Button
import bitrix.ui.Card
import bitrix.ui.Edge
import bitrix.ui.Kind
import bitrix.ui.Text

/** Объясняет, что писать в поле своего хостинга, см. [app.overdub.translation.OwnHosting]. */
@Composable
internal fun HostingHelp(onExample: (String) -> Unit, onClose: () -> Unit) {
    // У окна своя плотность, без масштаба главного экрана.
    val density = LocalDensity.current
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            Card(Modifier.padding(Edge)) {
                Text("Свой хостинг", Modifier.semantics { heading() }, 20.sp, FontWeight.SemiBold)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                    Part("Зачем это") {
                        Words("Чтобы перевести твой файл, Яндексу нужна ссылка на него. Поэтому Overdub загружает звук на сайт для файлов, то есть на хостинг. Здесь можно указать свой, если не подходят те, что в списке.")
                    }
                    Part("Как подключить") {
                        STEPS.forEachIndexed { index, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${index + 1}", Modifier.width(10.dp), color = Bitrix.tokens.muted)
                                Words(step)
                            }
                        }
                    }
                    Part("Не хочешь искать?") {
                        Words("Нажми кнопку ниже, и в поле появится готовая команда для сайта litterbox. Загруженный звук он удалит через час.")
                    }
                }
                Button("Вставить готовую команду", { onExample(EXAMPLE) }, Modifier.padding(top = 8.dp).fillMaxWidth(), height = 48.dp)
                Button("Понятно", onClose, Modifier.fillMaxWidth(), Kind.Main, 48.dp)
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
    "На главном экране выбери хостинг «Свой»",
)

private const val EXAMPLE = "curl -F \"reqtype=fileupload\" -F \"time=1h\" -F \"fileToUpload=@file.mp4\" https://litterbox.catbox.moe/resources/internals/api.php"
