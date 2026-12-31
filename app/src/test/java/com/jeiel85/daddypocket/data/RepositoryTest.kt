package com.jeiel85.daddypocket.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeiel85.daddypocket.domain.BackupFormatException
import com.jeiel85.daddypocket.domain.BackupJson
import com.jeiel85.daddypocket.domain.Csv
import com.jeiel85.daddypocket.domain.Days
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
    private val repository = PocketRepository(db)
    private val today = "2026-12-30"
    private val noon = Days.at(today, "12:31")
    private val sms = "com.sms"
    private val bank = "com.bank"
    private val card = "[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)12/30 12:31 스타벅스 누적523,000원"

    @After fun close() = db.close()

    private fun receive(app: String, text: String, at: Long = noon, day: String = today) = runBlocking { repository.record(app, text, at, day) }
    private fun ledger() = runBlocking { repository.snapshot() }

    @Test
    fun aCardMessageBecomesARecordAndACard() {
        val added = receive(sms, card) as Recorded.Added
        assertEquals(Card(1, "신한카드", digits = "1234"), ledger().cards.single())
        assertEquals(listOf(12_500L, "스타벅스", "카페", 1L, true, false, today), added.entry.run { listOf(amount, place, category, cardId, counted, seen, date) })
        assertEquals(added.entry, ledger().entries.single())
        assertNull("같은 알림이 다시 떠도 적지 않는다", receive(sms, card, noon + 5_000))
        assertEquals(1, ledger().entries.size)
    }

    @Test
    fun oneDeletedRecordDoesNotComeBack() = runBlocking {
        repository.delete((receive(sms, card) as Recorded.Added).entry)
        assertNull(receive(sms, card))
        assertTrue(ledger().entries.isEmpty())
    }

    @Test
    fun severalNoticesOfOnePaymentAreOneRecord() {
        receive("com.pay", "네이버페이 12,500원 결제 완료")
        assertTrue("뒤에 온 알림이 가게와 카드를 채운다", receive(sms, card, noon + 20_000) is Recorded.Merged)
        assertNull(receive(bank, "[신한은행] 12/30 12:31 출금 12,500원 스타벅스 잔액 1,000,000원", noon + 40_000))
        ledger().entries.single().run { assertEquals(listOf("스타벅스", "카페", 1L, true), listOf(place, category, cardId, counted)) }
    }

    @Test
    fun aWithdrawalThatTurnsOutToBeACardPaymentCounts() {
        receive(sms, "[신한은행] 12/30 12:31 출금 12,500원 스타벅스 잔액 1,000,000원")
        assertEquals(false to Method.TRANSFER, ledger().entries.single().run { counted to method })
        assertTrue("용돈에서 빠지게 바뀌었으니 알려야 한다", receive(sms, card.replace("신한카드", "신한체크"), noon + 1_000) is Recorded.Merged)
        assertEquals(true to Method.CARD, ledger().entries.single().run { counted to method })
    }

    @Test
    fun twoCoffeesAreTwoRecords() {
        receive(sms, card)
        assertTrue(receive(sms, card.replace("12:31", "12:35").replace("523,000", "535,500"), noon + 240_000) is Recorded.Added)
        assertEquals(2, ledger().entries.size)
    }

    @Test
    fun aNoticeWithoutATimeIsReadAgainTheNextDay() {
        val text = "토스뱅크 체크카드\n5,000원 결제 | 스타벅스"
        receive(bank, text)
        assertNull(receive(bank, text))
        assertTrue(receive(bank, text, noon + 86_400_000, "2026-12-31") is Recorded.Added)
    }

    @Test
    fun whatWasJustWrittenByHandIsNotWrittenTwice() = runBlocking {
        repository.save(Entry(date = today, amount = 12_500, category = "간식", createdAt = noon + 30_000))
        assertTrue(receive(sms, card) is Recorded.Merged)
        ledger().entries.single().run { assertEquals(listOf("간식", "스타벅스", 1L, Method.CARD), listOf(category, place, cardId, method)) }
    }

    @Test
    fun cancellationsAreTakenOut() {
        receive(sms, card)
        val cancel = "[Web발신]\n신한카드(1234)승인취소 홍*동 12,500원 12/30 13:00 스타벅스"
        assertTrue(receive(sms, cancel, noon + 1_800_000) is Recorded.Cancelled)
        assertTrue(ledger().entries.single().cancelled)
        assertNull("적은 적 없는 결제의 취소는 넘긴다", receive(sms, cancel.replace("13:00", "13:01"), noon + 1_900_000))
    }

    @Test
    fun partOfAPaymentCanBeGivenBack() {
        receive(sms, card)
        receive(sms, "[Web발신]\n신한카드(1234)승인취소 홍*동 4,500원 12/30 13:00 스타벅스", noon + 1_800_000)
        val (back, bought) = ledger().entries
        assertEquals(listOf(true, 4_500L, 1L, false), listOf(back.income, back.amount, back.cardId, bought.cancelled))
    }

    @Test
    fun aRefundToldByTwoAppsIsGivenBackOnce() {
        receive(sms, card)
        receive(sms, "[Web발신]\n신한카드(1234)승인취소 홍*동 4,500원 12/30 13:00 스타벅스", noon + 1_800_000)
        assertNull(receive("com.shinhan", "신한카드\n승인취소 4,500원 스타벅스", noon + 1_830_000))
        assertEquals(listOf(4_500L), ledger().entries.filter { it.income }.map { it.amount })
    }

    @Test
    fun aCancellationToldByTwoAppsTakesOutOneOfTwoSamePayments() {
        receive(sms, card)
        receive(sms, card.replace("12:31", "12:50"), noon + 1_140_000)
        assertTrue(receive(sms, "[Web발신]\n신한카드(1234)승인취소 홍*동 12,500원 12/30 13:00 스타벅스", noon + 1_800_000) is Recorded.Cancelled)
        assertNull(receive("com.shinhan", "신한카드\n승인취소 12,500원 스타벅스", noon + 1_830_000))
        assertEquals(1, ledger().entries.count { it.cancelled })
        // 정말로 둘 다 취소했다면 같은 앱이 두 번 알린다.
        assertTrue(receive(sms, "[Web발신]\n신한카드(1234)승인취소 홍*동 12,500원 12/30 13:02 스타벅스", noon + 1_920_000) is Recorded.Cancelled)
        assertEquals(2, ledger().entries.count { it.cancelled })
    }

    @Test
    fun theSamePlaceIsWrittenAsLastTime() = runBlocking {
        val first = (receive(sms, card) as Recorded.Added).entry
        repository.save(first.copy(category = "회의", counted = false))
        val second = receive(sms, card.replace("12/30", "12/31"), noon + 86_400_000, "2026-12-31") as Recorded.Added
        assertEquals("회의" to false, second.entry.run { category to counted })
    }

    @Test
    fun cardsOfOneIssuerAreToldApart() = runBlocking {
        repository.save(Card(name = "국민카드", payDay = 14))
        receive(sms, "[Web발신]\nKB국민카드1234승인\n12,500원 일시불\n12/30 12:31\n가")
        assertEquals("번호 없던 카드에 번호가 붙는다", listOf("국민카드" to "1234"), ledger().cards.map { it.name to it.digits })
        receive(sms, "[Web발신]\nKB국민카드5678승인\n1,500원 일시불\n12/30 12:31\n나")
        receive(sms, "[Web발신]\nKB국민체크9999승인\n2,500원\n12/30 12:31\n다")
        assertEquals(listOf(Triple("국민카드", "1234", true), Triple("KB국민카드", "5678", true), Triple("KB국민 체크카드", "9999", false)), ledger().cards.map { Triple(it.name, it.digits, it.credit) })
    }

    @Test
    fun foreignPaymentsAskForTheAmountOnce() {
        val text = "[Web발신]\n신한카드(1234)해외승인 홍*동 USD 12.50 12/30 18:32 OPENAI"
        assertEquals("USD 12.50", (receive(sms, text) as Recorded.Foreign).price)
        assertNull(receive(sms, text))
        assertTrue(ledger().entries.isEmpty())
    }

    @Test
    fun fixedCostsAreWrittenOnTheirDayOnce() = runBlocking {
        repository.save(Fixed(title = "월세", amount = 300_000, day = 31, doneUntil = "2026-10-15"))
        assertEquals(2, repository.recordFixed("2026-12-30", noon))
        assertEquals(0, repository.recordFixed("2026-12-30", noon))
        assertEquals(1, repository.recordFixed("2026-12-31", noon))
        assertEquals(listOf("2026-12-31", "2026-11-30", "2026-10-31"), ledger().entries.map { it.date })
        repository.delete(ledger().entries.first())
        assertEquals("지운 것은 다시 적지 않는다", 0, repository.recordFixed("2026-12-31", noon))
    }

    @Test
    fun aFixedCostPaidByCardIsOneRecord() = runBlocking {
        repository.save(Fixed(title = "넷플릭스", amount = 17_000, category = "구독", day = 30, doneUntil = "2026-12-01"))
        val notice = "[Web발신]\n신한카드(1234)승인 17,000원(일시불)12/28 03:00 NETFLIX"
        receive(sms, notice, noon - 2 * 86_400_000, "2026-12-28")
        assertEquals("알림이 먼저 온 때", 0, repository.recordFixed(today, noon))
        assertEquals(1L, ledger().entries.single().fixedId)

        repository.recordFixed("2027-01-30", noon)
        assertEquals(2, ledger().entries.size)
        assertTrue("고정비가 먼저 적힌 때", receive(sms, notice.replace("12/28", "01/31"), Days.at("2027-01-31", "03:00"), "2027-01-31") is Recorded.Merged)
        assertEquals(2, ledger().entries.size)
        // 이미 이은 고정비에 또 붙지 않는다.
        assertTrue(receive(sms, notice.replace("12/28 03:00", "02/01 09:00"), Days.at("2027-02-01", "09:00"), "2027-02-01") is Recorded.Added)
    }

    @Test
    fun changingThePlanKeepsThePast() = runBlocking {
        repository.savePlan(300_000, 1, false, "2026-11-15")
        repository.savePlan(400_000, 1, true, today)
        assertEquals(listOf(Budget("2026-11-01", 300_000), Budget("2026-12-01", 400_000)) to "2026-12-01", ledger().run { budgets to plan.carryFrom })
        repository.savePlan(500_000, 25, true, today)
        assertEquals(500_000L, com.jeiel85.daddypocket.domain.Pocket(ledger(), today).run { budget(cycle) })
        repository.savePlan(500_000, 10, false, today)
        assertEquals(listOf("2026-11-01", "2026-12-01", "2026-12-10"), ledger().budgets.map { it.from })
    }

    @Test
    fun deletingACardKeepsItsRecordsAndCanBeUndone() = runBlocking {
        receive(sms, card)
        val before = ledger()
        repository.delete(before.cards.single())
        assertEquals(null to 0, ledger().run { entries.single().cardId to cards.size })
        repository.restore(before.cards.single(), listOf(1), emptyList())
        assertEquals(before, ledger())
    }

    @Test
    fun aBackupComesBackWhole() = runBlocking {
        receive(sms, card)
        repository.save(Fixed(title = "월세, \"본가\"", amount = 300_000, day = 31, cardId = 1, doneUntil = "2026-10-15"))
        repository.savePlan(400_000, 25, true, today)
        val before = ledger()
        val file = BackupJson.write(before, noon)
        repository.replaceAll(Ledger())
        assertTrue(ledger().isEmpty)
        repository.replaceAll(BackupJson.read(file))
        assertEquals(before, ledger())
        listOf("{}", "글", file.replace("\"months\":1", "\"months\":0"), file.replace("daddypocket", "other"), file.replace("\"cardId\":1", "\"cardId\":77")).forEach { bad ->
            assertThrows(bad.take(20), BackupFormatException::class.java) { BackupJson.read(bad) }
        }
        val csv = Csv.write(before.copy(entries = before.entries + Entry(2, "2026-12-29", 1, place = "=1+1", memo = "가,나")))
        assertTrue(csv, "2026-12-30,쓴 돈,12500,카페,스타벅스,신한카드,,예,,\r\n" in csv && "'=1+1" in csv && "\"가,나\"" in csv)
    }
}
