package app.overdub.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostingTest {
    @Test
    fun `curl command is read`() {
        val catbox = parseCurl("""curl -F "reqtype=fileupload" -F "userhash=a=b" -F "fileToUpload=@cute cat.png" https://catbox.moe/user/api.php""")!!
        assertEquals("https://catbox.moe/user/api.php" to "fileToUpload", catbox.address to catbox.file)
        assertEquals(listOf(Param("reqtype", "fileupload"), Param("userhash", "a=b")), catbox.fields)
        assertEquals("files[]", parseCurl("curl -sF'files[]=@\"a.png\"' https://pomf.lain.la/upload.php")!!.file)
        val long = parseCurl("curl -X POST https://a.b/upload \\\n  -H 'Authorization: Bearer x:y' -b 'a=1; b=2' \\\n  --form file=@a.mp4 -Fbuh=1h")!!
        assertEquals("file", long.file)
        assertEquals(listOf(Param("buh", "1h")), long.fields)
        assertEquals(listOf(Param(KEY, "Bearer x:y"), Param(COOKIE, "a=1; b=2")), long.headers)
        assertEquals(listOf(Param(KEY, "Basic YTpi")), parseCurl("curl -u a:b -F f=@a https://a.b")!!.headers)
    }

    @Test
    fun `command may be just an address`() {
        val own = parseCurl(" https://0x0.st ")!!
        assertEquals("https://0x0.st" to "file", own.address to own.file)
        for (wrong in listOf("", "0x0.st", "http://0x0.st", "https://", "curl https://a.b", "curl -F time=1h https://a.b", "curl -F file=@a http://a.b", "curl https://a.b -F")) {
            assertNull(wrong, parseCurl(wrong))
        }
    }

    @Test
    fun `command made from a hosting is read back`() {
        val own = Hosting("", "", "https://a.b/up", "f[]", listOf(Param("json", "{\"a\": 1}"), Param("empty", "")), listOf(Param(KEY, "Bearer x")))
        for (hosting in HOSTINGS + own) {
            assertEquals(hosting.copy(id = "", title = "", term = "", limit = Long.MAX_VALUE), parseCurl(hosting.toCurl()))
        }
    }

    @Test
    fun `link is found in any reply`() {
        assertEquals("https://files.catbox.moe/a.mp4", anyLink("https://files.catbox.moe/a.mp4\n"))
        assertEquals("https://a.b/c.mp4", anyLink("""{"page":"https:\/\/a.b\/c","delete":"https:\/\/a.b\/d","url":"https:\/\/a.b\/c.mp4"}"""))
        assertNull(anyLink("error"))
    }
}
