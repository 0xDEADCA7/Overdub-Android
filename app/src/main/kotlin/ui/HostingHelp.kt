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
                    Text("Сюда Overdub загрузит звук, чтобы Яндекс смог его открыть.", color = Bitrix.tokens.muted, lines = 4)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        STEPS.forEachIndexed { index, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("${index + 1}", Modifier.width(10.dp), color = Bitrix.tokens.muted)
                                Text(step, lines = 3)
                            }
                        }
                    }
                    Text("Имя файла в команде не меняй, Overdub подставит свой.", color = Bitrix.tokens.muted, lines = 3)
                    Text("Нет своего? Подойдёт litterbox.catbox.moe, он удаляет файлы через час.", color = Bitrix.tokens.muted, lines = 4)
                }
                Button("Вставить команду litterbox", { onExample(EXAMPLE) }, Modifier.padding(top = 8.dp).fillMaxWidth(), height = 48.dp)
                Button("Понятно", onClose, Modifier.fillMaxWidth(), Kind.Main, 48.dp)
            }
        }
    }
}

private val STEPS = listOf(
    "Открой сайт хостинга и найди там раздел API",
    "Скопируй команду, которая начинается с curl",
    "Вставь её в поле и нажми «Проверить»",
)

private const val EXAMPLE = "curl -F \"reqtype=fileupload\" -F \"time=1h\" -F \"fileToUpload=@file.mp4\" https://litterbox.catbox.moe/resources/internals/api.php"
