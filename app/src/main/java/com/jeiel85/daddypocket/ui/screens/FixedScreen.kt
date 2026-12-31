package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.domain.Categories
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.AppIcons
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Empty
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Item
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.LineField
import com.jeiel85.daddypocket.ui.components.MethodPicker
import com.jeiel85.daddypocket.ui.components.NumberField
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

@Composable
fun FixedScreen(pocket: Pocket, go: Navigator) {
    val list = pocket.ledger.fixed
    val active = list.filter { it.active }
    Column(Modifier.fillMaxSize()) {
        TopBar("매달 나가는 돈", go::back) { IconButton({ go.editFixed() }) { Icon(AppIcons.Plus, "고정비 더하기") } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                if (list.isEmpty()) Empty("매달 나가는 돈이 없어요", "휴대폰 요금이나 구독료를 적어 두면 그날 저절로 적고, 나가기 전에는 용돈에서 미리 떼어 두어요.") { PrimaryButton("고정비 더하기", { go.editFixed() }, Modifier.padding(top = 12.dp)) }
                else {
                    SectionTitle("한 달에 ${Money.grouped(active.sumOf { it.amount })}원", trailing = active.filter { it.counted }.sumOf { it.amount }.let { if (it == active.sumOf { f -> f.amount }) "모두 용돈에서" else "용돈에서 ${Money.grouped(it)}원" })
                    Group {
                        list.forEachIndexed { i, f ->
                            if (i > 0) Line()
                            Item(f.title, listOfNotNull("매달 ${f.day}일", pocket.cards[f.cardId]?.name, if (!f.active) "멈춤" else if (!f.counted) "용돈 아님" else null).joinToString(" · "), value = "${Money.grouped(f.amount)}원") { go.editFixed(f.id) }
                        }
                    }
                    Text("같은 금액의 카드 알림이 앞뒤 닷새 안에 오면 한 건으로 묶어요.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
                }
            }
        }
    }
}

@Composable
fun FixedEditScreen(pocket: Pocket, actions: PocketActions, go: Navigator, id: Long) {
    val old = pocket.ledger.fixed.firstOrNull { it.id == id }
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(old?.amount?.toString().orEmpty()) }
    var day by rememberSaveable { mutableStateOf(old?.day?.toString().orEmpty()) }
    var category by rememberSaveable { mutableStateOf(old?.category.orEmpty()) }
    var method by rememberSaveable { mutableStateOf(old?.method ?: Method.TRANSFER) }
    var cardId by rememberSaveable { mutableStateOf(old?.cardId) }
    var counted by rememberSaveable { mutableStateOf(old?.counted ?: true) }
    var active by rememberSaveable { mutableStateOf(old?.active ?: true) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val money = amount.toLongOrNull() ?: 0
    val on = day.toIntOrNull()?.takeIf { it in 1..31 }
    fun save() {
        tried = true
        if (title.isBlank() || money == 0L || on == null) return
        // 새로 만들면 오늘 몫부터 적는다. 이미 지난 날은 손으로 적었을 수 있어 거슬러 적지 않는다.
        actions.save(Fixed(id, title.trim(), money, category, on, method, cardId.takeIf { method == Method.CARD }, counted, active, old?.doneUntil ?: Days.plus(pocket.today, -1)), go::back)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (old == null) "고정비 더하기" else "고정비 고치기", go::back, close = true) { if (old != null) IconButton({ go.back(); actions.delete(old) }) { Icon(AppIcons.Trash, "고정비 지우기") } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LineField(title, { title = it.replace("\n", "").take(30) }, "이름", placeholder = "예: 휴대폰 요금", error = if (tried && title.isBlank()) "이름을 적어 주세요" else "")
                NumberField(amount, { amount = it }, "금액", "원", large = true, error = if (tried && money == 0L) "금액을 적어 주세요" else "")
                NumberField(
                    day, { day = it }, "나가는 날", "일", max = 2, error = if ((tried || day.isNotEmpty()) && on == null) "1일부터 31일 사이로 적어 주세요" else "",
                    help = if (on != null && on > 28) "그날이 없는 달에는 말일에 적어요" else if (old == null && on != null && on < pocket.today.takeLast(2).toInt()) "이번 달은 지났으니 다음 달부터 적어요" else "",
                )
                Label("분류")
                CategoryPicker(category, Categories.options(pocket.ledger.entries)) { category = it }
                Label("무엇으로 내나요?")
                MethodPicker(pocket.ledger.cards, method, cardId) { m, c -> method = m; cardId = c }
                Toggle("내 용돈에서 빼기", "나가기 전에도 용돈에서 미리 떼어 두어요", counted) { counted = it }
                if (old != null) Toggle("저절로 적기", "잠깐 끊었으면 꺼 두세요", active) { active = it }
            }
        }
        Centered { PrimaryButton("저장", ::save, Modifier.fillMaxWidth().padding(16.dp)) }
    }
}
