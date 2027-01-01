package app.overdub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.overdub.R
import app.overdub.engine.Engine
import app.overdub.engine.Page
import app.overdub.engine.State
import app.overdub.engine.Tab
import app.overdub.words.tr
import bitrix.ui.Bitrix
import bitrix.ui.Edge
import bitrix.ui.Gap
import bitrix.ui.Icon
import bitrix.ui.IconButton
import bitrix.ui.TabVariant
import bitrix.ui.Tabs
import bitrix.ui.Text
import bitrix.ui.ToastStack

/** Экраны рассчитаны на эту ширину. На более узких телефонах всё пропорционально мельче. */
private val WIDTH = 393.dp

@Composable
fun MainScreen(engine: Engine) = BoxWithConstraints {
    val density = LocalDensity.current
    val scale = (maxWidth / WIDTH).coerceIn(0.85f, 1f)
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
        val state by engine.state.collectAsStateWithLifecycle()
        // Надписи не знают о смене языка, поэтому после неё экран строится заново.
        key(state.prefs.lang) { Screen(engine, state) }
    }
}

@Composable
private fun Screen(engine: Engine, state: State) {
    val watching = state.watching
    BackHandler(watching != null || state.page != null || state.tab != Tab.Translate) {
        when {
            watching != null -> engine.cinema.close()
            state.page != null -> engine.open(state.page.parent)
            else -> engine.open(Tab.Translate)
        }
    }
    Box(Modifier.fillMaxSize().background(Bitrix.tokens.background)) {
        if (watching != null) {
            PlayerScreen(engine, state, watching)
        } else {
            // Поле ссылки стоит вверху. Клавиатура его не закрывает, и сжимать ради неё весь перевод незачем.
            val typing = if (state.page == null && state.tab == Tab.Translate) Modifier else Modifier.imePadding()
            Column(Modifier.systemBarsPadding().then(typing).widthIn(max = 640.dp).align(Alignment.TopCenter)) {
                Header(state, engine)
                Box(Modifier.weight(1f)) {
                    when (state.page) {
                        Page.Settings -> SettingsPage(engine, state)
                        Page.Hosting -> state.editing?.let { HostingPage(engine, state, it) }
                        Page.Chosen -> ChosenPage(engine, state)
                        null -> when (state.tab) {
                            Tab.Translate -> TranslateTab(engine, state)
                            Tab.Queue -> QueueTab(engine, state)
                            Tab.History -> HistoryTab(engine, state)
                        }
                    }
                }
            }
            ToastStack(engine.toasts, Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(Edge))
        }
    }
}

/** Логотип и вкладки, а на отдельной странице «Назад» и её название. */
@Composable
private fun Header(state: State, engine: Engine) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Edge),
        Arrangement.spacedBy(Gap),
        Alignment.CenterVertically,
    ) {
        val page = state.page
        if (page != null) {
            IconButton(Icon.Back, tr("Назад"), { engine.open(page.parent) }, filled = true)
            Text(tr(page.title), weight = FontWeight.SemiBold)
        } else {
            Image(painterResource(R.drawable.logo), null, Modifier.size(32.dp))
            Tabs(Tab.entries.map { bitrix.ui.Tab(tr(it.title)) }, state.tab.ordinal, { engine.open(Tab.entries[it]) }, variant = TabVariant.Plain)
            Spacer(Modifier.weight(1f))
            // Поля кнопки не видны, и без сдвига значок стоял бы левее края карточек.
            IconButton(Icon.Settings, tr("Настройки"), { engine.open(Page.Settings) }, Modifier.offset(x = 10.dp))
        }
    }
}
