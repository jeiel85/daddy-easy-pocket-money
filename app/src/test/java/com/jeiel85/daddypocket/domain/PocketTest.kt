package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Plan
import com.jeiel85.daddypocket.data.Source
import org.junit.Assert.assertEquals
import org.junit.Test

class PocketTest {
    private fun ledger(vararg entries: Entry, fixed: List<Fixed> = emptyList(), plan: Plan = Plan(), budgets: List<Budget> = listOf(Budget("2026-11-01", 310_000))) =
        Ledger(entries.toList(), fixed = fixed, budgets = budgets, plan = plan)

    @Test
    fun aCycleRunsFromPaydayToTheDayBeforeTheNext() {
        assertEquals(Cycle("2026-12-25", "2027-01-24"), Cycles.of("2026-12-31", 25))
        assertEquals(Cycle("2026-11-25", "2026-12-24"), Cycles.of("2026-12-24", 25))
        // 31일에 받는 사람의 2월은 말일에 시작한다.
        assertEquals(Cycle("2027-02-28", "2027-03-30"), Cycles.of("2027-03-01", 31))
        assertEquals(Cycle("2027-01-31", "2027-02-27"), Cycles.of("2027-02-27", 31))
    }

    @Test
    fun everyDayBelongsToExactlyOneCycle() {
        for (day in 1..31) {
            var date = "2026-01-01"
            var cycle = Cycles.of(date, day)
            repeat(800) {
                val c = Cycles.of(date, day)
                assert(date in c)
                if (c != cycle) { assertEquals(Days.plus(cycle.end, 1), c.start); assertEquals(cycle, Cycles.before(c, day)); cycle = c }
                date = Days.plus(date, 1)
            }
        }
    }

    @Test
    fun dividesWhatIsLeftOverTheRemainingDays() {
        // 31일 동안 31만 원. 21일 아침까지 20만 원을 썼으면 11일에 11만 원이 남는다.
        val pocket = Pocket(ledger(Entry(1, "2026-12-05", 200_000), Entry(2, "2026-12-21", 4_000)), "2026-12-21")
        val today = pocket.today()
        assertEquals("11 10000 4000 6000 10600", today.run { "$daysLeft $allowance $spent $left $fromTomorrow" })
    }

    @Test
    fun overspendingTodayIsSharedByTheDaysThatRemain() {
        val today = Pocket(ledger(Entry(1, "2026-12-05", 200_000), Entry(2, "2026-12-21", 60_000)), "2026-12-21").today()
        assertEquals(-50_000L to 5_000L, today.left to today.fromTomorrow)
        assertEquals(null, Pocket(ledger(), "2026-12-31").today().fromTomorrow)
        // 받은 돈을 다 넘겨 쓰면 하루치는 음수가 아니라 0이다.
        assertEquals(0L, Pocket(ledger(Entry(1, "2026-12-05", 400_000)), "2026-12-21").today().allowance)
    }

    @Test
    fun moneyThatIsNotMineAndCancelledPaymentsDoNotCount() {
        val pocket = Pocket(ledger(Entry(1, "2026-12-05", 90_000, counted = false), Entry(2, "2026-12-06", 80_000, cancelled = true), Entry(3, "2026-12-07", 10_000, income = true)), "2026-12-31")
        assertEquals(320_000L, pocket.today().sum.left)
        assertEquals(listOf(0L, 10_000L), pocket.sum(pocket.cycle).run { listOf(spent, income) })
    }

    @Test
    fun instalmentsAreSpreadOverMonthsAndAddUp() {
        val e = Entry(1, "2026-12-31", 100_000, months = 3)
        assertEquals(listOf("2026-12-31" to 33_334L, "2027-01-31" to 33_333L, "2027-02-28" to 33_333L), Shares.of(e).map { it.date to it.amount })
        assertEquals(33_334L, Pocket(ledger(e), "2026-12-31").today().spent)
        // 지난달에 산 할부의 이달 몫은 오늘 쓴 돈이 아니다.
        val next = Pocket(ledger(e), "2027-01-31")
        assertEquals(0L to 33_333L, next.today().spent to next.today().sum.spent)
    }

    @Test
    fun fixedCostsAreSetAsideBeforeTheyGoOut() {
        val phone = Fixed(1, "휴대폰 요금", 65_000, day = 25, doneUntil = "2026-12-10")
        val pocket = Pocket(ledger(fixed = listOf(phone)), "2026-12-11")
        assertEquals(65_000L to 245_000L, pocket.today().sum.run { reserved to left })
        // 카드 알림으로 먼저 적혔으면 두 번 떼지 않는다.
        val paid = Entry(1, "2026-12-23", 65_000, source = Source.NOTICE)
        assertEquals(0L to 245_000L, Pocket(ledger(paid, fixed = listOf(phone)), "2026-12-24").today().sum.run { reserved to left })
        // 고정비로 적힌 돈은 오늘 몫을 깎지 않는다.
        val recorded = Entry(1, "2026-12-25", 65_000, source = Source.FIXED, fixedId = 1)
        val that = Pocket(ledger(recorded, fixed = listOf(phone.copy(doneUntil = "2026-12-25"))), "2026-12-25").today()
        assertEquals(0L to that.allowance, that.spent to that.left)
        assertEquals(0L, Pocket(ledger(fixed = listOf(phone.copy(active = false))), "2026-12-11").today().sum.reserved)
    }

    @Test
    fun leftoversCarryOverOnlyWhenAsked() {
        val spent = Entry(1, "2026-11-10", 300_000)
        assertEquals(310_000L, Pocket(ledger(spent), "2026-12-31").today().sum.left)
        assertEquals(320_000L, Pocket(ledger(spent, plan = Plan(carryFrom = "2026-11-01")), "2026-12-31").today().sum.left)
        assertEquals(-10_000L, Pocket(ledger(spent.copy(amount = 320_000), plan = Plan(carryFrom = "2026-11-01")), "2026-12-31").today().sum.carried)
    }

    @Test
    fun pastCyclesKeepTheirOwnBudget() {
        val pocket = Pocket(ledger(budgets = listOf(Budget("2026-10-01", 300_000), Budget("2026-12-01", 400_000))), "2026-12-31")
        assertEquals(listOf(null, 300_000L, 300_000L, 400_000L), listOf("2026-09-05", "2026-10-05", "2026-11-05", "2026-12-05").map { pocket.budget(Cycles.of(it, 1)) })
    }

    @Test
    fun billsFollowEachIssuersPeriod() {
        fun period(name: String, day: Int, month: String = "2027-01", shift: Int = 0) = Bills.bill(Card(1, name, payDay = day, shift = shift), month, emptyList()).run { from to to }
        assertEquals("2026-12-01" to "2026-12-31", period("신한카드", 14))
        assertEquals("2026-12-12" to "2027-01-11", period("신한카드", 25))
        assertEquals("2026-11-18" to "2026-12-17", period("신한카드", 1))
        assertEquals("2026-12-01" to "2026-12-31", period("현대카드", 12))
        assertEquals("2026-12-14" to "2027-01-13", period("현대카드", 25))
        assertEquals("2026-12-13" to "2027-01-12", period("하나카드", 25))
        assertEquals("2026-12-01" to "2026-12-31", period("IBK기업은행 카드", 15))
        assertEquals("2026-12-02" to "2027-01-01", period("신한카드", 14, shift = 1))
    }

    @Test
    fun everyPurchaseIsBilledOnce() {
        for (name in listOf("신한카드", "현대카드", "하나카드")) for (day in 1..31) for (shift in listOf(-3, 0, 3)) {
            val card = Card(1, name, payDay = day, shift = shift)
            var date = "2026-01-01"
            repeat(400) {
                val e = Entry(1, date, 1_000, method = Method.CARD, cardId = 1)
                val month = Bills.billMonth(card, date)
                val billed = (-2..3).map { Bills.bill(card, Cycles.month("$month-01", it), listOf(e)) }.filter { it.amount > 0 }
                assertEquals("$name $day $shift $date", 1, billed.size)
                assert(date >= billed[0].from && date <= billed[0].to) { "$name $day $shift $date ${billed[0].from}~${billed[0].to}" }
                date = Days.plus(date, 1)
            }
        }
    }

    @Test
    fun billsAddInstalmentsAndSubtractRefunds() {
        val card = Card(1, "신한카드", payDay = 14)
        val entries = listOf(
            Entry(1, "2026-12-03", 30_000, cardId = 1), Entry(2, "2026-11-20", 90_000, cardId = 1, months = 3), Entry(3, "2026-12-20", 5_000, income = true, cardId = 1),
            Entry(4, "2026-12-21", 70_000, cardId = 1, cancelled = true), Entry(5, "2026-12-22", 80_000, cardId = 2),
            // 용돈이 아닌 돈도 카드값에는 들어간다.
            Entry(6, "2026-12-23", 1_000, cardId = 1, counted = false),
        )
        assertEquals("2027-01-14" to 56_000L, Bills.next(card, "2026-12-31", entries)!!.run { payDate to amount })
        assertEquals("2027-02-14" to 30_000L, Bills.next(card, "2026-12-31", entries, 1)!!.run { payDate to amount })
        assertEquals("2027-01-14", Bills.next(card, "2027-01-14", entries)!!.payDate)
        assertEquals("2027-02-14", Bills.next(card, "2027-01-15", entries)!!.payDate)
    }
}
