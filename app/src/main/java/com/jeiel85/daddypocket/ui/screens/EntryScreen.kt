package com.jeiel85.daddypocket.ui.screens

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Source
import com.jeiel85.daddypocket.domain.Categories
import com.jeiel85.daddypocket.domain.DateInput
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.domain.Receipt
import com.jeiel85.daddypocket.domain.ReceiptParser
import com.jeiel85.daddypocket.ui.components.AppIcons
import com.jeiel85.daddypocket.ui.components.Card
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Choices
import com.jeiel85.daddypocket.ui.components.DateField
import com.jeiel85.daddypocket.ui.components.LineField
import com.jeiel85.daddypocket.ui.components.MethodPicker
import com.jeiel85.daddypocket.ui.components.NumberField
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.SecondaryButton
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

/** 문자에 나온 카드와 이름이 맞는 카드. */
fun sameCard(receipt: Receipt, cards: List<Card>): Card? =
    (if (receipt.digits.isEmpty()) null else cards.firstOrNull { it.digits == receipt.digits }) ?: cards.firstOrNull { receipt.card.isNotEmpty() && it.name == receipt.card && it.digits.isEmpty() }

fun clipboard(context: Context): String =
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().take(MAX_SHARED)

const val MAX_SHARED = 20_000

/** 쓴 돈이나 들어온 돈을 적는다. [shared]는 다른 앱에서 공유받거나 복사해 온 문자 한 건. */
@Composable
fun EntryScreen(pocket: Pocket, actions: PocketActions, go: Navigator, id: Long, shared: String, onPaste: (String) -> Unit, focus: Boolean = true) {
    val old = remember(id) { pocket.ledger.entries.firstOrNull { it.id == id } }
    val receipt = remember(shared) { if (shared.isEmpty()) null else ReceiptParser.parse(shared, pocket.today) }
    val found = remember(receipt) { receipt?.let { sameCard(it, pocket.ledger.cards) } }
    // 손으로 적을 때는 바로 앞에 적은 것과 같은 방법으로 낼 때가 많다.
    val before = remember(pocket) { pocket.ledger.entries.filter { it.source == Source.MANUAL && !it.income }.maxByOrNull { it.id } }
    val context = LocalContext.current

    var income by rememberSaveable { mutableStateOf(old?.income ?: false) }
    var amount by rememberSaveable(shared) { mutableStateOf((old?.amount ?: receipt?.amount)?.takeIf { it > 0 }?.toString().orEmpty()) }
    var place by rememberSaveable(shared) { mutableStateOf(old?.place ?: receipt?.place.orEmpty()) }
    var category by rememberSaveable(shared) { mutableStateOf(old?.category ?: receipt?.let { r -> Categories.lastAt(r.place, pocket.ledger.entries)?.category ?: Categories.guess(r.place) }.orEmpty()) }
    var method by rememberSaveable(shared) { mutableStateOf(old?.method ?: receipt?.let { if (it.withdrawal) Method.TRANSFER else Method.CARD } ?: before?.method ?: Method.CARD) }
    var cardId by rememberSaveable(shared) { mutableStateOf(if (old != null) old.cardId else if (receipt != null) found?.id else before?.cardId ?: pocket.ledger.cards.singleOrNull()?.id?.takeIf { before == null }) }
    var months by rememberSaveable(shared) { mutableStateOf((old?.months ?: receipt?.months ?: 1).takeIf { it > 1 }?.toString().orEmpty()) }
    var counted by rememberSaveable(shared) { mutableStateOf(old?.counted ?: receipt?.let { r -> Categories.lastAt(r.place, pocket.ledger.entries)?.counted ?: found?.counted ?: !r.withdrawal } ?: before?.counted ?: true) }
    var date by rememberSaveable(shared) { mutableStateOf(Days.dotted(old?.date ?: receipt?.date ?: pocket.today)) }
    var memo by rememberSaveable(shared) { mutableStateOf(old?.memo.orEmpty()) }
    var cancelled by rememberSaveable { mutableStateOf(old?.cancelled ?: false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val money = amount.toLongOrNull() ?: 0
    val parsedDate = DateInput.parseLoose(date, pocket.today)
    val split = (months.toIntOrNull() ?: 1).coerceIn(1, 60)
    val card = pocket.cards[cardId]
    val canSplit = !income && method == Method.CARD && card?.credit != false

    fun save() {
        tried = true
        if (money == 0L || parsedDate == null || saving) return
        saving = true
        val entry = (old ?: Entry(date = parsedDate, amount = money)).copy(
            date = parsedDate, amount = money, income = income, place = place.trim(), category = category, method = method, cardId = cardId.takeIf { method == Method.CARD },
            months = if (canSplit) split else 1, counted = counted, memo = memo.trim(), cancelled = cancelled,
        )
        actions.save(entry, receipt, go::back) { saving = false }
    }
    fun paste() {
        val text = clipboard(context)
        if (ReceiptParser.split(text).isEmpty()) actions.notify("복사한 글에서 금액을 찾지 못했어요") else onPaste(text)
    }

    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focus && old == null && shared.isEmpty()) requester.requestFocus() }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (old == null) "적기" else "기록 고치기", go::back, close = true) {
            if (old == null) IconButton(::paste) { Icon(AppIcons.Paste, "복사한 카드 문자 읽기") }
            else IconButton({ go.back(); actions.delete(old) }) { Icon(AppIcons.Trash, "기록 지우기") }
        }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Choices(listOf("쓴 돈", "들어온 돈"), if (income) "들어온 돈" else "쓴 돈", { income = it == "들어온 돈" })
                if (receipt != null) Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                receipt.cancelled -> "취소된 결제 문자예요"
                                receipt.foreign.isNotEmpty() -> "해외 결제 ${receipt.foreign}이에요. 원화로 얼마인지 적어 주세요"
                                else -> "문자에서 읽었어요. 맞는지 봐 주세요"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(shared.replace("[Web발신]", "").trim().take(300), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
                    }
                }
                NumberField(amount, { amount = it }, "금액", "원", Modifier.focusRequester(requester), large = true, error = if (tried && money == 0L) "금액을 적어 주세요" else "")
                Choices(STEPS.keys.toList(), "", { amount = (money + STEPS.getValue(it)).coerceAtMost(999_999_999).toString() })
                LineField(place, { typed ->
                    place = typed.take(40)
                    if (category.isBlank()) Categories.lastAt(place, pocket.ledger.entries)?.let { category = it.category; counted = it.counted }
                }, if (income) "어디서" else "쓴 곳", placeholder = if (income) "예: 나눠 낸 돈" else "")
                val often = pocket.places.filter { it != place }
                if (!income && place.isBlank() && often.isNotEmpty()) Choices(often, "", { picked ->
                    place = picked
                    Categories.lastAt(picked, pocket.ledger.entries)?.let { category = it.category; counted = it.counted; method = it.method; cardId = it.cardId }
                })
                if (!income) {
                    Label("분류")
                    CategoryPicker(category, Categories.options(pocket.ledger.entries)) { category = it }
                    Label("무엇으로 냈나요?")
                    MethodPicker(pocket.ledger.cards, method, cardId, receipt?.card.orEmpty()) { m, c ->
                        if (c != cardId && old == null) pocket.cards[c]?.let { counted = it.counted }
                        method = m; cardId = c
                    }
                    if (canSplit) NumberField(
                        months, { months = it }, "할부", "개월", max = 2, placeholder = "일시불",
                        help = if (split > 1 && money > 0) "한 달에 ${Money.grouped(money / split)}원씩 ${split}달 동안 나눠 세요. 이자는 넣지 않아요" else "",
                    )
                }
                Toggle(if (income) "용돈에 보태기" else "내 용돈에서 빼기", if (income) "" else "생활비나 회사 돈이면 끄세요. 적어 두기만 하고 용돈은 그대로예요", counted) { counted = it }
                DateField(date, { date = it }, pocket.today, showError = tried)
                LineField(memo, { memo = it.take(500) }, "메모", singleLine = false)
                if (old != null && !old.income) Toggle("취소한 결제", "지우지 않고 셈에서만 빼요", cancelled) { cancelled = it }
                if (old != null && old.source == Source.NOTICE && old.app.isNotEmpty()) FromApp(old.app, actions)
                Column(Modifier.padding(bottom = 8.dp)) {}
            }
        }
        Centered { PrimaryButton("저장", ::save, Modifier.fillMaxWidth().padding(16.dp), enabled = !saving) }
    }
}

@Composable
fun Label(text: String) = Text(text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)

/** 분류를 고르거나 새 이름을 짓는다. */
@Composable
fun CategoryPicker(category: String, options: List<String>, onChange: (String) -> Unit) {
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val shown = if (category.isBlank() || category in options) options else options + category
    Choices(shown + NEW, if (naming) NEW else category, { if (it == NEW) naming = !naming else { naming = false; onChange(if (it == category) "" else it) } })
    if (naming) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        LineField(name, { name = it.replace("\n", "").take(12) }, "새 분류 이름", Modifier.weight(1f))
        SecondaryButton("넣기", { if (name.isNotBlank()) { onChange(name.trim()); naming = false; name = "" } })
    }
}

private val STEPS = linkedMapOf("+천" to 1_000L, "+오천" to 5_000L, "+만" to 10_000L, "+오만" to 50_000L)

private const val NEW = "직접 짓기"

@Composable
private fun FromApp(app: String, actions: PocketActions) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${appName(context, app)} 알림을 읽고 적었어요", style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
        SecondaryButton("이 앱 알림은 읽지 않기", { actions.muteApp(app) })
    }
}

/** 앱 이름. 지웠거나 볼 수 없는 앱이면 패키지 이름. */
fun appName(context: Context, app: String): String =
    runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() } }.getOrDefault(app)
