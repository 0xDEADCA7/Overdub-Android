package app.overdub.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistTest {
    @Test
    fun `finds the playlist in a link`() {
        assertEquals(PlaylistLink("PL1", false), PlaylistLink.find("https://www.youtube.com/playlist?list=PL1"))
        assertEquals(PlaylistLink("PL1", true), PlaylistLink.find(" https://youtu.be/abc?list=PL1 "))
        assertEquals(PlaylistLink("PL1", true), PlaylistLink.find("https://m.youtube.com/watch?v=abc&list=PL1"))
    }

    @Test
    fun `endless mixes and other sites are not playlists`() {
        assertEquals(null, PlaylistLink.find("https://www.youtube.com/watch?v=abc&list=RDabc"))
        assertEquals(null, PlaylistLink.find("https://example.com/?list=PL1"))
        assertEquals(null, PlaylistLink.find("https://youtu.be/abc"))
    }
}
