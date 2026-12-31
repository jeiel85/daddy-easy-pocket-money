package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.domain.Bill
import com.jeiel85.daddypocket.domain.Bills
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.AppIcons
import com.jeiel85.daddypocket.ui.components.BigNumber
import com.jeiel85.daddypocket.ui.components.Card
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Choices
import com.jeiel85.daddypocket.ui.components.Confirm
import com.jeiel85.daddypocket.ui.components.Empty
import com.jeiel85.daddypocket.ui.components.EntryRow
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.LineField
import com.jeiel85.daddypocket.ui.components.NumberField
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.SecondaryButton
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

private fun dday(today: String, date: String) = when (val left = Days.between(today, date)) { 0 -> "오늘"; 1 -> "내일"; else -> "${left}일 뒤" }

private fun period(bill: Bill) = "${Days.monthDay(bill.from)}부터 ${Days.monthDay(bill.to)}까지 쓴 돈"

@Composable
fun CardsScreen(pocket: Pocket, go: Navigator) {
    val entries = pocket.ledger.entries
    val cards = remember(pocket) { pocket.ledger.cards.map { it to Bills.next(it, pocket.today, entries) }.sortedBy { it.second?.payDate ?: if (it.first.credit) "0" else "9" } }
    Column(Modifier.fillMaxSize()) {
        TopBar("카드값") { IconButton({ go.editCard() }) { Icon(AppIcons.Plus, "카드 더하기") } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (cards.isEmpty()) Empty("등록한 카드가 없어요", "카드 이름과 결제일을 적어 두면 다음 결제일에 얼마가 나갈지 미리 세어 드려요.") { PrimaryButton("카드 더하기", { go.editCard() }, Modifier.padding(top = 12.dp)) }
                cards.forEach { (card, bill) -> CardSummary(pocket, card, bill, go) }
                if (cards.any { it.second != null }) Text(
                    "이 앱에 적힌 기록으로 센 금액이에요. 할부 이자와 연회비, 적지 않은 돈은 들어 있지 않으니 카드사 명세서와 견줘 보세요. 결제일이 주말이면 다음 영업일에 나가요.",
                    Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft,
                )
            }
        }
    }
}

@Composable
private fun CardSummary(pocket: Pocket, card: Card, bill: Bill?, go: Navigator) {
    val ink = LocalInk.current
    Card(Modifier.padding(horizontal = 16.dp).clickable { if (card.credit && card.payDay == 0) go.editCard(card.id) else go.card(card.id) }) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (bill != null) Text("${Days.monthDay(bill.payDate)} · ${dday(pocket.today, bill.payDate)}", style = MaterialTheme.typography.titleSmall)
            }
            if (bill != null) {
                BigNumber("${Money.grouped(bill.amount)}원", Modifier.fillMaxWidth(), size = 32)
                Text(period(bill), style = MaterialTheme.typography.bodySmall, color = ink.soft)
                Bills.next(card, pocket.today, pocket.ledger.entries, 1)?.takeIf { it.amount != 0L }?.let {
                    Text("그다음 ${Days.monthDay(it.payDate)}에는 지금까지 ${Money.grouped(it.amount)}원", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                val used = pocket.entriesIn(pocket.cycle).filter { it.cardId == card.id && !it.cancelled }.sumOf { if (it.income) -it.amount else it.amount }
                BigNumber("${Money.grouped(used)}원", Modifier.fillMaxWidth(), size = 32)
                Text("${Days.monthDay(pocket.cycle.start)}부터 쓴 돈", style = MaterialTheme.typography.bodySmall, color = ink.soft)
                if (card.credit) Text("결제일을 알려 주면 다음 카드값을 세어 드려요", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** 카드 한 장에 결제일마다 무엇이 청구되는지. */
@Composable
fun CardScreen(pocket: Pocket, go: Navigator, id: Long) {
    val card = pocket.cards[id] ?: return
    var ahead by rememberSaveable { mutableIntStateOf(0) }
    val bill = remember(pocket, ahead) { Bills.next(card, pocket.today, pocket.ledger.entries, ahead) }
    val plain = remember(pocket) { pocket.ledger.entries.filter { it.cardId == id } }
    Column(Modifier.fillMaxSize()) {
        TopBar(card.name, go::back) { IconButton({ go.editCard(id) }) { Icon(AppIcons.Edit, "카드 고치기") } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                if (bill != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ ahead-- }, enabled = bill.from > pocket.firstDay) { Icon(AppIcons.Back, "앞 결제일") }
                        Text("${Days.monthDay(bill.payDate)} 결제", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        IconButton({ ahead++ }, enabled = ahead < 24) { Icon(AppIcons.Forward, "다음 결제일") }
                    }
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        BigNumber("${Money.grouped(bill.amount)}원", Modifier.fillMaxWidth(), size = 36)
                        Text(period(bill), style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft)
                    }
                }
                val rows = bill?.items ?: plain.map { it to if (it.income) -it.amount else it.amount }
                if (rows.isEmpty()) Empty("이 카드로 쓴 기록이 없어요", "")
                else Group(Modifier.padding(top = 8.dp)) {
                    rows.forEachIndexed { i, (e, share) -> if (i > 0) Line(); EntryRow(e, pocket.cards, { go.entry(e.id) }, withDate = true, withMethod = false, amount = kotlin.math.abs(share)) }
                }
            }
        }
    }
}

private val NAMES = listOf("신한카드", "KB국민카드", "삼성카드", "현대카드", "롯데카드", "우리카드", "하나카드", "NH농협카드", "BC카드", "IBK기업은행 카드")

@Composable
fun CardEditScreen(pocket: Pocket, actions: PocketActions, go: Navigator, id: Long) {
    val old = pocket.cards[id]
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var credit by rememberSaveable { mutableStateOf(old?.credit ?: true) }
    var day by rememberSaveable { mutableStateOf(old?.payDay?.takeIf { it > 0 }?.toString().orEmpty()) }
    var shift by rememberSaveable { mutableIntStateOf(old?.shift ?: 0) }
    var digits by rememberSaveable { mutableStateOf(old?.digits.orEmpty()) }
    var counted by rememberSaveable { mutableStateOf(old?.counted ?: true) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val payDay = day.toIntOrNull() ?: 0
    val badDay = credit && payDay !in 0..31
    val card = Card(id, name.trim(), credit, if (credit) payDay.coerceIn(0, 31) else 0, if (credit) shift else 0, digits, counted)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (old == null) "카드 더하기" else "카드 고치기", go::back, close = true) { if (old != null) IconButton({ deleting = true }) { Icon(AppIcons.Trash, "카드 지우기") } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LineField(name, { name = it.replace("\n", "").take(20) }, "카드 이름", error = if (tried && name.isBlank()) "카드 이름을 적어 주세요" else "")
                if (name.isBlank()) Choices(NAMES, "", { name = it })
                Choices(listOf("신용카드", "체크카드"), if (credit) "신용카드" else "체크카드", { credit = it == "신용카드" })
                if (credit) {
                    NumberField(day, { day = it }, "결제일", "일", max = 2, placeholder = "14", error = if (badDay) "1일부터 31일 사이로 적어 주세요" else "", help = "카드값이 통장에서 나가는 날이에요")
                    if (payDay in 1..31) Card {
                        val next = Bills.next(card, pocket.today, emptyList()) ?: return@Card
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${Days.monthDay(next.payDate)}에는 ${Days.monthDay(next.from)}부터 ${Days.monthDay(next.to)}까지 쓴 돈이 나가요", style = MaterialTheme.typography.bodyLarge)
                            Text("명세서의 이용 기간과 다르면 마감일을 옮겨 주세요.", style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SecondaryButton("하루 앞으로", { if (shift > -15) shift-- })
                                SecondaryButton("하루 뒤로", { if (shift < 15) shift++ })
                            }
                        }
                    }
                }
                LineField(
                    digits, { typed -> digits = typed.filter { it in '0'..'9' }.take(4) }, "문자에 나오는 번호 네 자리", placeholder = "없어도 돼요",
                    help = "같은 카드사 카드가 둘 이상일 때 어느 카드인지 가려요", keyboard = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                Toggle("이 카드로 쓴 돈은 내 용돈에서 빼기", "생활비 카드나 회사 카드면 끄세요. 기록마다 바꿀 수도 있어요", counted) { counted = it }
            }
        }
        Centered { PrimaryButton("저장", { tried = true; if (name.isNotBlank() && !badDay) actions.save(card, go::back) }, Modifier.fillMaxWidth().padding(16.dp)) }
    }
    if (deleting && old != null) Confirm("${old.name}, 지울까요?", "이 카드로 쓴 기록은 남고, 카드값만 세지 않아요.", "지우기", { go.tab(Tab.CARDS); actions.delete(old) }, { deleting = false })
}
