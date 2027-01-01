package app.overdub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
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

/** Объясняет, зачем нужен свой хостинг и как записать его адрес, см. [app.overdub.translation.OwnHosting]. */
@Composable
internal fun HostingHelp(onClose: () -> Unit) {
    // У окна своя плотность, без масштаба главного экрана.
    val density = LocalDensity.current
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            Card(Modifier.padding(Edge)) {
                Text("Свой хостинг", Modifier.semantics { heading() }, 20.sp, FontWeight.SemiBold)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                    Part("Зачем он", "Яндекс берёт ролик по ссылке, а не файлом. Поэтому звук с телефона сначала загружается на хостинг. Открыть его там сможет любой, у кого есть ссылка.")
                    Part("Какой подойдёт", "Тот, что принимает файлы через API и отвечает прямой ссылкой на сам файл, а не на страницу со скачиванием.")
                    Part("Что написать", "Всё одной строкой, через пробел. Эти данные есть в описании API на сайте хостинга.\n1. Адрес загрузки с https\n2. Поля формы, если нужны: имя=значение\n3. Имя поля для файла, если это не file")
                    Part("Пример", "https://litterbox.catbox.moe/resources/internals/api.php reqtype=fileupload time=1h fileToUpload")
                    Text("Здесь time=1h значит, что файл удалится через час. Кнопка «Проверить» отправит маленький пробный файл.", size = 14.sp, color = Bitrix.tokens.muted, lines = 5)
                }
                Button("Понятно", onClose, Modifier.padding(top = 8.dp).fillMaxWidth(), Kind.Main, 48.dp)
            }
        }
    }
}

@Composable
private fun Part(title: String, words: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, weight = FontWeight.Medium)
    // Пример длинный, его проще скопировать, чем набрать.
    SelectionContainer { Text(words, size = 14.sp, color = Bitrix.tokens.muted, lines = 10) }
}
