package com.jeiel85.daddypocket.notification

import android.app.Application
import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import com.jeiel85.daddypocket.R
import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Recorded
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.widget.PocketWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class NoticesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = "2026-12-31"
    private val ledger = Ledger(
        listOf(Entry(1, "2026-12-31", 4_000, place = "스타벅스", cardId = 1)), listOf(Card(1, "신한카드", payDay = 14), Card(2, "체크", credit = false)),
        budgets = listOf(Budget("2026-12-01", 14_000)),
    )

    @Test
    fun alarmsFollowTheCardsAndTheSwitches() {
        val now = Days.at(today, "10:00")
        val all = Settings(notifyEvening = true)
        assertEquals(
            mapOf(
                ReminderType.NEW_DAY.code() to Days.at("2027-01-01", "00:05"), ReminderType.EVENING.code() to Days.at(today, "21:00"),
                ReminderType.BILL.code(1) to Days.at("2027-01-11", "09:00"),
            ),
            Reminders.plan(ledger, all, now),
        )
        assertEquals(setOf(ReminderType.NEW_DAY.code()), Reminders.plan(ledger, Settings(notifyBill = false), now).keys)
        assertEquals("알린 뒤에는 다음 달 것을 잡는다", Days.at("2027-02-11", "09:00"), Reminders.plan(ledger, all, Days.at("2027-01-11", "09:30"))[ReminderType.BILL.code(1)])
        assertEquals(emptyMap<Int, Long>(), Reminders.plan(Ledger(), all, now))
    }

    @Test
    fun remindersAreWrittenWhenTheyRing() {
        val settings = Settings(notifyEvening = true)
        assertEquals(
            ReminderText("신한카드 4,000원", "1월 14일에 나가요. 12월 1일부터 12월 31일까지 쓴 돈이에요"), Reminders.text(ReminderType.BILL.code(1), ledger, settings, "2027-01-11"),
        )
        assertNull(Reminders.text(ReminderType.BILL.code(1), ledger.copy(entries = emptyList()), settings, "2027-01-11"))
        assertNull(Reminders.text(ReminderType.BILL.code(9), ledger, settings, "2027-01-11"))
        assertEquals("오늘 쓴 돈 4,000원", Reminders.text(ReminderType.EVENING.code(), ledger, settings, today)?.title)
        assertNull(Reminders.text(ReminderType.NEW_DAY.code(), ledger, settings, today))
    }

    @Test
    fun theQuietNoticeSaysWhatIsLeft() {
        val e = ledger.entries.single()
        assertEquals(ReminderText("스타벅스 4,000원", "오늘 10,000원 남았어요"), RecordedNotice.text(Recorded.Added(e), ledger, today))
        assertEquals("적어 두고 용돈에서는 빼지 않았어요", RecordedNotice.text(Recorded.Added(e.copy(counted = false)), ledger, today).body)
        assertEquals("오늘 몫보다 6,000원 더 썼어요", RecordedNotice.text(Recorded.Added(e), ledger.copy(entries = listOf(e.copy(amount = 20_000))), today).body)
        assertEquals("스타벅스 4,000원 취소", RecordedNotice.text(Recorded.Cancelled(e), ledger, today).title)
    }

    private fun extras(build: NotificationCompat.Builder.() -> Unit): Bundle = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_notification).apply(build).build().extras

    @Test
    fun takesTheTextOutOfEachKindOfNotification() {
        val a = "신한카드(1234)승인 1,000원 12/30 10:00 가"
        val b = "신한카드(1234)승인 2,000원 12/30 11:00 나"
        assertEquals(listOf(a), NoticeText.of(extras { setContentTitle("1544-7200").setContentText(a) }))
        assertEquals("긴 글이 있으면 그쪽을 읽는다", listOf(a), NoticeText.of(extras { setContentText("신한카드…").setStyle(NotificationCompat.BigTextStyle().bigText(a)) }))
        assertEquals("제목에만 카드 이름이 있을 때", listOf("토스뱅크 체크카드\n5,000원 결제 | 스타벅스"), NoticeText.of(extras { setContentTitle("토스뱅크 체크카드").setContentText("5,000원 결제 | 스타벅스") }))
        val sender = Person.Builder().setName("1544-7200").build()
        assertEquals(listOf(a, b), NoticeText.of(extras { setStyle(NotificationCompat.MessagingStyle(sender).addMessage(a, 1, sender).addMessage(b, 2, sender)) }))
        assertEquals(1, NoticeText.of(Bundle()).size)
        assertEquals(0, Notification().flags)
    }

    private fun widget(ledger: Ledger, settings: Settings = Settings()): List<String> {
        val view = PocketWidget.views(context, ledger, settings, today).apply(LayoutInflater.from(context).context, FrameLayout(context))
        return listOf(R.id.widget_label, R.id.widget_amount, R.id.widget_note).map { view.findViewById<TextView>(it).text.toString() }
    }

    @Test
    fun theWidgetShowsTodayAndHidesItWhenLocked() {
        assertEquals(listOf("오늘 쓸 수 있는 돈", "10,000원", "남은 용돈 10,000원 · 1일"), widget(ledger))
        assertEquals("잠겨 있어요", widget(ledger, Settings(appLock = true))[1])
        assertEquals("용돈을 정해 주세요", widget(Ledger())[1])
        assertEquals("오늘 더 쓴 돈", widget(ledger.copy(budgets = listOf(Budget("2026-12-01", 3_000))))[0])
    }
}
