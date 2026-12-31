package com.jeiel85.daddypocket.domain

/** 카드 문자나 알림 한 건에서 읽은 것. 못 읽은 것은 비워 두고 짐작으로 채우지 않는다. */
data class Receipt(
    val amount: Long?,
    val date: String?,
    val place: String = "",
    /** "신한카드", "카카오뱅크 체크카드". 모르면 빈 글. */
    val card: String = "",
    val digits: String = "",
    val credit: Boolean = true,
    val months: Int = 1,
    val cancelled: Boolean = false,
    /** 통장에서 나갔다는 알림. */
    val withdrawal: Boolean = false,
    /** 원화 금액이 없는 해외 결제. "USD 12.50" */
    val foreign: String = "",
)

object ReceiptParser {
    private val WON = Regex("""(?<![\d,.])(\d{1,3}(?:,\d{3})+|\d+)\s*원""")
    private val NOT_PAID = Regex("""(누적|잔액|한도|잔여|포인트|적립|할인|캐시백|가능)[^\d\n]{0,6}$""")
    private val REWARD_AFTER = Regex("""^\s*(적립|할인|캐시백)""")
    private val FOREIGN = Regex("""\b(USD|JPY|EUR|CNY|GBP|HKD|THB|VND|TWD|SGD|AUD|CAD|PHP)\s*([\d,]+(?:\.\d+)?)|([\d,]+(?:\.\d+)?)\s*(USD|JPY|EUR|CNY|GBP|HKD|THB|VND|TWD|SGD|AUD|CAD|PHP)\b""")
    private val FULL_DATE = Regex("""(20\d{2})\s*[.\-/년]\s*(\d{1,2})\s*[.\-/월]\s*(\d{1,2})""")
    private val SHORT_DATE = Regex("""(?<![\d./-])(\d{1,2})\s*[/.\-월]\s*(\d{1,2})일?(?=[\s(]|$)""")
    private val TIME = Regex("""(?<!\d)\d{1,2}:\d{2}(?::\d{2})?(?!\d)""")
    private val MONTHS = Regex("""(?:할부\s*)?0?(\d{1,2})\s*개월""")
    private val NAME = Regex("""[가-힣]\*{1,2}[가-힣]?님?""")

    // 앞에 있는 이름부터 찾으므로 긴 이름을 먼저 둔다.
    private val BANKS = listOf("카카오뱅크", "케이뱅크", "토스뱅크")
    private val ISSUERS = listOf(
        "KB국민" to "KB국민카드", "국민" to "KB국민카드", "KB" to "KB국민카드", "신한" to "신한카드", "삼성" to "삼성카드", "현대" to "현대카드", "롯데" to "롯데카드",
        "우리" to "우리카드", "하나" to "하나카드", "NH농협" to "NH농협카드", "농협" to "NH농협카드", "NH" to "NH농협카드", "비씨" to "BC카드", "BC" to "BC카드", "씨티" to "씨티카드",
        "IBK기업" to "IBK기업은행 카드", "기업" to "IBK기업은행 카드", "IBK" to "IBK기업은행 카드", "우체국" to "우체국카드", "새마을금고" to "새마을금고 카드", "신협" to "신협카드", "수협" to "수협카드",
        "부산" to "부산은행 카드", "대구" to "iM뱅크 카드", "iM뱅크" to "iM뱅크 카드", "광주" to "광주은행 카드", "전북" to "전북은행 카드", "제주" to "제주은행 카드", "SC제일" to "SC제일은행 카드",
    )
    // '우리식당', '현대백화점' 같은 가게와 헷갈리지 않게 카드 이름으로 쓰인 자리만 본다.
    private val ISSUER = Regex("(" + ISSUERS.joinToString("|") { it.first } + """)(?=\s*(?:카드|체크|은행|\(?[\d*]{4}|승인|]))""")
    private val DIGITS = Regex("""(?:카드|체크|승인|${ISSUERS.joinToString("|") { it.first }}|${BANKS.joinToString("|")})\s*\(?(\d{4})\)?(?![\d,:/.원])""")

    private val PAY_APP = Regex("""카카오페이|네이버페이|토스|삼성페이|삼성월렛|페이코|SSG페이|L\.PAY""")
    private val PAID = Regex("""승인|결제|사용|출금|이용""")
    private val NOT_DONE = Regex("""거절|실패|초과|불가|미승인|오류|인증번호|비밀번호""")
    private val BILL = Regex("""청구|명세서|납부|예정|결제일(?!시)|(?:이번\s*달|이달|\d{1,2}월)\s*(?:카드\s*)?(?:결제|이용|사용)\s*(?:금액|대금|요금)|카드\s*(?:대금|값)""")
    private val PROMO = Regex("""광고|이벤트|응모|쿠폰|받으세요|받아가|드려요|드립니다|최대|신청|혜택|추천""")

    private fun tidy(text: String) = text.replace("[Web발신]", "").replace("[국제발신]", "").trim()

    fun hasTime(text: String) = TIME.containsMatchIn(text)

    /** 결제가 끝났다는 알림인가. 광고, 카드값 안내, 거절 알림을 걸러낸다. */
    fun isPayment(text: String): Boolean {
        val body = tidy(text)
        if (!PAID.containsMatchIn(body) || NOT_DONE.containsMatchIn(body) || BILL.containsMatchIn(body) || PROMO.containsMatchIn(body)) return false
        val known = ISSUER.containsMatchIn(body) || BANKS.any { it in body } || PAY_APP.containsMatchIn(body)
        if (!known && !("승인" in body && TIME.containsMatchIn(body))) return false
        return !isCardBill(body)
    }

    /** 통장에서 카드값이 빠져나간 알림. 쓸 때 이미 적었으므로 다시 적으면 두 번 센다. */
    private fun isCardBill(body: String): Boolean =
        "출금" in body && "승인" !in body && "체크" !in body && place(body).let { p -> "카드" in p || ISSUERS.any { (name, _) -> p == name } }

    /** 받은 글을 문자 한 건씩 나눈다. */
    fun split(text: String): List<String> {
        val parts = if ("[Web발신]" in text) text.split("[Web발신]") else text.split(Regex("""\n\s*\n"""))
        return parts.map { it.trim() }.filter { WON.containsMatchIn(it) || FOREIGN.containsMatchIn(it) }
    }

    fun parse(text: String, today: String): Receipt {
        val body = tidy(text)
        val amount = WON.findAll(body).firstOrNull { m ->
            !NOT_PAID.containsMatchIn(body.substring(0, m.range.first)) && !REWARD_AFTER.containsMatchIn(body.substring(m.range.last + 1))
        }?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull()?.takeIf { it in 1..MAX_AMOUNT }
        val foreign = if (amount != null) "" else FOREIGN.find(body)?.groupValues?.let { g -> if (g[1].isNotEmpty()) "${g[1]} ${g[2]}" else "${g[4]} ${g[3]}" }.orEmpty()
        val withdrawal = "출금" in body && "승인" !in body && "체크" !in body
        val bank = BANKS.firstOrNull { it in body }
        val check = "체크" in body || bank != null
        val issuer = ISSUER.find(body)?.groupValues?.get(1)?.let { found -> ISSUERS.first { it.first == found }.second }
        val card = when {
            withdrawal -> ""
            bank != null -> "$bank 체크카드"
            issuer != null -> if (check) issuer.replace(Regex("""\s?카드$"""), " 체크카드") else issuer
            else -> ""
        }
        return Receipt(
            amount, date(body, today), place(body), card, DIGITS.find(body)?.groupValues?.get(1).orEmpty(), !check,
            MONTHS.find(body)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..60 } ?: 1, "취소" in body, withdrawal, foreign,
        )
    }

    private fun date(body: String, today: String): String? {
        FULL_DATE.find(body)?.let { m ->
            val (y, mo, d) = m.destructured
            return Days.format(y.toInt(), mo.toInt(), d.toInt()).takeIf(DateInput::isValid)
        }
        return SHORT_DATE.findAll(body).firstNotNullOfOrNull { m ->
            val (mo, d) = m.destructured
            val year = today.take(4).toInt()
            // 연도가 없는 문자는 가장 가까운 지난날로 본다. 1월에 받은 12/30 문자는 작년이다.
            listOf(year, year - 1).map { Days.format(it, mo.toInt(), d.toInt()) }.firstOrNull { DateInput.isValid(it) && it <= today }
        }
    }

    private val TAIL = Regex("""(누적|총누적|잔액|한도|승인|일시불|체크카드|신용카드|사용|이용|결제|취소|출금|할부|입니다|에서).*""")
    private val LEAD = Regex("""^\s*(?:[을를이가]\s+)?(?:(?:출금|승인|결제|사용|이용|체크카드|일시불|완료|되었습니다|됐습니다|됐어요|했어요|했습니다)\s*)+""")
    private val NOISE = Regex("""[()\[\]:|·/]""")

    /** 가게 이름은 대개 시각 바로 뒤에 온다. 시각이 없으면 카드 이름도 금액도 사람 이름도 아닌 줄에서 찾는다. */
    private fun place(body: String): String {
        fun clean(raw: String) = raw.replace(WON, " ").replace(FOREIGN, " ").replace(NAME, " ").replace(MONTHS, " ").replace(LEAD, " ").replace(TAIL, " ").replace(NOISE, " ").replace(Regex("""\s+"""), " ").trim()
        fun segments(text: String) = text.split('\n', '|', '·')
        val isName = { s: String -> s.length >= 2 && s.any { it.isLetter() } }
        TIME.findAll(body).lastOrNull()?.let { time ->
            segments(body.substring(time.range.last + 1)).map(::clean).firstOrNull(isName)?.let { return it.take(40) }
        }
        return segments(body.replace(FULL_DATE, " ").replace(TIME, " ").replace(SHORT_DATE, " "))
            .filter { !ISSUER.containsMatchIn(it) && BANKS.none { b -> b in it } && !PAY_APP.containsMatchIn(it) }
            .map(::clean).firstOrNull(isName).orEmpty().take(40)
    }

    const val MAX_AMOUNT = 9_999_999_999L
}
