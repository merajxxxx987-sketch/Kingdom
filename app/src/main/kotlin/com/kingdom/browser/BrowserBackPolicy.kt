package com.kingdom.browser

enum class BrowserBackAction {
    EXIT_FULLSCREEN,
    CLOSE_METADATA_EDITOR,
    CLOSE_CLEAR_DATA_CONFIRM,
    CLOSE_PRIVACY_SHIELD,
    CLOSE_READER,
    CLOSE_DOWNLOADS,
    CLOSE_TAB_SWITCHER,
    WEB_BACK,
    RETURN_HOME,
    NONE
}

/** Resolves Android Back in a strict topmost-first order. */
object BrowserBackPolicy {
    fun resolve(
        fullscreen: Boolean,
        editingDownload: Boolean,
        clearDataConfirm: Boolean,
        privacyShield: Boolean,
        reader: Boolean,
        downloads: Boolean,
        tabSwitcher: Boolean,
        canGoBack: Boolean,
        hasCurrentPage: Boolean
    ): BrowserBackAction = when {
        fullscreen -> BrowserBackAction.EXIT_FULLSCREEN
        editingDownload -> BrowserBackAction.CLOSE_METADATA_EDITOR
        clearDataConfirm -> BrowserBackAction.CLOSE_CLEAR_DATA_CONFIRM
        privacyShield -> BrowserBackAction.CLOSE_PRIVACY_SHIELD
        reader -> BrowserBackAction.CLOSE_READER
        downloads -> BrowserBackAction.CLOSE_DOWNLOADS
        tabSwitcher -> BrowserBackAction.CLOSE_TAB_SWITCHER
        canGoBack -> BrowserBackAction.WEB_BACK
        hasCurrentPage -> BrowserBackAction.RETURN_HOME
        else -> BrowserBackAction.NONE
    }
}
