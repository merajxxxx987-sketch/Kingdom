package com.kingdom.browser.downloads

import org.junit.Assert.*
import org.junit.Test

class ArtworkUrlPolicyTest {
    @Test fun acceptsPublicHttpsArtworkUrl() {
        assertEquals("https://cdn.example.org/poster.jpg", ArtworkUrlPolicy.normalize("https://cdn.example.org/poster.jpg"))
    }

    @Test fun rejectsInsecureAndCredentialUrls() {
        assertNull(ArtworkUrlPolicy.normalize("http://cdn.example.org/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://user:pass@cdn.example.org/poster.jpg"))
    }

    @Test fun rejectsLocalHostnamesAndPrivateIpv4() {
        assertNull(ArtworkUrlPolicy.normalize("https://localhost/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://service.local/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://127.0.0.1/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://192.168.1.20/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://10.0.0.2/poster.jpg"))
    }

    @Test fun rejectsPrivateIpv6AndOversizedUrls() {
        assertNull(ArtworkUrlPolicy.normalize("https://[::1]/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://[fc00::1]/poster.jpg"))
        assertNull(ArtworkUrlPolicy.normalize("https://cdn.example.org/" + "x".repeat(2_050)))
    }

    @Test fun rejectsInvalidAndEmptyUrls() {
        assertNull(ArtworkUrlPolicy.normalize(null))
        assertNull(ArtworkUrlPolicy.normalize("not a url"))
        assertNull(ArtworkUrlPolicy.normalize("https:///missing-host"))
    }
}
