package app.overdub.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.engine.Engine
import app.overdub.engine.State
import app.overdub.translation.HOSTINGS
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.Setting
import bitrix.ui.Text

/** Строка «Хостинг», под которой раскрывается их список. */
@Composable
internal fun Hostings(engine: Engine, state: State) {
    // После правки хостинга возвращаются к раскрытому списку.
    var isOpen by remember { mutableStateOf(state.editing != null) }
    val turn by animateFloatAsState(if (isOpen) 90f else -90f)
    Setting(tr("Хостинг"), Modifier.clickable(null, null, role = Role.DropdownList) { isOpen = !isOpen }) {
        // Стрелка стоит под стрелками выпадающих списков.
        Row(Modifier.padding(end = 10.dp), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
            Text(state.hosting.title, color = Bitrix.tokens.muted)
            Icon(Icon.Back, Modifier.rotate(turn))
        }
    }
    AnimatedVisibility(isOpen) {
        Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            val shape = RoundedCornerShape(17.dp)
            Column(Modifier.clip(shape).background(Bitrix.tokens.surface)) {
                for (hosting in state.hostings) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(null, null, role = Role.Button) { engine.editHosting(hosting) }.padding(start = 16.dp, end = 10.dp),
                        Arrangement.spacedBy(Gap),
                        Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(hosting.title, weight = FontWeight.Medium)
                            val note = listOf(hosting.host, tr(hosting.term)).filter { it.isNotEmpty() && it != hosting.title }.joinToString(" · ")
                            if (note.isNotEmpty()) Text(note, size = 13.sp, color = Bitrix.tokens.muted)
                        }
                        if (hosting.id == state.hosting.id) Icon(Icon.Check, size = 16.dp)
                        Icon(Icon.Back, Modifier.rotate(180f), color = Bitrix.tokens.muted)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Small(tr("Добавить")) { engine.editHosting(null) }
                if (!state.hostings.containsAll(HOSTINGS)) Small(tr("Вернуть стандартные"), onClick = engine::restoreHostings)
            }
        }
    }
}
