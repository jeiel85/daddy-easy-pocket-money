package com.jeiel85.daddypocket.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 카드사와 은행이 보내는 글의 모양을 본떠 만든 글로 본다. 실제 문자는 카드사가 바꿀 수 있다. */
class ReceiptParserTest {
    private val today = "2026-12-31"
    private fun read(text: String) = ReceiptParser.parse(text, today)

    private fun check(text: String, amount: Long, place: String, card: String, digits: String = "", date: String = "2026-12-30", months: Int = 1, credit: Boolean = true) {
        assertTrue("결제 알림으로 보지 않음: $text", ReceiptParser.isPayment(text))
        assertEquals(text, listOf(amount, place, card, digits, date, months, credit, false), read(text).run { listOf(this.amount, this.place, this.card, this.digits, this.date, this.months, this.credit, cancelled) })
    }

    @Test
    fun readsApprovalMessagesOfEachShape() {
        check("[Web발신]\n신한카드(1234)승인 홍*동 65,000원(일시불)12/30 18:32 한마음주유소 누적1,234,567원", 65_000, "한마음주유소", "신한카드", "1234")
        check("[Web발신]\nKB국민카드1234승인\n홍*동님\n12,500원 일시불\n12/30 12:31\n스타벅스 강남점\n누적523,000원", 12_500, "스타벅스 강남점", "KB국민카드", "1234")
        check("[Web발신]\n삼성1234승인 홍*동\n12,500원 일시불\n12/30 12:31 현대백화점\n누적523,000원", 12_500, "현대백화점", "삼성카드", "1234")
        check("[Web발신]\n현대카드 M 승인\n홍*동\n360,000원 3개월\n12/30 12:31\n하이마트\n누적523,000원", 360_000, "하이마트", "현대카드", months = 3)
        check("[Web발신]\n[일시불.승인(1234)]12/30 12:31\n12,500원/누적:523,000원\n우리식당", 12_500, "우리식당", "", "1234")
        check("[Web발신]\n하나1*3*승인 홍*동 12,500원 일시불 12/30 12:31 김밥천국 누적523,000원", 12_500, "김밥천국", "하나카드")
        check("[Web발신]\nNH카드1234승인\n홍*동\n4,500원 일시불\n12/30 12:31\nCU 역삼점\n총누적523,000원", 4_500, "CU 역삼점", "NH농협카드", "1234")
        check("[카카오뱅크]\n12/30 12:31 체크카드 12,500원 결제\n이디야커피\n잔액 523,000원", 12_500, "이디야커피", "카카오뱅크 체크카드", credit = false)
        check("신한체크승인 홍*동 12/30 12:31 5,000원 다이소 잔액100,000원", 5_000, "다이소", "신한 체크카드", credit = false)
    }

    @Test
    fun readsAppNotificationsWithoutATime() {
        val r = read("토스뱅크 체크카드\n5,000원 결제 | 스타벅스")
        assertTrue(ReceiptParser.isPayment("토스뱅크 체크카드\n5,000원 결제 | 스타벅스"))
        assertEquals(listOf(5_000L, "스타벅스", null), listOf(r.amount, r.place, r.date))
        assertEquals("메가커피", read("카카오페이\n5,500원 결제 완료 | 메가커피").place)
        assertEquals("메가커피", read("토스페이\n5,500원을 결제했어요\n메가커피").place)
        assertEquals("", read("카카오페이\n5,500원 결제 완료").place)
        assertEquals(12_000L, read("카카오페이\n12,000원 결제 완료\n300원 적립").amount)
        assertEquals(9_700L, read("KB국민카드 승인 9,700원 (300원 할인) 12/30 12:31 버거킹").amount)
    }

    @Test
    fun ignoresWhatIsNotAPayment() {
        listOf(
            "(광고)신한카드 결제하면 5,000원 캐시백 이벤트",
            "[Web발신]\n신한카드 12월 결제금액 523,000원 12/25 출금 예정입니다",
            "KB국민카드 이용대금 명세서 청구금액 1,200,000원",
            "[Web발신]\n신한카드 승인거절 한도초과 65,000원 12/30 18:32",
            "인증번호 [123456] 65,000원 결제를 위해 입력해 주세요",
            "엄마: 5,000원 보냈어",
            "당근마켓 의자 30,000원 새 글이 올라왔어요",
            "[신한은행] 12/25 09:10 출금 523,000원 KB국민카드 잔액 1,000,000원",
        ).forEach { assertFalse(it, ReceiptParser.isPayment(it)) }
    }

    @Test
    fun bankWithdrawalsAndCancellationsAreMarked() {
        val out = "[국민은행] 12/30 09:10 출금 50,000원 김철수 잔액 1,000,000원"
        assertTrue(ReceiptParser.isPayment(out))
        read(out).run { assertEquals(listOf(true, "", "김철수", 50_000L), listOf(withdrawal, card, place, amount)) }
        assertTrue(read("[Web발신]\n신한카드(1234)승인취소 홍*동 65,000원 12/30 18:32 한마음주유소").cancelled)
    }

    @Test
    fun foreignPaymentsKeepTheirCurrency() {
        val text = "[Web발신]\n신한카드(1234)해외승인 홍*동 USD 12.50 12/30 18:32 OPENAI"
        assertTrue(ReceiptParser.isPayment(text))
        assertEquals(null to "USD 12.50", read(text).run { amount to foreign })
    }

    @Test
    fun aMessageWithoutAYearIsThePast() = assertEquals("2025-12-31", ReceiptParser.parse("신한카드 승인 5,000원 12/31 10:00 편의점", "2026-01-02").date)

    @Test
    fun splitsSeveralMessages() {
        val text = "[Web발신]\n신한카드(1234)승인 1,000원 12/30 10:00 가\n[Web발신]\n신한카드(1234)승인 2,000원 12/30 11:00 나\n"
        assertEquals(listOf(1_000L, 2_000L), ReceiptParser.split(text).map { read(it).amount })
        assertEquals(1, ReceiptParser.split("신한카드(1234)승인\n1,000원\n12/30 10:00\n가게").size)
    }
}
