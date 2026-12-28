package com.kingdom.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlValidatorTest {
    @Test fun acceptsHttpsDomain() {
        assertEquals("https://example.com/watch", UrlValidator.normalize("example.com/watch"))
    }
    @Test fun acceptsHttpUrl() {
        assertEquals("http://example.com", UrlValidator.normalize("http://example.com"))
    }
    @Test fun rejectsSearchWords() {
        assertNull(UrlValidator.normalize("best anime streaming"))
    }
    @Test fun rejectsJavascriptScheme() {
        assertNull(UrlValidator.normalize("javascript:alert(1)"))
    }
    @Test fun rejectsCredentialsInUrl() {
        assertNull(UrlValidator.normalize("https://user:pass@example.com"))
    }
}
