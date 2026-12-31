package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.domain.Cycles
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.NumberField
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

/** 용돈이 얼마이고 언제 받는지. 처음 열었을 때와 나중에 고칠 때 같은 화면을 쓴다. */
@Composable
fun PlanScreen(pocket: Pocket, actions: PocketActions, go: Navigator, first: Boolean, openBackup: () -> Unit = {}) {
    val now = pocket.budget(pocket.cycle)
    var amount by rememberSaveable { mutableStateOf(now?.toString().orEmpty()) }
    var day by rememberSaveable { mutableStateOf(if (first && pocket.ledger.isEmpty) "" else pocket.startDay.toString()) }
    var carry by rememberSaveable { mutableStateOf(pocket.ledger.plan.carryFrom.isNotEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val money = amount.toLongOrNull() ?: 0
    val start = day.toIntOrNull()?.takeIf { it in 1..31 }
    Column(Modifier.fillMaxSize().imePadding()) {
        if (!first) TopBar("용돈 정하기", go::back, close = true)
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (first) Column(Modifier.padding(start = 4.dp, top = 40.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("한 달 용돈이 얼마예요?", style = MaterialTheme.typography.headlineMedium)
                    Text("다음 용돈까지 하루에 얼마씩 쓰면 되는지 세어 드려요.", style = MaterialTheme.typography.bodyLarge, color = LocalInk.current.soft)
                }
                NumberField(amount, { amount = it }, "한 달 용돈", "원", large = true, error = if (tried && money == 0L) "금액을 적어 주세요" else "")
                NumberField(
                    day, { day = it }, "받는 날", "일", max = 2, placeholder = "25", error = if ((tried || day.isNotEmpty()) && start == null) "1일부터 31일 사이로 적어 주세요" else "",
                    help = start?.let { s -> Cycles.of(pocket.today, s).let { "이번 용돈은 ${Days.monthDay(it.start)}부터 ${Days.monthDay(it.end)}까지예요" } } ?: "월급날이나 용돈 받는 날이에요",
                )
                if (start != null && money > 0) Cycles.of(pocket.today, start).let { c ->
                    Text("날마다 나누면 하루 ${Money.grouped(money / c.days / 100 * 100)}원이에요", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
                }
                Toggle("남거나 모자란 돈을 다음 용돈으로 넘기기", "끄면 용돈 받는 날마다 새로 세요", carry) { carry = it }
                if (!first) Text("바꾼 금액은 이번 용돈부터 쓰고, 지난 기간의 셈은 그대로 두어요.", style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
            }
        }
        Centered {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton(if (first) "시작하기" else "저장", { tried = true; if (money > 0 && start != null) actions.savePlan(money, start, carry) { if (!first) go.back() } }, Modifier.fillMaxWidth())
                if (first && pocket.ledger.isEmpty) TextButton(openBackup) { Text("백업 파일로 되살리기", style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}
