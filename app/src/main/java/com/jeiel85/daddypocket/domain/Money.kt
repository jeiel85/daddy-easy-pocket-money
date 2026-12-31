package com.jeiel85.daddypocket.domain

object Money {
    fun grouped(amount: Long): String =
        amount.toString().reversed().chunked(3).joinToString(",").reversed().replace("-,", "-")

    /** "10만원", "12만 5,000원", "1억 2,000만원", "0원". */
    fun short(amount: Long): String {
        if (amount < 0) return "-" + short(-amount)
        if (amount < 10_000) return grouped(amount) + "원"
        val eok = amount / 100_000_000
        val man = amount % 100_000_000 / 10_000
        val rest = amount % 10_000
        val parts = buildList {
            if (eok > 0) add("${grouped(eok)}억")
            if (man > 0) add("${grouped(man)}만")
            if (rest > 0) add(grouped(rest))
        }
        return parts.joinToString(" ") + "원"
    }
}
