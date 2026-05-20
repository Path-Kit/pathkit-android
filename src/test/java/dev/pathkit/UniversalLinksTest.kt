package dev.pathkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversalLinksTest {

    @Test
    fun extractsHttpsShortLink() {
        assertEquals("abc12345", UniversalLinks.extractCode("https://go.pathkit.dev/abc12345"))
        assertEquals("zzZZ-yy3", UniversalLinks.extractCode("https://links.acme.com/zzZZ-yy3"))
    }

    @Test
    fun extractsCustomScheme() {
        assertEquals("abc12345", UniversalLinks.extractCode("pkfoo1234://abc12345"))
        assertEquals("abc12345", UniversalLinks.extractCode("pathkit://abc12345"))
    }

    @Test
    fun extractsFromClipboardNoise() {
        assertEquals("abc12345", UniversalLinks.extractCode("noise pkfoo1234://abc12345 trailing"))
    }

    @Test
    fun rejectsBadInput() {
        assertNull(UniversalLinks.extractCode(null))
        assertNull(UniversalLinks.extractCode(""))
        assertNull(UniversalLinks.extractCode("not a code"))
        assertNull(UniversalLinks.extractCode("https://example.com/"))
    }
}
