package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.domain.Cycle
import com.jeiel85.daddypocket.domain.Cycles
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.CycleBar
import com.jeiel85.daddypocket.ui.components.Empty
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.components.cycleName
import com.jeiel85.daddypocket.ui.theme.LocalInk

/** 용돈에서 나간 돈을 기간끼리 견줘 본다. */
@Composable
fun StatsScreen(pocket: Pocket, go: Navigator) {
    var start by rememberSaveable { mutableStateOf(pocket.cycle.start) }
    val cycle = Cycles.of(start, pocket.startDay)
    val before = Cycles.before(cycle, pocket.startDay)
    val sum = remember(pocket, cycle) { pocket.sum(cycle) }
    val now = remember(pocket, cycle) { pocket.categories(cycle) }
    val then = remember(pocket, before) { pocket.categories(before).toMap() }
    val current = cycle == pocket.cycle
    Column(Modifier.fillMaxSize()) {
        TopBar("돌아보기", go::back)
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                CycleBar(cycle, cycle.start > pocket.firstDay, cycle.start < pocket.cycle.start, { start = before.start }, { start = Cycles.after(cycle, pocket.startDay).start })
                if (sum.spent == 0L) Empty("이 기간에 용돈에서 쓴 돈이 없어요", "") else {
                    Group(Modifier.padding(top = 8.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${Money.grouped(sum.spent)}원 썼어요", style = MaterialTheme.typography.headlineSmall)
                            val rest = sum.total - sum.spent
                            if (sum.budget != null) Text(
                                when { rest < 0 -> "받은 돈보다 ${Money.grouped(-rest)}원 더 썼어요"; current -> "받은 돈 ${Money.grouped(sum.total)}원에서 ${Money.grouped(rest)}원 남았어요"; else -> "${Money.grouped(rest)}원 남겼어요" },
                                style = MaterialTheme.typography.bodyMedium, color = if (rest < 0) LocalInk.current.over else LocalInk.current.soft,
                            )
                            comparison(pocket, cycle, before, current)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft) }
                        }
                    }
                    SectionTitle("어디에 썼나")
                    Group {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            val most = now.first().second
                            now.forEach { (name, amount) -> CategoryBar(name, amount, sum.spent, most, then[name] ?: 0, then.isNotEmpty() && !current) }
                        }
                    }
                }
                Periods(pocket, cycle) { start = it.start }
            }
        }
    }
}

/** 아직 끝나지 않은 기간은 지난 기간의 같은 날수까지와 견준다. */
private fun comparison(pocket: Pocket, cycle: Cycle, before: Cycle, current: Boolean): String? {
    val days = if (current) Days.between(cycle.start, pocket.today) else cycle.days
    val until = minOf(Days.plus(before.start, days), before.end)
    val then = pocket.spendingIn(before).filter { it.date <= until }.sumOf { it.amount }
    val now = pocket.spendingIn(cycle).filter { !current || it.date <= pocket.today }.sumOf { it.amount }
    if (then == 0L) return null
    val gap = now - then
    val when_ = if (current) "지난번 이맘때" else "그 앞 기간"
    return if (gap == 0L) "${when_}와 똑같이 썼어요" else "${when_}보다 ${Money.grouped(kotlin.math.abs(gap))}원 ${if (gap > 0) "더" else "덜"} 썼어요"
}

@Composable
private fun CategoryBar(name: String, amount: Long, all: Long, most: Long, then: Long, compare: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    val ink = LocalInk.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text("${Money.grouped(amount)}원 · ${percent(amount, all)}", style = MaterialTheme.typography.titleSmall)
    }
    Box(Modifier.fillMaxWidth((amount.toFloat() / most).coerceIn(0.01f, 1f)).height(8.dp).clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(ink.ink))
    val gap = amount - then
    if (compare && gap != 0L) Text(if (then == 0L) "앞 기간에는 없었어요" else "앞 기간보다 ${Money.grouped(kotlin.math.abs(gap))}원 ${if (gap > 0) "늘었어요" else "줄었어요"}", style = MaterialTheme.typography.bodySmall, color = ink.soft)
}

private fun percent(part: Long, all: Long): String = Math.round(part * 100.0 / all).let { if (it == 0L) "1% 미만" else "$it%" }

/** 최근 여섯 기간. 누르면 그 기간을 본다. */
@Composable
private fun Periods(pocket: Pocket, chosen: Cycle, onPick: (Cycle) -> Unit) {
    val ink = LocalInk.current
    val periods = remember(pocket) { generateSequence(pocket.cycle) { Cycles.before(it, pocket.startDay) }.takeWhile { it.end >= pocket.firstDay }.take(6).toList().reversed().map { it to pocket.spendingIn(it).sumOf { s -> s.amount } } }
    if (periods.size < 2) return
    val most = periods.maxOf { it.second }.coerceAtLeast(1)
    SectionTitle("최근 ${periods.size}번의 용돈")
    Group {
        Row(Modifier.fillMaxWidth().height(170.dp).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            periods.forEach { (cycle, spent) ->
                val on = cycle == chosen
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "이 기간 보기") { onPick(cycle) }.clearAndSetSemantics { contentDescription = "${cycleName(cycle)} ${Money.grouped(spent)}원" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(man(spent), style = MaterialTheme.typography.labelSmall, color = if (on) ink.ink else ink.soft, maxLines = 1, softWrap = false)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.widthIn(max = 28.dp).fillMaxWidth().fillMaxHeight((spent.toFloat() / most).coerceIn(0.01f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (on) ink.ink else ink.soft.copy(alpha = 0.5f)),
                        )
                    }
                    Text("${cycle.start.substring(5, 7).toInt()}월", style = MaterialTheme.typography.labelSmall, color = if (on) ink.ink else ink.soft, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** 좁은 칸에 들어가게 만 원 단위로 줄인다. */
private fun man(amount: Long): String = if (amount == 0L) "0" else if (amount < 10_000) "1만↓" else "${Math.round(amount / 10_000.0)}만"
