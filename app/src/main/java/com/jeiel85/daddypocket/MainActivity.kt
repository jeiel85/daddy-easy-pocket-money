package com.jeiel85.daddypocket

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeiel85.daddypocket.data.ThemeMode
import com.jeiel85.daddypocket.notification.CardListener
import com.jeiel85.daddypocket.notification.RecordedNotice
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.screens.AppScreen
import com.jeiel85.daddypocket.ui.screens.MAX_SHARED
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.ui.theme.PocketTheme
import com.jeiel85.daddypocket.viewmodel.PocketViewModel
import com.jeiel85.daddypocket.viewmodel.Request
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: PocketViewModel by viewModels()
    private val app get() = application as PocketApp
    private var unlocked by mutableStateOf(false)
    private var listening by mutableStateOf(false)
    private var leftAt = 0L

    private val credential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) unlocked = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 화면을 돌려 다시 만들어진 것이라면 방금 연 잠금을 다시 묻지 않는다.
        unlocked = unlockedAcrossRotation || !app.settings.settings.value.appLock
        if (savedInstanceState == null) receive(intent)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(style, style)
            }
            LaunchedEffect(settings.appLock) {
                if (settings.appLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            PocketTheme(dark) {
                CompositionLocalProvider(LocalContentColor provides LocalInk.current.ink) {
                    // 잠긴 동안 화면은 치우되, 적던 내용과 보던 자리는 간직했다가 풀면 돌려준다.
                    val kept = rememberSaveableStateHolder()
                    Box(Modifier.fillMaxSize().background(LocalInk.current.paper), contentAlignment = Alignment.Center) {
                        if (unlocked || !settings.appLock) kept.SaveableStateProvider("app") { AppScreen(vm, listening) }
                        else {
                            LaunchedEffect(Unit) { askUnlock() }
                            PrimaryButton("잠금 풀기", ::askUnlock)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        vm.request.value = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { Request.Shared(it.take(MAX_SHARED)) }
            ACTION_ADD -> Request.Add
            ACTION_ENTRY -> Request.Open(intent.getLongExtra(RecordedNotice.EXTRA_ID, 0))
            else -> null
        } ?: return
    }

    private fun askUnlock() = AppLock.ask(this, credential) { unlocked = true }

    override fun onStart() {
        super.onStart()
        vm.refreshToday()
        listening = CardListener.allowed(this)
        // 파일을 고르거나 설정을 여는 짧은 사이에는 다시 잠그지 않는다.
        if (app.settings.settings.value.appLock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > RELOCK_AFTER) unlocked = false
        leftAt = 0
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
        unlockedAcrossRotation = isChangingConfigurations && unlocked
        if (!isChangingConfigurations) app.scope.launch { app.backUp(force = false) }
    }

    companion object {
        const val ACTION_ADD = "com.jeiel85.daddypocket.ADD"
        const val ACTION_ENTRY = "com.jeiel85.daddypocket.ENTRY"
        private const val RELOCK_AFTER = 30_000L
        private var unlockedAcrossRotation = false
    }
}
