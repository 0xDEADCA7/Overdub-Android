package app.overdub.translation

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTest {
    @Test
    fun `challenge matches the example of rfc 7636`() =
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))

    @Test
    fun `accepts a code or the whole address`() {
        assertEquals("abc123", extractCode(" abc123 \n"))
        assertEquals("xyz", extractCode("https://oauth.yandex.ru/verification_code?state=1&code=xyz"))
        assertEquals(null, extractCode("https://oauth.yandex.ru/verification_code"))
        assertEquals(null, extractCode("  "))
    }

    @Test
    fun `explains a stale code`() {
        val error = assertThrows(IOException::class.java) { parseToken("""{"error":"invalid_grant","error_description":"expired"}""") }
        assertTrue("устарел" in error.message!!)
        assertEquals("t" to 5L, parseToken("""{"access_token":"t","expires_in":5}"""))
    }
}
