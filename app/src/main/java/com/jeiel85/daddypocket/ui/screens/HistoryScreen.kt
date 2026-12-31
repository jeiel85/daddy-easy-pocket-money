package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.domain.Cycles
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.AppIcons
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Choices
import com.jeiel85.daddypocket.ui.components.CycleBar
import com.jeiel85.daddypocket.ui.components.Empty
import com.jeiel85.daddypocket.ui.components.EntryRow
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.LineField
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk

private const val ALL = "전체"
private const val MINE = "용돈"
private const val OTHERS = "용돈 아님"

@Composable
fun HistoryScreen(pocket: Pocket, go: Navigator, searching: Boolean = false, initialQuery: String = "") {
    var start by rememberSaveable { mutableStateOf(pocket.cycle.start) }
    var filter by rememberSaveable { mutableStateOf(ALL) }
    var search by rememberSaveable { mutableStateOf(searching) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val cycle = Cycles.of(start, pocket.startDay)
    val words = query.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    val shown = remember(pocket, cycle, filter, search, query) {
        (if (search) (if (words.isEmpty()) emptyList() else pocket.ledger.entries.filter { e -> words.all { matches(e, pocket, it) } }) else pocket.entriesIn(cycle))
            .filter { filter == ALL || it.counted == (filter == MINE) }
    }
    val spent = shown.filter { !it.cancelled }.sumOf { if (it.income) 0 else it.amount }
    val days = shown.groupBy { it.date }.toList()
    Column(Modifier.fillMaxSize()) {
        TopBar(if (search) "찾기" else "내역", if (search) ({ search = false }) else null) {
            if (!search) IconButton({ search = true }) { Icon(AppIcons.Search, "찾기") }
            if (!search) IconButton(go::stats) { Icon(AppIcons.Chart, "돌아보기") }
        }
        Centered(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 104.dp)) {
                item {
                    if (search) LineField(query, { query = it.take(40) }, "가게, 분류, 메모, 금액", Modifier.padding(horizontal = 16.dp))
                    else CycleBar(cycle, cycle.start > pocket.firstDay, cycle.start < pocket.cycle.start, { start = Cycles.before(cycle, pocket.startDay).start }, { start = Cycles.after(cycle, pocket.startDay).start })
                    Choices(listOf(ALL, MINE, OTHERS), filter, { filter = it }, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
                if (shown.isNotEmpty()) item {
                    Text("${shown.size}건 · 쓴 돈 ${Money.grouped(spent)}원", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
                    val shares = if (search || filter == OTHERS) spent else pocket.spendingIn(cycle).sumOf { it.amount } + if (filter == ALL) shown.filter { !it.counted && !it.cancelled && !it.income }.sumOf { it.amount } else 0
                    if (shares != spent) Text("할부를 달마다 나누면 이번 기간 몫은 ${Money.grouped(shares)}원이에요", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
                }
                else item {
                    if (search && words.isEmpty()) Text("'커피'나 '12000'처럼 적어 보세요. 띄어 쓰면 모두 들어 있는 것만 찾아요.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft)
                    else Empty(if (search) "찾는 기록이 없어요" else "이 기간에 적은 것이 없어요", "")
                }
                items(days, key = { it.first }) { (date, entries) ->
                    val total = entries.filter { !it.cancelled && !it.income }.sumOf { it.amount }
                    SectionTitle(if (search) Days.dotted(date) else "${Days.monthDay(date)} ${Days.weekday(date)}요일", trailing = if (total > 0) "${Money.grouped(total)}원" else "")
                    Group { entries.forEachIndexed { i, e -> if (i > 0) Line(); EntryRow(e, pocket.cards, { go.entry(e.id) }) } }
                }
            }
        }
    }
}

private fun matches(entry: Entry, pocket: Pocket, word: String): Boolean {
    val number = word.replace(",", "").removeSuffix("원").toLongOrNull()
    return listOf(entry.place, entry.category, entry.memo, pocket.cards[entry.cardId]?.name.orEmpty()).any { it.contains(word, ignoreCase = true) } || (number != null && entry.amount == number)
}
