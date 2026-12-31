package com.jeiel85.daddypocket.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.screens.AddButton
import com.jeiel85.daddypocket.ui.screens.AutoScreen
import com.jeiel85.daddypocket.ui.screens.CardEditScreen
import com.jeiel85.daddypocket.ui.screens.CardScreen
import com.jeiel85.daddypocket.ui.screens.CardsScreen
import com.jeiel85.daddypocket.ui.screens.EntryScreen
import com.jeiel85.daddypocket.ui.screens.FilePickers
import com.jeiel85.daddypocket.ui.screens.FixedEditScreen
import com.jeiel85.daddypocket.ui.screens.FixedScreen
import com.jeiel85.daddypocket.ui.screens.HistoryScreen
import com.jeiel85.daddypocket.ui.screens.MoreScreen
import com.jeiel85.daddypocket.ui.screens.Navigator
import com.jeiel85.daddypocket.ui.screens.PasteScreen
import com.jeiel85.daddypocket.ui.screens.PlanScreen
import com.jeiel85.daddypocket.ui.screens.StatsScreen
import com.jeiel85.daddypocket.ui.screens.Tab
import com.jeiel85.daddypocket.ui.screens.Tabs
import com.jeiel85.daddypocket.ui.screens.TodayScreen
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.ui.theme.PocketTheme
import com.jeiel85.daddypocket.viewmodel.PocketActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/** 화면마다 그림을 남긴다. 그리다 죽거나 끝나지 않는 화면을 잡고, 사람이 그림을 보고 모양을 확인한다. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ScreensTest(private val shot: Shot) {
    @get:Rule val rule = createComposeRule()

    class Shot(val name: String, val device: String = PHONE, val dark: Boolean = false, val font: Float = 1f, val tab: Tab? = null, val content: @Composable () -> Unit) {
        override fun toString() = name
    }

    @Test
    fun draw() {
        RuntimeEnvironment.setQualifiers(shot.device)
        RuntimeEnvironment.setFontScale(shot.font)
        rule.setContent {
            PocketTheme(shot.dark) {
                CompositionLocalProvider(LocalContentColor provides LocalInk.current.ink) {
                    Column(Modifier.fillMaxSize().background(LocalInk.current.paper)) {
                        Box(Modifier.weight(1f)) {
                            shot.content()
                            if (shot.tab == Tab.TODAY || shot.tab == Tab.HISTORY) Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { AddButton(go) }
                        }
                        shot.tab?.let { Tabs(it) {} }
                    }
                }
            }
        }
        rule.onRoot().captureRoboImage("build/screens/${shot.name}.png")
    }

    companion object {
        private const val PHONE = "ko-rKR-w392dp-h780dp-port-notnight-420dpi"
        private const val TALL = "ko-rKR-w392dp-h1500dp-port-notnight-420dpi"
        private const val SMALL = "ko-rKR-w340dp-h680dp-port-notnight-320dpi"
        private const val TABLET = "ko-rKR-w900dp-h1280dp-port-notnight-240dpi"

        private val go = Navigator(null)
        private val actions = Proxy.newProxyInstance(PocketActions::class.java.classLoader, arrayOf(PocketActions::class.java)) { self, method, args ->
            if (method.name == "equals") self === args[0] else if (method.name == "hashCode") 0 else null
        } as PocketActions
        private val pocket = Pocket(Samples.ledger, Samples.TODAY)
        private val empty = Pocket(Ledger(), Samples.TODAY)
        private val fresh = Pocket(Ledger(budgets = listOf(Budget("2026-12-01", 400_000))), Samples.TODAY)
        private val over = Pocket(Samples.ledger.copy(entries = Samples.entries.map { if (it.place == "스타벅스" && it.date == Samples.TODAY) it.copy(amount = 64_500) else it }), Samples.TODAY)
        private val unknownCard = Pocket(Samples.ledger.copy(cards = Samples.cards + Card(4, "현대카드")), Samples.TODAY)
        private val on = Settings(autoRecord = true, backupUri = "x", backupName = "아빠 용돈 백업.json", lastBackupAt = Days.at("2026-12-16", "10:00"), lastChangeAt = Days.at("2026-12-17", "10:00"))
        private val pickers = FilePickers({}, {}, {})
        private const val SMS = "[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/17 12:31 스타벅스 누적523,000원"
        private const val MANY = SMS + "\n[Web발신]\n신한카드(1234)승인취소 홍*동 8,000원 12/16 18:02 다이소\n[Web발신]\n신한카드(1234)승인 홍*동 9,000원 12/17 12:01 김밥천국"

        private fun today(p: Pocket = pocket, s: Settings = on, listening: Boolean = true) = @Composable { TodayScreen(p, s, listening, actions, go) }
        private fun entry(p: Pocket = pocket, id: Long = 0, shared: String = "") = @Composable { EntryScreen(p, actions, go, id, shared, {}, focus = false) }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots() = listOf(
            Shot("01-today", TALL, tab = Tab.TODAY, content = today()),
            Shot("02-today-dark", dark = true, tab = Tab.TODAY, content = today()),
            Shot("03-today-over", tab = Tab.TODAY, content = today(over)),
            Shot("04-today-big-font", SMALL, font = 1.6f, tab = Tab.TODAY, content = today()),
            Shot("05-today-tablet", TABLET, tab = Tab.TODAY, content = today()),
            Shot("06-today-fresh", tab = Tab.TODAY, content = today(fresh, Settings(), false)),
            Shot("07-today-listener-off", tab = Tab.TODAY, content = today(listening = false)),
            Shot("08-today-unknown-card", tab = Tab.TODAY, content = today(unknownCard)),
            Shot("10-first-run") { PlanScreen(empty, actions, go, true) },
            Shot("11-first-run-big-font", SMALL, font = 1.6f) { PlanScreen(empty, actions, go, true) },
            Shot("12-plan") { PlanScreen(pocket, actions, go, false) },
            Shot("20-entry", TALL, content = entry()),
            Shot("21-entry-shared", TALL, content = entry(shared = SMS)),
            Shot("22-entry-edit-dark", TALL, dark = true, content = entry(id = 9)),
            Shot("23-entry-big-font", SMALL, font = 1.6f, content = entry()),
            Shot("24-entry-foreign", content = entry(shared = "신한카드(1234)해외승인 USD 12.50 12/17 18:32 OPENAI")),
            Shot("25-paste") { PasteScreen(pocket, MANY, actions, go) },
            Shot("30-history", tab = Tab.HISTORY) { HistoryScreen(pocket, go) },
            Shot("31-history-dark", dark = true, tab = Tab.HISTORY) { HistoryScreen(pocket, go) },
            Shot("32-search", tab = Tab.HISTORY) { HistoryScreen(pocket, go, true, "스타벅스") },
            Shot("33-history-big-font", SMALL, font = 1.6f, tab = Tab.HISTORY) { HistoryScreen(pocket, go) },
            Shot("34-stats", TALL) { StatsScreen(pocket, go) },
            Shot("35-stats-big-font", SMALL, font = 1.6f) { StatsScreen(pocket, go) },
            Shot("40-cards", tab = Tab.CARDS) { CardsScreen(pocket, go) },
            Shot("41-cards-dark", dark = true, tab = Tab.CARDS) { CardsScreen(unknownCard, go) },
            Shot("42-cards-empty", tab = Tab.CARDS) { CardsScreen(fresh, go) },
            Shot("43-card") { CardScreen(pocket, go, 1) },
            Shot("44-card-edit", TALL) { CardEditScreen(pocket, actions, go, 1) },
            Shot("45-card-new") { CardEditScreen(pocket, actions, go, 0) },
            Shot("46-card-edit-big-font", SMALL, font = 1.6f) { CardEditScreen(pocket, actions, go, 1) },
            Shot("50-fixed") { FixedScreen(pocket, go) },
            Shot("51-fixed-edit", TALL) { FixedEditScreen(pocket, actions, go, 1) },
            Shot("52-fixed-empty") { FixedScreen(fresh, go) },
            Shot("60-more", TALL, tab = Tab.MORE) { MoreScreen(pocket, on, true, actions, go, pickers, true) },
            Shot("61-more-big-font", SMALL, font = 1.6f, tab = Tab.MORE) { MoreScreen(pocket, on, true, actions, go, pickers, false) },
            Shot("62-auto-off", TALL) { AutoScreen(fresh, Settings(), false, actions, go) },
            Shot("63-auto-on-dark", TALL, dark = true) { AutoScreen(pocket, on, true, actions, go) },
        ).map { arrayOf<Any>(it) }
    }
}
