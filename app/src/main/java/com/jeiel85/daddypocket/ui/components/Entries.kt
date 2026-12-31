package com.jeiel85.daddypocket.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.ui.theme.LocalInk

fun Entry.title(): String = place.ifBlank { category.ifBlank { if (income) "들어온 돈" else "쓴 돈" } }

fun Entry.detail(cards: Map<Long, Card>, withDate: Boolean, withMethod: Boolean = true): String = listOfNotNull(
    if (withDate) Days.dotted(date) else null,
    category.takeIf { it.isNotBlank() && place.isNotBlank() },
    if (withMethod) cards[cardId]?.name ?: method.label else null,
    if (months > 1) "${months}개월 할부" else null,
    if (cancelled) "취소됨" else if (!counted) "용돈 아님" else null,
    memo.takeIf { it.isNotBlank() }?.lineSequence()?.first(),
).joinToString(" · ")

/** 기록 한 줄. 용돈에서 빼지 않는 돈은 흐리게 보인다. */
@Composable
fun EntryRow(entry: Entry, cards: Map<Long, Card>, onClick: () -> Unit, withDate: Boolean = false, withMethod: Boolean = true, amount: Long = entry.amount, trailing: @Composable (() -> Unit)? = null) {
    val ink = LocalInk.current
    val quiet = entry.cancelled || !entry.counted
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(entry.title(), style = MaterialTheme.typography.bodyLarge, color = if (quiet) ink.soft else ink.ink)
            Text(entry.detail(cards, withDate, withMethod), style = MaterialTheme.typography.bodySmall, color = ink.soft)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (entry.income) "+" else "") + Money.grouped(amount) + "원", style = MaterialTheme.typography.titleMedium,
                color = if (quiet) ink.soft else if (entry.income) ink.income else ink.ink,
                textDecoration = if (entry.cancelled) TextDecoration.LineThrough else null,
            )
            trailing?.invoke()
        }
    }
}

/** 무엇으로 냈는지. 카드가 있으면 카드 이름으로 고른다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MethodPicker(cards: List<Card>, method: Method, cardId: Long?, unknownCard: String = "", onChange: (Method, Long?) -> Unit) {
    // 카드를 하나도 등록하지 않았거나 어느 카드인지 모르는 기록은 그냥 '카드'로 둔다.
    val plain = unknownCard.ifEmpty { Method.CARD.label }
    val showPlain = cards.isEmpty() || (method == Method.CARD && cardId == null)
    val options = cards.map { it.name to (Method.CARD to it.id) } + listOfNotNull(if (showPlain) plain to (Method.CARD to null) else null) +
        listOf(Method.CASH, Method.TRANSFER).map { it.label to (it to null) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (name, value) -> Choice(name, value.first == method && value.second == (if (method == Method.CARD) cardId else null), { onChange(value.first, value.second) }) }
    }
}
