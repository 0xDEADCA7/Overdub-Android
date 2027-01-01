package app.overdub.words

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    /** Это не надписи: так приложение узнаёт ответы Яндекса. */
    private val internal = setOf("позже", "обычная озвучка")
    private val russian = Regex("[а-яА-ЯёЁ]")

    @After fun back() {
        lang = Lang.Ru
    }

    @Test fun `every label has a translation`() {
        val files = File("..").listFiles().orEmpty().flatMap { File(it, "src/main/kotlin").walk().filter { file -> file.extension == "kt" } }
        val labels = files.filter { it.name != "English.kt" }.flatMap { file ->
            val code = file.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("(?m)(^|\\s)//.*$"), "")
            Regex("\"((?:\\\\.|[^\"\\\\])*)\"").findAll(code).map { it.groupValues[1] }.filter { russian in it && it !in internal }
        }.toSet()
        assertTrue("${labels.size}", labels.size > 200)
        assertEquals(emptySet<String>(), labels - ENGLISH.keys)
    }

    @Test fun `translations keep the gaps and have no Russian`() {
        ENGLISH.forEach { (russian, english) ->
            assertEquals(russian, russian.split("{}").size, english.split("{}").size)
            assertTrue(english, this.russian !in english)
        }
    }

    @Test fun `values fill the gaps`() {
        assertEquals("Готово 2 из 3", tr("Готово {} из {}", 2, 3))
        lang = Lang.En
        assertEquals("Done 2 of 3", tr("Готово {} из {}", 2, 3))
        assertEquals("нет в словаре", tr("нет в словаре"))
    }
}
