package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Source

data class OldBudget(val month: String, val amount: Long)
data class OldExpense(val id: Long, val amount: Long, val category: String, val paymentType: String, val cardId: Long?, val memo: String, val date: String, val createdAt: Long)
data class OldCard(val id: Long, val name: String, val paymentDay: Int, val isActive: Boolean)
data class OldFixed(val id: Long, val title: String, val amount: Long, val category: String, val paymentDay: Int, val isActive: Boolean, val autoApply: Boolean)

/** 1.0의 장부를 지금 모양으로 바꾼다. 지출은 한 건도 버리지 않는다. */
data class OldPocket(val budgets: List<OldBudget>, val expenses: List<OldExpense>, val cards: List<OldCard>, val fixed: List<OldFixed>) {
    fun convert(today: String): Ledger {
        val used = expenses.mapNotNull { it.cardId }.toSet()
        // 1.0은 처음 열 때 견본 카드 네 장을 넣었다. 하나도 손대지 않았고 쓴 적도 없으면 내 카드가 아니다.
        val untouched = cards.map { it.name to it.paymentDay }.toSet() == SAMPLE_CARDS && used.isEmpty()
        val kept = if (untouched) emptyList() else cards
        val checkOnly = expenses.filter { it.cardId != null }.groupBy { it.cardId }.filterValues { list -> list.all { it.paymentType == "CHECK_CARD" } }.keys
        val ids = kept.map { it.id }.toSet()
        return Ledger(
            entries = expenses.map { e ->
                val title = e.memo.removePrefix(FIXED_MARK).trim()
                val from = if (e.memo.startsWith(FIXED_MARK)) fixed.firstOrNull { it.title == title } else null
                Entry(
                    id = e.id, date = if (DateInput.isValid(e.date)) e.date else clip(e.date) ?: Days.ofMillis(e.createdAt), amount = e.amount.coerceAtLeast(0), place = title, category = e.category,
                    method = when (e.paymentType) { "CASH" -> Method.CASH; "TRANSFER" -> Method.TRANSFER; else -> Method.CARD },
                    cardId = e.cardId?.takeIf { it in ids }, source = if (e.memo.startsWith(FIXED_MARK)) Source.FIXED else Source.MANUAL, fixedId = from?.id, createdAt = e.createdAt,
                )
            },
            cards = kept.map { Card(it.id, it.name, credit = it.id !in checkOnly, payDay = it.paymentDay.coerceIn(0, 31)) },
            fixed = fixed.map { f ->
                // 1.0은 그달을 열면 한 달 치를 미리 적었다. 이미 적은 달의 끝까지는 다시 적지 않는다.
                val last = expenses.filter { it.memo == "$FIXED_MARK ${f.title}" }.maxOfOrNull { it.date.take(7) }?.takeIf { DateInput.isValid("$it-01") }
                val done = last?.let { Cycles.dayIn(it, 31) } ?: Days.plus(today, -1)
                Fixed(f.id, f.title, f.amount.coerceAtLeast(0), f.category, f.paymentDay.coerceIn(1, 31), active = f.isActive && f.autoApply, doneUntil = done)
            },
            budgets = budgets.filter { DateInput.isValid("${it.month}-01") }.map { Budget("${it.month}-01", it.amount.coerceAtLeast(0)) },
        )
    }

    /** 1.0의 고정비는 2월 31일처럼 없는 날짜로 적히기도 했다. */
    private fun clip(date: String): String? = Regex("""(\d{4}-\d{2})-(\d{2})""").matchEntire(date)?.destructured?.let { (month, day) -> if (DateInput.isValid("$month-01")) Cycles.dayIn(month, day.toInt()) else null }

    private companion object {
        const val FIXED_MARK = "[고정비]"
        val SAMPLE_CARDS = setOf("국민카드" to 14, "신한카드" to 25, "삼성카드" to 10, "현대카드" to 12)
    }
}
