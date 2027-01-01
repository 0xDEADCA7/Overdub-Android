package app.overdub.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostingTest {
    @Test
    fun `own hosting is a curl command`() {
        val catbox = OwnHosting.parse("""curl -F "reqtype=fileupload" -F "userhash=a=b" -F "fileToUpload=@cute cat.png" https://catbox.moe/user/api.php""")!!
        assertEquals("https://catbox.moe/user/api.php" to "fileToUpload", catbox.address to catbox.file)
        assertEquals(listOf("reqtype" to "fileupload", "userhash" to "a=b"), catbox.extra)
        val short = OwnHosting.parse("curl -sF'files[]=@\"a.png\"' https://pomf.lain.la/upload.php")!!
        assertEquals("files[]", short.file)
        val long = OwnHosting.parse("curl -X POST https://a.b/upload \\\n  -H 'Authorization: Bearer x:y' \\\n  --form file=@a.mp4 -Ftime=1h")!!
        assertEquals("file", long.file)
        assertEquals(listOf("time" to "1h"), long.extra)
        assertEquals(listOf("Authorization" to "Bearer x:y"), long.headers)
    }

    @Test
    fun `own hosting may be just an address`() {
        val own = OwnHosting.parse(" https://0x0.st ")!!
        assertEquals("https://0x0.st/" to "file", own.address to own.file)
        for (wrong in listOf("", "0x0.st", "http://0x0.st", "https://", "curl https://a.b", "curl -F time=1h https://a.b", "curl -F file=@a http://a.b", "curl https://a.b -F")) {
            assertNull(wrong, OwnHosting.parse(wrong))
        }
    }

    @Test
    fun `link is found in any reply`() {
        assertEquals("https://files.catbox.moe/a.mp4", anyLink("https://files.catbox.moe/a.mp4\n"))
        assertEquals("https://a.b/c.mp4", anyLink("""{"page":"https:\/\/a.b\/c","delete":"https:\/\/a.b\/d","url":"https:\/\/a.b\/c.mp4"}"""))
        assertNull(anyLink("error"))
    }
}
