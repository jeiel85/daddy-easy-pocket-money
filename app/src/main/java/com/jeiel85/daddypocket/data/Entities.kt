package com.jeiel85.daddypocket.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Method(val label: String) { CARD("카드"), CASH("현금"), TRANSFER("이체") }

/** 어떻게 적힌 기록인가. */
enum class Source { MANUAL, NOTICE, FIXED }

/** 쓴 돈이나 들어온 돈 한 건. */
@Entity(tableName = "entries", indices = [Index("date"), Index("cardId")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** yyyy-MM-dd */
    val date: String,
    val amount: Long,
    /** 들어온 돈. 카드가 붙어 있으면 그 카드에서 돌려받은 돈이다. */
    val income: Boolean = false,
    val place: String = "",
    val category: String = "",
    val method: Method = Method.CASH,
    val cardId: Long? = null,
    /** 할부 달수. 한 번에 내면 1. */
    val months: Int = 1,
    /** 내 용돈에서 빼는 돈인가. 생활비나 회사 카드로 쓴 돈은 적어 두기만 한다. */
    val counted: Boolean = true,
    val memo: String = "",
    val source: Source = Source.MANUAL,
    /** 알림을 읽어 적은 기록이면 그 알림을 띄운 앱. */
    val app: String = "",
    /** 매달 나가는 돈에서 온 기록이면 그 번호. */
    val fixedId: Long? = null,
    /** 저절로 적힌 뒤 사람이 한 번 봤는가. */
    val seen: Boolean = true,
    /** 승인이 취소됐다. 지우지 않고 셈에서만 뺀다. */
    val cancelled: Boolean = false,
    val createdAt: Long = 0,
)

@Entity(tableName = "cards")
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 신용카드는 결제일에 모아 내고, 체크카드는 바로 나간다. */
    val credit: Boolean = true,
    /** 결제일(1~31). 아직 모르면 0. */
    val payDay: Int = 0,
    /** 카드사 표와 이용 기간이 다를 때 마감일을 앞뒤로 옮기는 날수. */
    val shift: Int = 0,
    /** 알림에 나오는 카드 번호 네 자리. 같은 카드사 카드가 여럿일 때 가른다. */
    val digits: String = "",
    /** 이 카드로 쓴 돈을 처음에 용돈에서 뺄지. */
    val counted: Boolean = true,
)

/** 매달 같은 날 나가는 돈. */
@Entity(tableName = "fixed")
data class Fixed(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Long,
    val category: String = "",
    val day: Int,
    val method: Method = Method.TRANSFER,
    val cardId: Long? = null,
    val counted: Boolean = true,
    val active: Boolean = true,
    /** 이날까지의 몫은 장부에 적었다. 지운 기록을 다시 적지 않게 한다. */
    val doneUntil: String,
)

/** [from]부터 받는 한 달 용돈. */
@Entity(tableName = "budgets")
data class Budget(@PrimaryKey val from: String, val amount: Long)

/** 용돈을 어떻게 셀지. 한 줄만 있다. */
@Entity(tableName = "plan")
data class Plan(
    @PrimaryKey val id: Int = 1,
    /** 용돈 받는 날. 그달에 없는 날이면 말일로 본다. */
    val startDay: Int = 1,
    /** 남거나 모자란 돈을 다음 달로 넘기기 시작한 날. 비어 있으면 넘기지 않는다. */
    val carryFrom: String = "",
)

/** 이미 읽은 알림. 같은 알림이 다시 떠도 두 번 적지 않게 지문만 남기고, 알림의 글은 남기지 않는다. */
@Entity(tableName = "notices")
data class Notice(@PrimaryKey val key: String, val app: String, val withdrawal: Boolean, val cancel: Boolean, val at: Long, val entryId: Long)

/** 장부 전체. */
data class Ledger(
    val entries: List<Entry> = emptyList(),
    val cards: List<Card> = emptyList(),
    val fixed: List<Fixed> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val plan: Plan = Plan(),
) {
    val isEmpty: Boolean get() = entries.isEmpty() && cards.isEmpty() && fixed.isEmpty() && budgets.isEmpty()
}
