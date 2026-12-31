package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Bills
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.FixedBook
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.domain.Today
import com.jeiel85.daddypocket.ui.components.BigNumber
import com.jeiel85.daddypocket.ui.components.Card
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Choice
import com.jeiel85.daddypocket.ui.components.EntryRow
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Item
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.SecondaryButton
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun TodayScreen(pocket: Pocket, settings: Settings, listening: Boolean, actions: PocketActions, go: Navigator) {
    val today = remember(pocket) { pocket.today() }
    Centered {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 104.dp)) {
            Note(today, Modifier.padding(horizontal = 16.dp))
            Figures(today, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
            Offers(pocket, settings, listening, actions, go)
            Unseen(pocket, actions, go)

            val here = pocket.ledger.entries.filter { it.date == pocket.today && it.seen }
            if (here.isNotEmpty() || pocket.unseen.none { it.date == pocket.today }) {
                SectionTitle("오늘 ${Days.monthDay(pocket.today)} ${Days.weekday(pocket.today)}요일")
                Group {
                    if (here.isEmpty()) Text("아직 적은 것이 없어요", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft)
                    here.forEachIndexed { i, e -> if (i > 0) Line(); EntryRow(e, pocket.cards, { go.entry(e.id) }) }
                }
            }

            SectionTitle("이번 용돈으로 하루하루 쓴 돈")
            DayBars(pocket, today)
            Upcoming(pocket, go)
        }
    }
}

/** 오늘 쓸 수 있는 돈이 적힌 지폐. 다 쓰면 색이 빠진다. */
@Composable
fun Note(today: Today, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    val over = today.left < 0
    val text = if (over) ink.ink else ink.onNote
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(if (over) ink.sheet else ink.note).then(if (over) Modifier.border(1.dp, ink.line, shape) else Modifier)) {
        // 지폐 바탕의 가는 물결 무늬.
        Canvas(Modifier.matchParentSize()) {
            val step = 6.dp.toPx()
            repeat(14) { k ->
                val path = Path()
                var x = size.width * 0.52f
                while (x <= size.width + step) {
                    val t = x / size.width
                    val y = size.height * (0.5f + 0.42f * sin(t * 2.2f * PI.toFloat() + k * 0.22f) * sin(t * PI.toFloat() + k * 0.09f))
                    if (path.isEmpty) path.moveTo(x, y) else path.lineTo(x, y)
                    x += step
                }
                drawPath(path, text.copy(alpha = 0.10f), style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(if (over) "오늘 몫보다 더 쓴 돈" else "오늘 쓸 수 있는 돈", style = MaterialTheme.typography.titleSmall, color = text)
            BigNumber("${Money.grouped(kotlin.math.abs(today.left))}원", Modifier.fillMaxWidth().padding(vertical = 4.dp), color = if (over) ink.over else text)
            val share = if (today.allowance <= 0) 0f else (today.left.toFloat() / today.allowance).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(text.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(text))
            }
            Text(
                when {
                    over && today.fromTomorrow != null -> "내일부터 하루 ${Money.grouped(today.fromTomorrow)}원이면 다음 용돈까지 맞아요"
                    over -> "내일이 새 용돈이에요"
                    today.spent == 0L -> "오늘 몫 ${Money.grouped(today.allowance)}원이 그대로예요"
                    else -> "오늘 몫 ${Money.grouped(today.allowance)}원에서 ${Money.grouped(today.spent)}원 썼어요"
                },
                style = MaterialTheme.typography.bodyMedium, color = text,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Figures(today: Today, modifier: Modifier = Modifier) = Card(modifier) {
    FlowRow(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Figure("남은 용돈", "${Money.grouped(today.sum.left)}원")
        Figure("새 용돈까지", "${today.daysLeft}일")
        if (today.sum.reserved > 0) Figure("따로 떼어 둔 고정비", "${Money.grouped(today.sum.reserved)}원")
        if (today.sum.carried != 0L) Figure("지난번에서 넘어온 돈", "${Money.grouped(today.sum.carried)}원")
    }
}

@Composable
fun Figure(label: String, value: String) = Column {
    Text(label, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
    Text(value, style = MaterialTheme.typography.titleMedium)
}

/** 켜면 편해지는 것과, 알려 주면 셈이 맞는 것. 한 번에 하나만 보인다. */
@Composable
private fun Offers(pocket: Pocket, settings: Settings, listening: Boolean, actions: PocketActions, go: Navigator) {
    val unknown = pocket.ledger.cards.firstOrNull { it.credit && it.payDay == 0 }
    val modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
    when {
        settings.autoRecord && !listening -> Card(modifier) { Item("카드 알림을 읽지 못하고 있어요", "휴대폰 설정에서 알림 접근이 꺼져 있어요", "켜기") { go.auto() } }
        unknown != null -> Card(modifier) { Item("${unknown.name} 결제일이 며칠인가요?", "알려 주면 다음 카드값이 얼마인지 세어 드려요", "결제일 적기") { go.editCard(unknown.id) } }
        !settings.autoRecord && !settings.hideAutoOffer -> Card(modifier) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("카드 쓸 때마다 저절로 적을까요?", style = MaterialTheme.typography.titleMedium)
                Text("카드사 문자나 앱 알림이 오면 금액과 가게를 읽어 적어요.", style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("알아보기", go::auto)
                    SecondaryButton("직접 적을게요", { actions.updateSettings { it.copy(hideAutoOffer = true) } })
                }
            }
        }
    }
}

/** 저절로 적힌 것 가운데 아직 보지 않은 것. */
@Composable
private fun Unseen(pocket: Pocket, actions: PocketActions, go: Navigator) {
    if (pocket.unseen.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("새로 적힌 것 ${pocket.unseen.size}건", Modifier.weight(1f))
        TextButton(actions::seeAll, Modifier.padding(top = 14.dp)) { Text("모두 맞아요", style = MaterialTheme.typography.titleSmall) }
    }
    Group {
        pocket.unseen.take(8).forEachIndexed { i, e ->
            if (i > 0) Line()
            EntryRow(e, pocket.cards, { go.entry(e.id) }, withDate = e.date != pocket.today) {
                if (!e.income) Choice(if (e.counted) "용돈에서 뺌" else "용돈 아님", e.counted, { actions.setCounted(e, !e.counted) }, Modifier.padding(top = 6.dp), multiple = true)
            }
        }
        if (pocket.unseen.size > 8) { Line(); Item("그 밖에 ${pocket.unseen.size - 8}건", "내역에서 볼 수 있어요") { go.tab(Tab.HISTORY) } }
    }
}

/** 기간의 날마다 쓴 돈. 점선은 받은 용돈을 날수로 나눈 하루치. */
@Composable
private fun DayBars(pocket: Pocket, today: Today) {
    val ink = LocalInk.current
    val days = remember(pocket) { pocket.days(pocket.cycle) }
    val now = days.indexOfFirst { it.first == pocket.today }.coerceAtLeast(0)
    var chosen by rememberSaveable(pocket.today) { mutableIntStateOf(now) }
    val average = today.sum.total.coerceAtLeast(0) / pocket.cycle.days
    // 큰돈을 쓴 하루 때문에 나머지 날이 모두 납작해지지 않게 하루치의 네 배에서 자른다.
    val top = maxOf(days.maxOf { it.second }.coerceAtMost(average * 4), average * 3 / 2, 1L)
    Group {
        Column(Modifier.padding(16.dp)) {
            val (date, amount) = days[chosen.coerceIn(days.indices)]
            Text("${Days.monthDay(date)} ${Money.grouped(amount)}원", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth().height(104.dp).padding(top = 10.dp)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    days.forEachIndexed { i, (day, spent) ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "이날 보기") { chosen = i }.clearAndSetSemantics { contentDescription = "${Days.monthDay(day)} ${Money.grouped(spent)}원" },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            val share = (spent.toFloat() / top).coerceIn(0f, 1f)
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight(if (spent == 0L) 0.015f else share.coerceAtLeast(0.04f)).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(if (i == chosen) ink.ink else if (day > pocket.today || spent == 0L) ink.line else ink.soft.copy(alpha = 0.5f)),
                            )
                        }
                    }
                }
                if (average > 0) Canvas(Modifier.matchParentSize()) {
                    val y = size.height * (1 - average.toFloat() / top)
                    drawLine(ink.soft, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                }
            }
            Row(Modifier.padding(top = 6.dp)) {
                Text(Days.monthDay(pocket.cycle.start), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = ink.soft)
                if (average > 0) Text("점선은 하루치 ${Money.grouped(average)}원", style = MaterialTheme.typography.labelSmall, color = ink.soft)
                Text(Days.monthDay(pocket.cycle.end), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = ink.soft, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

/** 열흘 안에 나갈 돈. */
@Composable
private fun Upcoming(pocket: Pocket, go: Navigator) {
    val until = Days.plus(pocket.today, 10)
    val bills = pocket.ledger.cards.mapNotNull { Bills.next(it, pocket.today, pocket.ledger.entries) }.filter { it.payDate <= until && it.amount > 0 }
        .map { Triple(it.payDate, "${it.card.name} 결제", it.amount) to { go.card(it.card.id) } }
    val fixed = pocket.ledger.fixed.filter { it.active }.flatMap { f -> FixedBook.dates(f, until).map { Triple(it, f.title, f.amount) to { go.fixed() } } }
    val all = (bills + fixed).sortedBy { it.first.first }
    if (all.isEmpty()) return
    SectionTitle("열흘 안에 나갈 돈", trailing = "${Money.grouped(all.sumOf { it.first.third })}원")
    Group {
        all.forEachIndexed { i, (row, open) ->
            if (i > 0) Line()
            Item(row.second, Days.monthDay(row.first), value = "${Money.grouped(row.third)}원", onClick = open)
        }
    }
}
