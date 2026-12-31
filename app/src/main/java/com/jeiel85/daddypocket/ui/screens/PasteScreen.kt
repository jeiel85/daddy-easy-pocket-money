package com.jeiel85.daddypocket.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.domain.Receipt
import com.jeiel85.daddypocket.domain.ReceiptParser
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Empty
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

/** 문자 여러 건을 한꺼번에 적는다. 이미 적힌 것과 취소 문자는 처음부터 빼 둔다. */
@Composable
fun PasteScreen(pocket: Pocket, text: String, actions: PocketActions, go: Navigator) {
    val receipts = remember(text) { ReceiptParser.split(text).map { ReceiptParser.parse(it, pocket.today) }.filter { it.amount != null } }
    fun known(r: Receipt) = pocket.ledger.entries.any { it.amount == r.amount && it.date == (r.date ?: pocket.today) && (it.place == r.place || it.place.isBlank() || r.place.isBlank()) }
    val doubtful = remember(text) { receipts.map { r -> if (r.cancelled) "취소 문자예요" else if (known(r)) "이미 적혀 있어요" else "" } }
    var off by rememberSaveable(text) { mutableStateOf(doubtful.indices.filter { doubtful[it].isNotEmpty() }) }
    var saving by remember { mutableStateOf(false) }
    val chosen = receipts.filterIndexed { i, _ -> i !in off }
    Column(Modifier.fillMaxSize()) {
        TopBar("문자 ${receipts.size}건", go::back, close = true)
        Centered(Modifier.weight(1f)) {
            if (receipts.isEmpty()) Empty("금액이 있는 문자를 찾지 못했어요", "카드사에서 온 문자를 길게 눌러 복사한 뒤 다시 열어 주세요.")
            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                Group {
                    receipts.forEachIndexed { i, r ->
                        if (i > 0) Line()
                        Row(
                            Modifier.fillMaxWidth().toggleable(i !in off, role = Role.Checkbox) { on -> off = if (on) off - i else off + i }.heightIn(min = 60.dp).padding(16.dp, 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(i !in off, null, Modifier.padding(end = 12.dp))
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(r.place.ifBlank { "쓴 곳을 읽지 못했어요" }, style = MaterialTheme.typography.bodyLarge)
                                Text(listOf(Days.monthDay(r.date ?: pocket.today), r.card, doubtful[i]).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
                            }
                            Text("${Money.grouped(r.amount ?: 0)}원", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        if (receipts.isNotEmpty()) Centered {
            PrimaryButton(
                "${chosen.size}건 적기 · ${Money.grouped(chosen.sumOf { it.amount ?: 0 })}원", { saving = true; actions.saveReceipts(chosen, go::back) },
                Modifier.fillMaxWidth().padding(16.dp), enabled = chosen.isNotEmpty() && !saving,
            )
        }
    }
}
