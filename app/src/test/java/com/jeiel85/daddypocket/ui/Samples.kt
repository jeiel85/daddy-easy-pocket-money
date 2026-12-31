package com.jeiel85.daddypocket.ui

import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Plan
import com.jeiel85.daddypocket.data.Source

/** 화면 그림에 쓰는 지어낸 장부. */
object Samples {
    const val TODAY = "2026-12-17"
    private var next = 0L

    private fun e(date: String, amount: Long, place: String, category: String, card: Long? = 1, counted: Boolean = true, seen: Boolean = true, source: Source = Source.NOTICE, months: Int = 1, cancelled: Boolean = false, income: Boolean = false, memo: String = "", fixed: Long? = null) =
        Entry(++next, date, amount, income, place, category, if (card == null) Method.CASH else Method.CARD, card, months, counted, memo, source, if (source == Source.NOTICE) "com.example.messages" else "", fixed, seen, cancelled)

    val cards = listOf(Card(1, "신한카드", payDay = 14, digits = "1234"), Card(2, "KB국민카드", payDay = 25, digits = "5678", counted = false), Card(3, "카카오뱅크 체크카드", credit = false))
    val fixed = listOf(
        Fixed(1, "휴대폰 요금", 59_000, "통신비", 21, Method.CARD, 1, doneUntil = TODAY), Fixed(2, "넷플릭스", 17_000, "구독", 5, Method.CARD, 1, doneUntil = TODAY),
        Fixed(3, "모임 회비", 30_000, "술자리", 28, doneUntil = TODAY), Fixed(4, "헬스장", 55_000, "취미", 10, active = false, doneUntil = TODAY),
    )
    val entries = listOf(
        e("2026-11-02", 48_000, "하늘정육식당", "식비"), e("2026-11-06", 4_500, "스타벅스", "카페"), e("2026-11-09", 62_000, "한마음주유소", "주유"), e("2026-11-13", 73_000, "호프 골목", "술자리"),
        e("2026-11-19", 100_000, "", "경조사", null, source = Source.MANUAL, memo = "김 과장 결혼"), e("2026-11-27", 38_500, "교보문고", "취미"),
        e("2026-12-01", 9_000, "김밥천국", "식비"), e("2026-12-02", 4_500, "스타벅스", "카페"), e("2026-12-03", 186_000, "하이마트", "취미", months = 3), e("2026-12-04", 11_000, "한솥도시락", "식비"),
        e("2026-12-05", 17_000, "넷플릭스", "구독", source = Source.FIXED, fixed = 2), e("2026-12-06", 58_000, "이마트", "쇼핑", 2, counted = false), e("2026-12-07", 9_500, "국수나무", "식비"),
        e("2026-12-08", 12_000, "버거킹", "식비"), e("2026-12-09", 4_500, "스타벅스", "카페"), e("2026-12-10", 47_000, "호프 골목", "술자리"), e("2026-12-11", 20_000, "", "", null, source = Source.MANUAL, income = true, memo = "회식비 나눈 돈"),
        e("2026-12-12", 32_000, "CGV 강남", "취미"), e("2026-12-14", 8_500, "김밥천국", "식비"), e("2026-12-15", 26_000, "올리브영", "쇼핑", cancelled = true), e("2026-12-16", 6_100, "CU 역삼점", "편의점", 3),
        e("2026-12-17", 9_000, "김밥천국", "식비"),
        e("2026-12-17", 4_500, "스타벅스", "카페", seen = false), e("2026-12-17", 43_200, "이마트", "쇼핑", 2, counted = false, seen = false),
    ).sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })

    val ledger = Ledger(entries, cards, fixed, listOf(Budget("2026-11-01", 600_000)), Plan())
}
