package app.overdub

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.overdub.engine.Engine
import app.overdub.engine.Update
import app.overdub.engine.Follow
import app.overdub.engine.Import
import app.overdub.engine.Item
import app.overdub.engine.Page
import app.overdub.engine.Progress
import app.overdub.engine.Saving
import app.overdub.engine.SignIn
import app.overdub.engine.State
import app.overdub.engine.Status
import app.overdub.engine.Tab
import app.overdub.engine.Watching
import app.overdub.storage.Entry
import app.overdub.storage.Place
import app.overdub.storage.Prefs
import app.overdub.storage.ProxyMode
import app.overdub.storage.Source
import app.overdub.translation.HOSTINGS
import app.overdub.translation.Login
import app.overdub.translation.Param
import app.overdub.ui.MainScreen
import app.overdub.words.Lang
import app.overdub.words.tr
import app.overdub.youtube.PlaylistLink
import bitrix.ui.BitrixTheme
import bitrix.ui.Motion
import java.io.File
import java.net.ServerSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Рисует экраны на компьютере, без телефона. Картинки лежат в `app/build/screens`. Высота уже без строки состояния и кнопок навигации. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "ru-w393dp-h775dp-xhdpi", application = android.app.Application::class)
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val engine by lazy { Engine(RuntimeEnvironment.getApplication()) }
    private val options = Prefs().options

    private fun done(id: Long, title: String, position: Double = 0.0) = Item(
        id, Source.Link("https://youtu.be/$id"), status = Status.Done, options = options, place = Place(1, id.toInt()),
        entry = Entry(id, Source.Link("https://youtu.be/$id"), title, options, 1_767_000_000_000 - id * 3_600_000, null, position = position),
    )

    private val items = listOf(
        done(1, "Tears of Steel - Blender VFX Open Movie", position = 90.0),
        done(2, "Sintel - Open Movie by Blender Foundation").let { it.copy(hasFile = true, entry = it.entry!!.copy(saved = "content://saved")) },
        done(3, "Big Buck Bunny").copy(saving = Saving.Running(Progress("Скачиваю ролик", 0.42f))),
        Item(4, Source.Link("https://youtu.be/4"), "Cosmos Laundromat", Status.Running(Progress("Яндекс переводит, осталось около 2 мин")), options = options, place = Place(1, 4)),
        Item(5, Source.File("content://5", "Лекция 5.mp4"), status = Status.Failed("Нет связи с интернетом"), options = options, place = Place(1, 5)),
    )

    private fun draw(name: String, change: (State) -> State) {
        engine.change(change)
        compose.setContent { BitrixTheme(motion = Motion.Off) { Box(Modifier.testTag("screen")) { MainScreen(engine) } } }
        save(name, compose.onNodeWithTag("screen"))
    }

    private fun save(name: String, node: SemanticsNodeInteraction) {
        val image = node.captureToImage().asAndroidBitmap()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun translate() = draw("translate") { it }

    @Test
    @Config(qualifiers = "ru-w360dp-h704dp-xhdpi")
    fun narrow() = draw("narrow") { it.copy(prefs = it.prefs.copy(hosting = "Lain")) }

    @Test
    fun chosen() {
        engine.link.setTextAndPlaceCursorAtEnd("https://youtu.be/R6MlUcmOul8")
        draw("chosen") { state -> state.copy(items = listOf("Первый ролик с довольно длинным названием", "Второй").mapIndexed { index, title -> Item(index.toLong(), Source.Link("$index"), title) }) }
    }

    @Test
    fun playlist() = draw("playlist") { it.copy(import = Import.Ask("", PlaylistLink("", true)), prefs = it.prefs.copy(to = "en", voiceOver = false)) }

    @Test
    fun queue() = draw("queue") { it.copy(items = items, tab = Tab.Queue) }

    @Test
    fun history() = draw("history") { it.copy(items = items, tab = Tab.History) }

    @Test
    fun settings() = draw("settings") { it.copy(page = Page.Settings, signIn = SignIn(Login()), prefs = it.prefs.copy(proxy = ProxyMode.Custom)) }

    @Test
    fun `settings fit the screen`() = settingsFit("usual")

    @Test
    @Config(qualifiers = "ru-w360dp-h704dp-xhdpi")
    fun `settings fit a narrow screen`() = settingsFit("usual narrow")

    private fun settingsFit(name: String) {
        draw(name) { it.copy(page = Page.Settings) }
        val range = compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, range.maxValue())
    }

    @Test
    fun `language changes at once`() {
        draw("usual") { it.copy(page = Page.Settings) }
        compose.onNodeWithContentDescription("Язык").performClick()
        compose.onNodeWithText("English").performClick()
        compose.onNodeWithText("Settings").assertExists()
        save("usual en", compose.onNodeWithTag("screen"))
        val range = compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, range.maxValue())
        val screens = listOf<Pair<String, (State) -> State>>(
            "translate" to { it.copy(page = null) },
            "queue" to { it.copy(items = items, tab = Tab.Queue) },
            "history" to { it.copy(tab = Tab.History) },
            "player" to { it.copy(watching = Watching(3, "Big Buck Bunny", follow = Follow.Soon(4, "Cosmos Laundromat", 4))) },
            "hosting" to { it.copy(watching = null, page = Page.Hosting, editing = HOSTINGS.first()) },
        )
        for ((name, change) in screens) {
            engine.change(change)
            save("$name en", compose.onNodeWithTag("screen"))
        }
    }

    @Test
    @Config(qualifiers = "de-w393dp-h775dp-xhdpi")
    fun `other phones start in English`() {
        draw("translate de") { it }
        compose.onNodeWithText("Translate").assertExists()
        assertEquals("en", engine.state.value.prefs.to)
    }

    @Test
    fun `hosting is made from a command and edited by fields`() {
        draw("hostings") { it.copy(page = Page.Settings, update = Update.Found("0.3.0")) }
        compose.onNodeWithText("Хостинг").performClick()
        save("hostings", compose.onNodeWithTag("screen"))
        compose.onNodeWithText("Добавить").performClick()
        compose.onNodeWithText("Как это?").performClick()
        save("hosting help", compose.onNode(isDialog()))
        compose.onNodeWithText("Понятно").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithContentDescription("curl", substring = true).performTextInput("curl -H 'Authorization: Bearer abc' -F time=1h -F 'files[]=@cat.png' https://files.example.com/upload")
        save("hosting curl", compose.onNodeWithTag("screen"))
        compose.onNodeWithText("Конструктор").performClick()
        save("hosting form", compose.onNodeWithTag("screen"))
        compose.onNodeWithContentDescription("Использовать по умолчанию").performClick()
        compose.onNodeWithText("Сохранить").performClick()
        val own = engine.state.value.hosting
        assertEquals(listOf("files.example.com", "https://files.example.com/upload", "files[]"), listOf(own.title, own.address, own.file))
        assertEquals(listOf(Param("time", "1h")) to listOf(Param("Authorization", "Bearer abc")), own.fields to own.headers)
        save("hosting added", compose.onNodeWithTag("screen"))
    }

    @Test
    fun player() = draw("player") { it.copy(items = items, watching = Watching(3, "Big Buck Bunny", follow = Follow.Soon(4, "Cosmos Laundromat", 4))) }

    /** Размеры без строки состояния и кнопок навигации: телефон 393 на 851 и 360 на 780. */
    @Test
    fun `translation fits the screen`() {
        var size by mutableStateOf(DpSize.Zero)
        compose.setContent { BitrixTheme(motion = Motion.Off) { Box(Modifier.requiredSize(size)) { MainScreen(engine) } } }
        val items = List(2) { Item(it.toLong(), Source.Link("$it"), "Ролик с довольно длинным названием") }
        val states = listOf<(State) -> State>(
            { it },
            { it.copy(items = items) },
            { it.copy(items = items, import = Import.Done("Плейлист «Official Blender Open Movies»: добавлено роликов 17")) },
            { it.copy(items = emptyList(), import = Import.Ask("", PlaylistLink("", true))) },
        )
        for (language in Lang.entries) for (screen in listOf(DpSize(393.dp, 775.dp), DpSize(360.dp, 704.dp))) for ((index, change) in states.withIndex()) {
            engine.changePrefs { it.copy(lang = language) }
            size = screen
            engine.change(change)
            val scroll = compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(tr("Субтитры")))).fetchSemanticsNode()
            assertEquals("$language, $screen, состояние $index", 0f, scroll.config[SemanticsProperties.VerticalScrollAxisRange].maxValue())
            val gap = compose.onNodeWithText(tr("Перевести")).getBoundsInRoot().top - compose.onNodeWithContentDescription(tr("Хостинг")).getBoundsInRoot().bottom
            assertTrue("$language, $screen, состояние $index: над кнопкой пусто $gap", gap < 30.dp)
        }
    }

    /** Отмена обрывает запрос, и ошибка сети при этом ничего не значит. */
    @Test
    fun `stopped translation goes back to the queue`() = ServerSocket(0).use { silent ->
        engine.useProxy("127.0.0.1:${silent.localPort}", check = false)
        engine.changePrefs { it.copy(proxy = ProxyMode.Custom) }
        engine.link.setTextAndPlaceCursorAtEnd("https://youtu.be/R6MlUcmOul8")
        engine.translate()
        silent.accept().use {
            assertTrue(engine.isBusy)
            engine.pause()
        }
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            !engine.isBusy
        }
        assertEquals(Status.Queued, engine.state.value.queue.single().status)
    }

    @Test
    fun `everything chosen goes to the queue once`() {
        engine.pause()
        engine.addFiles(listOf(Source.File("content://1", "Лекция.mp4"), Source.File("content://1", "Лекция.mp4"), Source.File("content://2", "Песня.mp3")))
        compose.setContent { BitrixTheme(motion = Motion.Off) { MainScreen(engine) } }
        // Без входа живые голоса не начнутся, поэтому ничего настоящего не запустится.
        engine.changePrefs { it.copy(lively = true) }
        compose.onNodeWithText("Войти в Яндекс для живых голосов").performClick()
        assertEquals(Page.Settings, engine.state.value.page)
        engine.open(null)
        engine.translate()
        compose.onNodeWithText("Готово 0 из 2").assertExists()
        assertEquals(listOf(0, 1), engine.state.value.queue.map { it.place?.index })
        assertEquals(2, engine.state.value.saved().orders.size)
    }
}
