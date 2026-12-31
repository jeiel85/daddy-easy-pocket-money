package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry

/** 한 결제일에 나갈 카드값. [items]는 청구되는 몫이고, 돌려받은 돈은 음수다. */
class Bill(val card: Card, val payDate: String, val from: String, val to: String, val items: List<Pair<Entry, Long>>) {
    val amount: Long get() = items.sumOf { it.second }
}

/**
 * 결제일마다 언제부터 언제까지 쓴 돈이 청구되는지 센다. 카드사마다 "지난달 1일부터 말일까지"가 되는 결제일이 다르고,
 * 결제일이 하루 늦어지면 이용 기간도 하루 늦어진다. 카드사가 바꿀 수 있어 카드 설정에서 날수를 고칠 수 있다.
 */
object Bills {
    private val FULL_MONTH_PAY_DAY = listOf("현대" to 12, "하나" to 13, "BC바로" to 13, "비씨바로" to 13, "IBK" to 15, "기업" to 15)

    private fun fullMonthPayDay(card: Card): Int = when {
        "삼성" in card.name && card.payDay == 13 -> 13
        else -> FULL_MONTH_PAY_DAY.firstOrNull { (name, _) -> name in card.name }?.second ?: 14
    }

    /** [month](yyyy-MM)의 결제일. */
    fun payDate(card: Card, month: String): String = Cycles.dayIn(month, card.payDay)

    /** 그 결제일에 청구되는 마지막 날. */
    fun closing(card: Card, month: String): String {
        val gap = card.payDay - fullMonthPayDay(card)
        val previous = Cycles.month("$month-01", -1)
        val day = when {
            gap >= 1 -> Cycles.dayIn(month, gap)
            gap == 0 -> Cycles.dayIn(previous, 31)
            else -> Cycles.dayIn(previous, 30 + gap)
        }
        return Days.plus(day, card.shift)
    }

    /** [date]에 쓴 돈이 처음 청구되는 달. */
    fun billMonth(card: Card, date: String): String {
        var month = Cycles.month(date, -1)
        while (closing(card, month) < date) month = Cycles.month("$month-01", 1)
        return month
    }

    fun bill(card: Card, month: String, entries: List<Entry>): Bill {
        val items = entries.filter { it.cardId == card.id && !it.cancelled }.mapNotNull { e ->
            val index = months(billMonth(card, e.date), month)
            if (index !in 0 until e.months) null else e to Shares.amount(e, index) * if (e.income) -1 else 1
        }
        val from = Days.plus(closing(card, Cycles.month("$month-01", -1)), 1)
        return Bill(card, payDate(card, month), from, closing(card, month), items)
    }

    private fun months(from: String, to: String): Int {
        fun index(month: String) = month.split("-").let { (y, m) -> y.toInt() * 12 + m.toInt() }
        return index(to) - index(from)
    }

    /** 오늘이나 그 뒤에 오는 가장 가까운 결제일의 달. */
    fun nextMonth(card: Card, today: String): String {
        val here = today.take(7)
        return if (payDate(card, here) >= today) here else Cycles.month(today, 1)
    }

    fun next(card: Card, today: String, entries: List<Entry>, ahead: Int = 0): Bill? =
        if (!card.credit || card.payDay == 0) null else bill(card, Cycles.month(nextMonth(card, today) + "-01", ahead), entries)
}
