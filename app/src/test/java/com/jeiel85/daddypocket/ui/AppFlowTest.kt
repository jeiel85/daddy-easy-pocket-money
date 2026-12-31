package com.jeiel85.daddypocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.jeiel85.daddypocket.MainActivity
import com.jeiel85.daddypocket.PocketApp
import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.notification.RecordedActionReceiver
import com.jeiel85.daddypocket.notification.RecordedNotice
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 진짜 앱을 띄워 사람이 하는 순서대로 누르고, 저장된 장부로 확인한다. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ko-rKR-w392dp-h820dp-port-notnight-420dpi")
class AppFlowTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app: PocketApp = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<out ComponentActivity>? = null
    private val today = Days.today()

    private fun ledger(): Ledger = runBlocking { app.repository.snapshot() }
    private fun shown() = rule.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap { root -> generateSequence(listOf(root)) { level -> level.flatMap { it.children }.takeIf { it.isNotEmpty() } }.flatten() }
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString(" | ")
    private fun wait(what: String, check: () -> Boolean) = try {
        // 화면의 일은 메인 루퍼에서 이어지므로, 장부만 들여다볼 때도 루퍼를 돌려 준다.
        rule.waitUntil(10_000) { rule.waitForIdle(); check() }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("$what 기다리다 멈춤. 화면: ${shown()}", e)
    }
    private fun waitFor(text: String) = wait("'$text'") { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun waitUntil(check: (Ledger) -> Boolean) = wait("장부가 바뀌기를") { check(ledger()) }
    private fun tap(text: String) = rule.onAllNodesWithText(text).onLast().performClick()
    private fun tapIcon(name: String) { wait("$name 단추") { rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() }; rule.onAllNodesWithContentDescription(name).onFirst().performClick() }
    private fun type(label: String, text: String) = rule.onAllNodes(hasSetTextAction() and hasText(label, substring = true)).onFirst().performScrollTo().performTextInput(text)

    @Before
    fun empty() {
        // 앞 시험의 앱을 붙든 채로 남은 것을 비운다.
        ViewModelProvider.AndroidViewModelFactory::class.java.getDeclaredField("_instance").apply { isAccessible = true }.set(null, null)
        runBlocking { app.repository.replaceAll(Ledger()) }
        app.settings.update { Settings(hideAutoOffer = true) }
    }

    @After fun close() { scenario?.close() }

    private fun open(intent: Intent = Intent(app, MainActivity::class.java)) { scenario = ActivityScenario.launch<MainActivity>(intent) }
    private fun share(text: String) = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    private fun budget() = runBlocking { app.repository.savePlan(3_100_000, 1, false, today) }

    @Test
    fun setTheAllowanceWriteSpendingEditDeleteAndUndo() {
        open()
        waitFor("한 달 용돈이 얼마예요?")
        tap("시작하기")
        waitFor("금액을 적어 주세요")
        type("한 달 용돈", "500000")
        type("받는 날", "25")
        tap("시작하기")
        waitUntil { it.budgets.size == 1 && it.plan.startDay == 25 }
        waitFor("오늘 쓸 수 있는 돈")

        tapIcon("적기")
        waitFor("쓴 곳")
        type("금액", "12500")
        type("쓴 곳", "스타벅스")
        rule.onAllNodesWithText("카페").onFirst().performScrollTo().performClick()
        tap("저장")
        waitUntil { it.entries.size == 1 }
        ledger().entries.single().run { assertEquals(listOf(12_500L, "스타벅스", "카페", today, true), listOf(amount, place, category, date, counted)) }
        waitFor("12,500원 썼어요")

        rule.onAllNodesWithText("스타벅스").onFirst().performScrollTo().performClick()
        waitFor("기록 고치기")
        rule.onAllNodesWithText("내 용돈에서 빼기").onFirst().performScrollTo().performClick()
        tap("저장")
        waitUntil { !it.entries.single().counted }
        waitFor("그대로예요")

        val saved = ledger().entries.single()
        rule.onAllNodesWithText("스타벅스").onFirst().performScrollTo().performClick()
        tapIcon("기록 지우기")
        waitUntil { it.entries.isEmpty() }
        waitFor("되돌리기")
        tap("되돌리기")
        waitUntil { it.entries.size == 1 }
        assertEquals(saved.copy(id = 0), ledger().entries.single().copy(id = 0))
    }

    @Test
    fun aSharedMessageMakesTheCardOnlyWhenSaved() {
        budget()
        open(share("[Web발신]\n신한카드(1234)승인 홍*동 65,000원(일시불)12/28 18:32 한마음주유소 누적1,234,567원"))
        waitFor("문자에서 읽었어요")
        assertTrue(ledger().cards.isEmpty())
        tap("저장")
        waitUntil { it.entries.size == 1 }
        ledger().run { assertEquals(listOf(65_000L, "한마음주유소", "주유", cards.single().id, "신한카드"), entries.single().run { listOf(amount, place, category, cardId, cards.single().name) }) }
        assertTrue(ledger().entries.single().date.endsWith("-12-28"))
        waitFor("결제일이 며칠인가요")
    }

    @Test
    fun sharingBeforeTheAllowanceIsSetIsNotLost() {
        open(share("승인 30,000원 12/01 10:00 행복식당"))
        waitFor("한 달 용돈이 얼마예요?")
        type("한 달 용돈", "500000")
        type("받는 날", "1")
        tap("시작하기")
        waitFor("문자에서 읽었어요")
        tap("저장")
        waitUntil { it.entries.any { e -> e.amount == 30_000L } }
    }

    @Test
    fun severalPastedMessagesAreChosenFromAList() {
        budget()
        open()
        waitFor("오늘 쓸 수 있는 돈")
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(
            ClipData.newPlainText("", "[Web발신]\n신한카드(1234)승인 1,000원 12/01 10:00 가게\n[Web발신]\n신한카드(1234)승인취소 3,000원 12/01 11:00 나무\n[Web발신]\n신한카드(1234)승인 2,000원 12/01 12:00 다리"),
        )
        tapIcon("적기")
        tapIcon("복사한 카드 문자 읽기")
        waitFor("문자 3건")
        waitFor("취소 문자예요")
        tap("2건 적기 · 3,000원")
        waitUntil { it.entries.size == 2 }
        assertEquals(1, ledger().cards.size)
    }

    @Test
    fun aNoticeAppearsAsSomethingNewAndCanBeTakenOut() {
        budget()
        open()
        waitFor("오늘 쓸 수 있는 돈")
        runBlocking { app.receive("com.example", "신한카드(1234)승인 12,500원 ${today.substring(5).replace('-', '/')} 00:01 스타벅스", System.currentTimeMillis()) }
        waitFor("새로 적힌 것 1건")
        rule.onAllNodesWithText("용돈에서 뺌").onFirst().performScrollTo().performClick()
        waitUntil { it.entries.single().run { !counted && seen } }
    }

    @Test
    fun theButtonsOnTheQuietNoticeWork() {
        budget()
        runBlocking { app.receive("com.example", "신한카드(1234)승인 12,500원 12/01 00:01 스타벅스", System.currentTimeMillis()) }
        val id = ledger().entries.single().id
        open()
        fun press(action: String) = app.sendBroadcast(Intent(app, RecordedActionReceiver::class.java).setAction(action).putExtra(RecordedNotice.EXTRA_ID, id).putExtra(RecordedNotice.EXTRA_COUNTED, false))
        press(RecordedNotice.ACTION_COUNTED)
        waitUntil { it.entries.single().run { !counted && seen } }
        press(RecordedNotice.ACTION_DELETE)
        waitUntil { it.entries.isEmpty() }
    }

    @Test
    fun aMergedNoticeStillAsksForABackup() {
        budget()
        val now = System.currentTimeMillis()
        runBlocking { app.receive("bank", "[신한은행] 12/01 00:01 출금 12,500원 스타벅스 잔액 1,000,000원", now) }
        app.settings.update { it.copy(lastBackupAt = System.currentTimeMillis() + 1) }
        assertFalse(app.settings.settings.value.needsBackup)
        Thread.sleep(5)
        runBlocking { app.receive("sms", "신한체크(1234)승인 12,500원 12/01 00:01 스타벅스", now + 1_000) }
        assertTrue(ledger().entries.single().counted)
        assertTrue(app.settings.settings.value.needsBackup)
    }

    @Test
    fun tappingTheQuietNoticeOpensThatRecord() {
        budget()
        runBlocking { app.receive("com.example", "신한카드(1234)승인 12,500원 12/01 00:01 스타벅스", System.currentTimeMillis()) }
        open(Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_ENTRY).putExtra(RecordedNotice.EXTRA_ID, ledger().entries.single().id))
        waitFor("기록 고치기")
        tap("저장")
        waitUntil { it.entries.single().seen }
    }

    @Test
    fun addACardAndAFixedCost() {
        budget()
        open()
        waitFor("오늘 쓸 수 있는 돈")
        tap("카드값")
        waitFor("등록한 카드가 없어요")
        tap("카드 더하기")
        waitFor("카드 이름")
        tap("현대카드")
        type("결제일", "12")
        waitFor("까지 쓴 돈이 나가요")
        tap("저장")
        waitUntil { it.cards.singleOrNull()?.payDay == 12 }
        waitFor("현대카드")
        tap("더보기")
        waitFor("매달 나가는 돈")
        tap("매달 나가는 돈")
        tapIcon("고정비 더하기")
        waitFor("나가는 날")
        type("이름", "휴대폰 요금")
        type("금액", "59000")
        type("나가는 날", today.takeLast(2).trimStart('0'))
        tap("저장")
        // 오늘이 나가는 날이면 바로 적힌다.
        waitUntil { it.fixed.size == 1 && it.entries.singleOrNull()?.place == "휴대폰 요금" }
    }

    @Test
    fun recordsOnACardOutsideTheAllowanceStartUncounted() {
        runBlocking { app.repository.replaceAll(Ledger(cards = listOf(Card(1, "생활비카드", counted = false, payDay = 14)), budgets = listOf(Budget("2020-01-01", 500_000)))) }
        open(Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_ADD))
        waitFor("쓴 곳")
        type("금액", "5000")
        rule.onAllNodesWithText("현금").onFirst().performScrollTo().performClick()
        rule.onAllNodesWithText("생활비카드").onFirst().performScrollTo().performClick()
        tap("저장")
        waitUntil { it.entries.size == 1 }
        assertFalse(ledger().entries.single().counted)
    }
}
