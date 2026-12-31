package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Ledger

object Csv {
    /** 엑셀(한국어 Windows)이 UTF-8로 읽도록 파일 맨 앞에 붙인다. */
    const val BOM = "\uFEFF"

    val HEADER = listOf("날짜", "구분", "금액(원)", "분류", "쓴 곳", "결제", "할부(개월)", "용돈에서 뺌", "취소됨", "메모")

    fun write(ledger: Ledger): String {
        val cards = ledger.cards.associateBy { it.id }
        val rows = ledger.entries.sortedWith(compareBy({ it.date }, { it.id })).map { e ->
            listOf(
                e.date, if (e.income) "들어온 돈" else "쓴 돈", e.amount.toString(), e.category, e.place, cards[e.cardId]?.name ?: e.method.label,
                if (e.months > 1) e.months.toString() else "", if (e.counted) "예" else "아니요", if (e.cancelled) "예" else "", e.memo,
            )
        }
        return BOM + (listOf(HEADER) + rows).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",", transform = ::quote) }
    }

    /** 쉼표·따옴표·줄바꿈은 RFC 4180대로 감싼다. 엑셀이 수식으로 실행할 수 있는 글자로 시작하면 앞에 '를 붙인다. */
    fun quote(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
