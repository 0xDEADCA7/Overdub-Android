package app.overdub.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.R
import app.overdub.State
import app.overdub.translation.Stage
import app.overdub.youtube.isVideoLink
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
import bitrix.ui.Spinner
import bitrix.ui.Text
import kotlinx.coroutines.launch

@Composable
fun LinkScreen(state: State, field: TextFieldState, onTranslate: () -> Unit, onCancel: () -> Unit) {
    val t = Bitrix.tokens
    val focus = LocalFocusManager.current
    val link = field.text.trim().toString()
    val ready = isVideoLink(link)
    fun start() {
        focus.clearFocus()
        onTranslate()
    }
    Column(
        Modifier.fillMaxSize().background(t.background).systemBarsPadding().imePadding().padding(Edge),
        Arrangement.spacedBy(Gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(32.dp))
            Text("Overdub", size = 20.sp, weight = FontWeight.SemiBold)
        }
        Spacer(Modifier.weight(1f))
        Text("Ролик с YouTube на русском", size = 28.sp, weight = FontWeight.SemiBold, lines = 3)
        Text("Вставь ссылку или нажми «Поделиться» в YouTube и выбери Overdub.", Modifier.padding(bottom = 4.dp), color = t.muted, lines = 4)
        val stage = state.stage
        if (stage == null) {
            LinkField(field) { if (ready) start() }
            // Ошибка относится к прошлой ссылке, у новой её ещё нет.
            state.error?.takeIf { link == state.link }?.let { Text(it, size = 14.sp, color = t.error, lines = 5) }
            Button("Перевести", ::start, Modifier.fillMaxWidth(), if (ready) Kind.Main else Kind.Off)
        } else {
            Card {
                Text(state.title ?: state.link, weight = FontWeight.Medium, lines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(t.gap), verticalAlignment = Alignment.CenterVertically) {
                    Spinner("Перевод идёт", size = 20.dp)
                    Text(describe(stage), size = 14.sp, color = t.muted, lines = 2)
                }
            }
            Button("Отменить", onCancel, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun LinkField(field: TextFieldState, onDone: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    // Главное поле экрана крупнее обычного.
    BitrixTheme(Bitrix.tokens.copy(height = 44.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Bitrix.tokens.gap), verticalAlignment = Alignment.CenterVertically) {
            Field(
                field,
                "Ссылка на ролик",
                Modifier.weight(1f),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onDone = { onDone() },
            )
            if (field.text.isEmpty()) {
                Button("Вставить", height = 44.dp, onClick = {
                    scope.launch {
                        val clip = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                        clip?.getItemAt(0)?.text?.let { field.setTextAndPlaceCursorAtEnd(it.trim().toString()) }
                    }
                })
            } else {
                IconButton(Icon.Close, "Стереть", field::clearText, size = 44.dp, filled = true)
            }
        }
    }
}

private fun describe(stage: Stage): String = when (stage) {
    Stage.Opening -> "Открываю ролик"
    Stage.Downloading -> "Яндекс не берёт ссылку, достаю звук"
    Stage.Uploading -> "Загружаю звук на хостинг"
    is Stage.Translating -> {
        val seconds = stage.seconds
        when {
            seconds == null -> "Яндекс переводит"
            seconds < 60 -> "Яндекс переводит, осталось около $seconds с"
            else -> "Яндекс переводит, осталось около ${(seconds + 59) / 60} мин"
        }
    }
}
