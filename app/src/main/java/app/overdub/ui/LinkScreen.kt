package app.overdub.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.overdub.R
import app.overdub.State
import app.overdub.translation.Stage
import app.overdub.youtube.isVideoLink
import kotlinx.coroutines.launch

@Composable
fun LinkScreen(state: State, onEdit: (String) -> Unit, onTranslate: () -> Unit, onCancel: () -> Unit) {
    val focus = LocalFocusManager.current
    val ready = isVideoLink(state.link)
    fun start() {
        focus.clearFocus()
        onTranslate()
    }
    Column(
        Modifier.fillMaxSize().background(Look.background).systemBarsPadding().imePadding().padding(20.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(32.dp))
            Label("Overdub", Look.text(20, FontWeight.SemiBold))
        }
        Spacer(Modifier.weight(1f))
        Label("Ролик с YouTube на русском", Look.text(28, FontWeight.SemiBold))
        Label("Вставь ссылку или нажми «Поделиться» в YouTube и выбери Overdub.", Look.text(16, color = Look.muted))
        Spacer(Modifier.size(4.dp))
        val stage = state.stage
        if (stage == null) {
            LinkField(state.link, onEdit) { if (ready) start() }
            state.error?.let { Label(it, Look.text(15, color = Look.error), lines = 5) }
            Button("Перевести", Modifier.fillMaxWidth(), main = true, enabled = ready, onClick = ::start)
        } else {
            Column(
                Modifier.fillMaxWidth().background(Look.surface, RoundedCornerShape(24.dp)).padding(20.dp),
                Arrangement.spacedBy(6.dp),
            ) {
                Label(state.title ?: state.link, Look.text(17, FontWeight.SemiBold), lines = 2)
                Label(describe(stage), Look.text(15, color = Look.muted))
            }
            Button("Отменить", Modifier.fillMaxWidth(), onClick = onCancel)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun LinkField(link: String, onEdit: (String) -> Unit, onDone: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).background(Look.surface, RoundedCornerShape(20.dp)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            link,
            onEdit,
            Modifier.weight(1f).padding(horizontal = 16.dp),
            textStyle = Look.text(16),
            singleLine = true,
            cursorBrush = SolidColor(Look.ink),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions { onDone() },
            decorationBox = { field ->
                Box {
                    if (link.isEmpty()) Label("Ссылка на ролик", Look.text(16, color = Look.muted), lines = 1)
                    field()
                }
            },
        )
        if (link.isEmpty()) {
            Button("Вставить") {
                scope.launch {
                    val clip = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                    clip?.getItemAt(0)?.text?.let { onEdit(it.toString().trim()) }
                }
            }
        } else {
            Button("Стереть") { onEdit("") }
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
