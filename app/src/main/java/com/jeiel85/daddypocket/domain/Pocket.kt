package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Source
import kotlin.math.abs

/** 용돈을 받은 날부터 다음에 받기 전날까지. */
data class Cycle(val start: String, val end: String) {
    val days: Int get() = Days.between(start, end) + 1
    operator fun contains(date: String) = date in start..end
}

object Cycles {
    /** 그달의 [day]일. 없으면 말일. */
    fun dayIn(month: String, day: Int): String {
        val (y, m) = month.split("-").map { it.toInt() }
        return Days.format(y, m, day.coerceIn(1, DateInput.daysInMonth(y, m)))
    }

    fun month(date: String, plus: Int = 0): String = Days.plusMonths(date.take(7) + "-01", plus).take(7)

    fun of(date: String, startDay: Int): Cycle {
        val here = dayIn(date.take(7), startDay)
        val start = if (here <= date) here else dayIn(month(date, -1), startDay)
        return Cycle(start, Days.plus(dayIn(month(start, 1), startDay), -1))
    }

    fun before(cycle: Cycle, startDay: Int) = of(Days.plus(cycle.start, -1), startDay)
    fun after(cycle: Cycle, startDay: Int) = of(Days.plus(cycle.end, 1), startDay)
}

/** 셈에 넣을 한 몫. 할부는 달마다 한 몫씩 나뉜다. */
data class Share(val date: String, val amount: Long, val entry: Entry)

object Shares {
    /** [index]번째 달의 몫(0부터). 나누어떨어지지 않는 돈은 첫 달에 낸다. */
    fun amount(entry: Entry, index: Int): Long {
        val each = entry.amount / entry.months
        return if (index == 0) entry.amount - each * (entry.months - 1) else each
    }

    fun of(entry: Entry): List<Share> =
        if (entry.months <= 1) listOf(Share(entry.date, entry.amount, entry))
        else List(entry.months) { Share(Days.plusMonths(entry.date, it), amount(entry, it), entry) }
}

/** 한 번의 용돈 기간을 센 결과. */
class Sum(val cycle: Cycle, val budget: Long?, val carried: Long, val income: Long, val spent: Long, val reserved: Long) {
    /** 받은 돈 모두. */
    val total: Long get() = (budget ?: 0) + carried + income
    /** 아직 안 나간 고정비까지 뺀, 마음대로 써도 되는 돈. */
    val left: Long get() = total - spent - reserved
}

/** 오늘 쓸 수 있는 돈. */
data class Today(
    val sum: Sum,
    /** 오늘을 넣어 남은 날. */
    val daysLeft: Int,
    /** 오늘 몫. */
    val allowance: Long,
    /** 오늘 몫에서 빠진 돈. 매달 나가는 돈은 이미 따로 떼어 두었으므로 넣지 않는다. */
    val spent: Long,
    /** 남은 날에 하루씩 쓸 수 있는 돈. 마지막 날이면 null. */
    val fromTomorrow: Long?,
) {
    val left: Long get() = allowance - spent
}

/** 장부와 오늘 날짜로 화면에 보일 모든 셈을 한다. */
class Pocket(val ledger: Ledger, val today: String) {
    val startDay = ledger.plan.startDay
    val cards = ledger.cards.associateBy { it.id }
    val cycle = Cycles.of(today, startDay)
    val unseen = ledger.entries.filter { !it.seen }
    private val live = ledger.entries.filter { !it.cancelled }
    private val spending = live.filter { it.counted && !it.income }.flatMap(Shares::of).sortedBy { it.date }
    private val income = live.filter { it.counted && it.income }

    val hasBudget: Boolean get() = ledger.budgets.isNotEmpty()

    fun budget(cycle: Cycle): Long? = ledger.budgets.lastOrNull { it.from <= cycle.end }?.amount

    fun spendingIn(cycle: Cycle): List<Share> = spending.filter { it.date in cycle }

    fun sum(cycle: Cycle): Sum = Sum(cycle, budget(cycle), carriedInto(cycle), incomeIn(cycle), spendingIn(cycle).sumOf { it.amount }, reservedIn(cycle).sumOf { it.second.amount })

    private fun incomeIn(cycle: Cycle) = income.filter { it.date in cycle }.sumOf { it.amount }

    /** 앞 기간들에서 넘어온 돈. 모자랐으면 음수. */
    private fun carriedInto(cycle: Cycle): Long {
        val from = ledger.plan.carryFrom
        if (from.isEmpty()) return 0
        var carried = 0L
        var c = Cycles.of(from, startDay)
        while (c.start < cycle.start) {
            carried += (budget(c) ?: 0) + incomeIn(c) - spendingIn(c).sumOf { it.amount }
            c = Cycles.after(c, startDay)
        }
        return carried
    }

    /** 이 기간에 나갈 예정인 고정비. 이미 적힌 것과 카드 알림으로 먼저 적힌 것은 뺀다. */
    fun reservedIn(cycle: Cycle): List<Pair<String, Fixed>> = ledger.fixed.filter { it.active && it.counted }.flatMap { f ->
        FixedBook.dates(f, cycle.end).filter { it in cycle && FixedBook.alreadyPaid(live, f, it) == null }.map { it to f }
    }.sortedBy { it.first }

    fun today(): Today {
        val sum = sum(cycle)
        val spent = spending.filter { it.date == today && it.entry.date == today && it.entry.fixedId == null }.sumOf { it.amount }
        val daysLeft = Days.between(today, cycle.end) + 1
        // 백 원 아래는 버린다. 버린 돈은 다음 날 몫으로 다시 나뉜다.
        fun perDay(money: Long, days: Int) = (money / days).coerceAtLeast(0) / 100 * 100
        return Today(sum, daysLeft, perDay(sum.left + spent, daysLeft), spent, if (daysLeft > 1) perDay(sum.left, daysLeft - 1) else null)
    }

    /** 기간의 날마다 용돈에서 쓴 돈. */
    fun days(cycle: Cycle): List<Pair<String, Long>> {
        val by = spendingIn(cycle).groupBy { it.date }
        return List(cycle.days) { i -> Days.plus(cycle.start, i).let { day -> day to by[day].orEmpty().sumOf { it.amount } } }
    }

    fun entriesIn(cycle: Cycle): List<Entry> = ledger.entries.filter { it.date in cycle }

    /** 분류마다 쓴 돈을 큰 것부터. */
    fun categories(cycle: Cycle): List<Pair<String, Long>> =
        spendingIn(cycle).groupBy { it.entry.category.ifBlank { Categories.OTHER } }.map { (name, shares) -> name to shares.sumOf { it.amount } }.sortedByDescending { it.second }

    /** 기록이나 용돈이 있는 첫 기간의 시작. */
    val firstDay: String get() = (ledger.entries.map { it.date } + ledger.budgets.map { it.from }).filter { it <= today }.minOrNull() ?: today

    /** 자주 쓴 곳. 많이 쓴 차례로 준다. */
    val places: List<String> by lazy { live.asSequence().filter { it.place.isNotBlank() && !it.income }.take(300).groupingBy { it.place }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(6) }
}

/** 매달 나가는 돈을 언제 적을지. */
object FixedBook {
    /** 카드 알림과 고정비가 같은 지출인지 볼 때 서로 떨어져도 되는 날수. */
    private const val NEAR = 5

    /** 아직 적지 않은 날 가운데 [until]까지 온 것. */
    fun dates(fixed: Fixed, until: String): List<String> {
        val from = Days.plus(fixed.doneUntil, 1)
        if (from > until) return emptyList()
        return generateSequence(from.take(7)) { Cycles.month("$it-01", 1) }.takeWhile { it <= until.take(7) }
            .map { Cycles.dayIn(it, fixed.day) }.filter { it in from..until }.toList()
    }

    /** 이미 다른 길로 적힌 같은 지출. */
    fun alreadyPaid(entries: List<Entry>, fixed: Fixed, date: String): Entry? =
        entries.firstOrNull { !it.income && !it.cancelled && it.source == Source.NOTICE && it.fixedId == null && it.amount == fixed.amount && abs(Days.between(it.date, date)) <= NEAR }

    /** 방금 읽은 알림이 이미 적어 둔 고정비인가. */
    fun recorded(entries: List<Entry>, amount: Long, date: String): Entry? =
        entries.firstOrNull { it.source == Source.FIXED && !it.cancelled && it.amount == amount && it.app.isEmpty() && abs(Days.between(it.date, date)) <= NEAR }
}
