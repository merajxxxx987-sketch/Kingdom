package com.kingdom.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserBackPolicyTest {
    private fun resolve(
        fullscreen: Boolean = false,
        editing: Boolean = false,
        confirm: Boolean = false,
        shield: Boolean = false,
        reader: Boolean = false,
        downloads: Boolean = false,
        tabs: Boolean = false,
        history: Boolean = false,
        page: Boolean = false
    ) = BrowserBackPolicy.resolve(fullscreen, editing, confirm, shield, reader, downloads, tabs, history, page)

    @Test fun closesTopmostUiBeforeNavigatingPage() {
        assertEquals(BrowserBackAction.EXIT_FULLSCREEN, resolve(fullscreen = true, reader = true))
        assertEquals(BrowserBackAction.CLOSE_METADATA_EDITOR, resolve(editing = true, downloads = true))
        assertEquals(BrowserBackAction.CLOSE_CLEAR_DATA_CONFIRM, resolve(confirm = true, shield = true))
        assertEquals(BrowserBackAction.CLOSE_PRIVACY_SHIELD, resolve(shield = true, history = true))
        assertEquals(BrowserBackAction.CLOSE_READER, resolve(reader = true, history = true))
        assertEquals(BrowserBackAction.CLOSE_DOWNLOADS, resolve(downloads = true, history = true))
        assertEquals(BrowserBackAction.CLOSE_TAB_SWITCHER, resolve(tabs = true, history = true))
    }

    @Test fun navigatesWebHistoryBeforeReturningHome() {
        assertEquals(BrowserBackAction.WEB_BACK, resolve(history = true, page = true))
        assertEquals(BrowserBackAction.RETURN_HOME, resolve(page = true))
        assertEquals(BrowserBackAction.NONE, resolve())
    }

    @Test fun homeDoesNotConsumeSystemBack() {
        assertEquals(BrowserBackAction.NONE, resolve(page = false, history = false))
    }
}
