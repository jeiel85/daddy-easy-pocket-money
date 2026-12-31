package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Entry

object Categories {
    const val OTHER = "기타"
    val DEFAULT = listOf("식비", "카페", "술자리", "편의점", "교통", "주유", "취미", "쇼핑", "병원", "구독", "통신비", "경조사", OTHER)

    /** 가게 이름에 들어 있으면 거의 틀리지 않는 말만 둔다. 모르면 비워 두고 사람이 고르게 한다. */
    private val WORDS = listOf(
        "카페" to listOf("스타벅스", "투썸", "이디야", "메가MGC", "메가커피", "컴포즈", "빽다방", "커피", "카페", "파리바게", "뚜레쥬르", "던킨", "배스킨"),
        "편의점" to listOf("GS25", "지에스25", "CU", "씨유", "세븐일레븐", "이마트24", "미니스톱"),
        "주유" to listOf("주유소", "충전소", "칼텍스", "오일뱅크", "S-OIL", "에쓰오일"),
        "교통" to listOf("택시", "카카오T", "코레일", "철도", "버스", "티머니", "하이패스", "주차", "파킹", "쏘카", "지하철", "에스알"),
        "구독" to listOf("넷플릭스", "NETFLIX", "유튜브", "GOOGLE", "구글", "APPLE", "디즈니", "티빙", "웨이브", "왓챠", "멜론", "OPENAI", "CLAUDE"),
        "통신비" to listOf("SK텔레콤", "SKT", "케이티통신", "KT통신", "LG유플러스", "엘지유플러스", "알뜰폰"),
        "병원" to listOf("병원", "의원", "약국", "치과", "한의원"),
        "술자리" to listOf("호프", "포차", "맥주", "이자카야", "주점"),
        "쇼핑" to listOf("쿠팡", "이마트", "홈플러스", "롯데마트", "다이소", "올리브영", "11번가", "G마켓", "네이버페이", "무신사", "코스트코"),
        "취미" to listOf("CGV", "메가박스", "롯데시네마", "골프", "당구", "볼링", "PC방", "피씨방", "스팀", "STEAM", "낚시", "헬스"),
        "식비" to listOf("식당", "국밥", "김밥", "맥도날드", "버거킹", "롯데리아", "맘스터치", "배달의민족", "우아한형제들", "요기요", "치킨", "피자", "분식", "반점", "식품", "갈비", "순대", "칼국수", "냉면", "돈까스", "초밥"),
    )

    fun guess(place: String): String = WORDS.firstOrNull { (_, words) -> words.any { place.contains(it, ignoreCase = true) } }?.first.orEmpty()

    /** 고를 수 있는 분류. 직접 지은 이름도 함께 보인다. */
    fun options(entries: List<Entry>): List<String> = (DEFAULT.dropLast(1) + entries.map { it.category }.filter { it.isNotBlank() } + OTHER).distinct().let { (it - OTHER) + OTHER }

    /** 같은 가게에 지난번 어떻게 적었는지. */
    fun lastAt(place: String, entries: List<Entry>): Entry? =
        if (place.isBlank()) null else entries.filter { it.place == place && !it.income }.maxByOrNull { it.id }
}
