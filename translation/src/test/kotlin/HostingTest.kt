package app.overdub.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostingTest {
    @Test
    fun `own hosting is written in one line`() {
        val plain = OwnHosting.parse(" https://0x0.st ")!!
        assertEquals("https://0x0.st/" to "file", plain.address to plain.file)
        val full = OwnHosting.parse("https://catbox.moe/user/api.php reqtype=fileupload userhash=a=b fileToUpload")!!
        assertEquals("fileToUpload", full.file)
        assertEquals(listOf("reqtype" to "fileupload", "userhash" to "a=b"), full.extra)
        for (wrong in listOf("", "0x0.st", "http://0x0.st", "https://", "https://a.b one two")) assertNull(wrong, OwnHosting.parse(wrong))
    }

    @Test
    fun `link is found in any reply`() {
        assertEquals("https://files.catbox.moe/a.mp4", anyLink("https://files.catbox.moe/a.mp4\n"))
        assertEquals("https://a.b/c.mp4", anyLink("""{"page":"https:\/\/a.b\/c","delete":"https:\/\/a.b\/d","url":"https:\/\/a.b\/c.mp4"}"""))
        assertNull(anyLink("error"))
    }
}
