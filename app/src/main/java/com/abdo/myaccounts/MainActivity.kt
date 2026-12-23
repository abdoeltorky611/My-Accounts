package com.abdo.myaccounts

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

sealed interface Screen {
    data object Home : Screen
    data class Section(val id: String) : Screen
    data class Record(val id: String, val account: String? = null) : Screen
    /** recordId == null creates a record; isAccount edits a sub-account of recordId. */
    data class Edit(
        val sectionId: String, val recordId: String? = null, val accountId: String? = null,
        val isAccount: Boolean = false, val folder: String = ""
    ) : Screen
    data class SectionEdit(val id: String?) : Screen
    data object Search : Screen
    data object Settings : Screen
}

class Nav {
    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val current get() = stack.last()
    val depth get() = stack.size
    var unsaved by mutableStateOf(false)
    var askDiscard by mutableStateOf(false)

    fun open(s: Screen) {
        unsaved = false
        stack.add(s)
    }

    fun back() {
        if (unsaved) {
            askDiscard = true
            return
        }
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun forceBack() {
        unsaved = false
        askDiscard = false
        back()
    }

    fun home() {
        unsaved = false
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}

class MainActivity : ComponentActivity() {
    private var locked by mutableStateOf(false)
    private var leftAt = 0L
    private val nav = Nav()
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(applicationContext)
        locked = store.hasPin
        setContent {
            store.revision // recompose on every save
            val mode = store.settings.str("mode")
            val dark = mode == "dark" || (mode == "system" && isSystemInDarkTheme())
            AppTheme(dark) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        if (locked) LockScreen(store) { locked = false }
                        else Root(store, nav)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Grace period so the image and file pickers do not trigger the lock.
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > 60_000 && store.hasPin) locked = true
    }
}

@androidx.compose.runtime.Composable
fun Root(store: Store, nav: Nav) {
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = nav.depth > 1) { nav.back() }
    val screen = nav.current
    holder.SaveableStateProvider("${nav.depth}-$screen") {
        when (screen) {
            Screen.Home -> HomeScreen(store, nav)
            is Screen.Section -> SectionScreen(store, nav, screen.id)
            is Screen.Record -> RecordScreen(store, nav, screen.id, screen.account)
            is Screen.Edit -> EditScreen(store, nav, screen)
            is Screen.SectionEdit -> SectionEditScreen(store, nav, screen.id)
            Screen.Search -> SearchScreen(store, nav)
            Screen.Settings -> SettingsScreen(store, nav)
        }
    }
    if (nav.askDiscard) Confirm(
        title = "تخرج من غير حفظ؟",
        text = "التعديلات اللي عملتها هتضيع.",
        ok = "اخرج",
        onDismiss = { nav.askDiscard = false }
    ) { nav.forceBack() }
}
