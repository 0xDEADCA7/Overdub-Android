package app.overdub.storage

import app.overdub.translation.Hosting
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageTest {
    @get:Rule val folder = TemporaryFolder()

    private val options = Options("auto", "ru", 0.15f, Hosting.TmpFiles, subtitles = true, lively = false)
    private val entry = Entry(1, Source.Link("https://youtu.be/AbC"), "Ёлки и сосны", options, 5, Stream(listOf("p"), "v", 0))

    @Test
    fun `queue survives a restart`() {
        val file = File(folder.root, "deep/queue.json")
        val queue = Queue(true, listOf(Order(Source.File("content://1", "a.mp4"), null, options, Place(7, 0), "нет связи")))
        JsonFile(file, Queue.serializer(), Queue()).write(queue)
        assertEquals(queue, JsonFile(file, Queue.serializer(), Queue()).read())
    }

    @Test
    fun `broken file is set aside`() {
        val file = folder.newFile("prefs.json").apply { writeText("{") }
        assertEquals(Prefs(), JsonFile(file, Prefs.serializer(), Prefs()).read())
        assertTrue(File(file.path + ".broken").exists())
    }

    @Test
    fun `settings of another version are read`() {
        val file = folder.newFile("prefs.json").apply { writeText("""{"quality":720,"hosting":"Gone","later":1}""") }
        assertEquals(Prefs(quality = 720), JsonFile(file, Prefs.serializer(), Prefs()).read())
    }

    @Test
    fun `record is found by words and by link`() {
        assertTrue(entry.matches(" елки СОСНЫ "))
        assertTrue(entry.matches("youtu.be/abc"))
        assertFalse(entry.matches("ёлки берёзы"))
    }

    @Test
    fun `addresses get old`() {
        val stream = Stream(listOf("p"), "v", 1000)
        assertTrue(stream.isLive(1000 + 60 * 60_000))
        assertFalse(stream.isLive(1000 + 111 * 60_000))
        assertFalse("часы перевели назад", stream.isLive(0))
    }

    @Test
    fun `lively voices are only for russian`() {
        assertTrue(Prefs(lively = true).options.lively)
        assertFalse(Prefs(lively = true, to = "en").options.lively)
        assertEquals(0f, Prefs(voiceOver = false).options.volume)
    }
}
