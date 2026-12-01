package io.legado.app.ui.main

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** SPEC-164: consume desktop-shortcut extras once MainScreen is composed. */
object MainShortcutBus {
    sealed interface Event {
        data object NewTab : Event
        data object BookshelfTab : Event
        /** SPEC-221: 切到浏览器主页（软件更新/开发人员等内开链）。 */
        data object BrowserHome : Event
    }

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    /** SPEC-290: one-shot request to land on the browser session without an NTP frame. */
    private val _browserHomeNow = MutableStateFlow(false)
    val browserHomeNow: StateFlow<Boolean> = _browserHomeNow.asStateFlow()

    fun offer(event: Event) {
        _events.tryEmit(event)
    }

    fun requestBrowserHomeNow() {
        _browserHomeNow.value = true
    }

    fun consumeBrowserHomeNow() {
        _browserHomeNow.value = false
    }

    fun consumeIntentExtras(intent: android.content.Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(MainIntent.EXTRA_BROWSER_NEW_TAB, false)) {
            intent.removeExtra(MainIntent.EXTRA_BROWSER_NEW_TAB)
            offer(Event.NewTab)
        }
        when (intent.getStringExtra(MainIntent.EXTRA_HOME_TAB)) {
            MainIntent.HOME_TAB_BOOKSHELF -> {
                intent.removeExtra(MainIntent.EXTRA_HOME_TAB)
                offer(Event.BookshelfTab)
            }
        }
    }
}
