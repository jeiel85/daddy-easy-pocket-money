package com.jeiel85.daddypocket.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.jeiel85.daddypocket.domain.Cycle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.domain.DateInput
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.ui.theme.LocalInk

/** 태블릿에서 줄이 너무 길어지지 않게 가운데로 모은다. */
@Composable
fun Centered(modifier: Modifier = Modifier, max: Dp = 640.dp, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = max).fillMaxWidth()) { content() }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, close: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) = Centered {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack == null) 20.dp else 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconButton(onBack) { Icon(if (close) AppIcons.Close else AppIcons.Back, if (close) "닫기" else "뒤로") }
        Text(
            title, Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp).semantics { heading() },
            style = if (onBack == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String = "") {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        if (trailing.isNotEmpty()) Text(trailing, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
    }
}

@Composable
fun Line(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 1.dp, LocalInk.current.line)

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, multiple: Boolean = false) {
    val ink = LocalInk.current
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) ink.ink else ink.sheet)
            .border(1.dp, if (selected) ink.ink else ink.line, RoundedCornerShape(8.dp))
            .then(if (multiple) Modifier.toggleable(selected, role = Role.Checkbox) { onClick() } else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.bodyMedium, color = if (selected) ink.onInk else ink.ink, textAlign = TextAlign.Center) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Choice(it, it == selected, { onSelect(it) }) }
    }
}

/** 밑줄만 있는 입력칸. */
@Composable
fun LineField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String = "",
    help: String = "",
    singleLine: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    val ink = LocalInk.current
    TextField(
        value, onChange, modifier.fillMaxWidth(),
        textStyle = textStyle,
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder, style = textStyle, color = ink.soft) }),
        supportingText = (error.ifEmpty { help }).takeIf { it.isNotEmpty() }?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        isError = error.isNotEmpty(),
        singleLine = singleLine,
        keyboardOptions = keyboard, visualTransformation = transformation,
        trailingIcon = trailing,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, errorContainerColor = Color.Transparent,
            focusedIndicatorColor = ink.ink, unfocusedIndicatorColor = ink.line,
            focusedLabelColor = ink.soft, unfocusedLabelColor = ink.soft,
        ),
    )
}

/** 날짜를 손으로 쳐도 되고 달력에서 골라도 된다. 읽은 결과를 바로 아래에 보여 준다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    text: String, onChange: (String) -> Unit, today: String, modifier: Modifier = Modifier,
    label: String = "날짜", optional: Boolean = false, showError: Boolean = false, parse: (String, String) -> String? = DateInput::parseLoose,
) {
    var picking by remember { mutableStateOf(false) }
    val parsed = parse(text, today)
    LineField(
        text, onChange, label, modifier,
        placeholder = "예: 261228, 12월 28일, 어제",
        help = parsed?.let { Days.long(it) }.orEmpty(),
        error = if (parsed == null && (text.isNotBlank() || (showError && !optional))) "날짜를 읽지 못했어요. 261228처럼 적어 주세요" else "",
        trailing = { IconButton({ picking = true }) { Icon(AppIcons.Calendar, "달력에서 고르기") } },
    )
    if (picking) {
        val state = rememberDatePickerState(Days.toUtcMillis(parsed ?: today))
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(Days.dotted(Days.fromUtcMillis(it))) }
                    picking = false
                }) { Text("고르기") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("취소") } },
        ) { DatePicker(state) }
    }
}

/** 글씨를 키워도 한 줄에 들어가게 옆 여백을 줄였다. */
private val ButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min = 52.dp), enabled, shape = RoundedCornerShape(10.dp), contentPadding = ButtonPadding) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(10.dp), contentPadding = ButtonPadding, border = androidx.compose.foundation.BorderStroke(1.dp, LocalInk.current.line)) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 6.dp).size(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val ink = LocalInk.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ink.sheet).border(1.dp, ink.line, RoundedCornerShape(12.dp)), content = content)
}

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, actions: @Composable ColumnScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft, textAlign = TextAlign.Center)
        actions()
    }
}

@Composable
fun Confirm(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton({ onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("취소") } },
    )
}

@Composable
fun Toggle(title: String, detail: String, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft)
    }
    Switch(on, null)
}

/** 숫자만 받아 세 자리마다 쉼표를 보인다. 저장되는 글에는 쉼표가 없다. */
object Grouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val shown = if (raw.isEmpty()) "" else raw.reversed().chunked(3).joinToString(",").reversed()
        // 원문 i번째 자리 앞에 놓이는 쉼표 수. 뒤에서부터 세 자리씩 끊기므로 남은 자릿수로 센다.
        fun commasBefore(i: Int): Int = if (raw.isEmpty()) 0 else (raw.length - 1) / 3 - ((raw.length - i) / 3).coerceAtMost((raw.length - 1) / 3)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = (offset + commasBefore(offset)).coerceIn(0, shown.length)
            override fun transformedToOriginal(offset: Int) = shown.take(offset).count { it != ',' }
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}

/** 쉼표를 보이는 자연수 칸. */
@Composable
fun NumberField(
    digits: String, onChange: (String) -> Unit, label: String, unit: String, modifier: Modifier = Modifier, placeholder: String = "", error: String = "", help: String = "",
    max: Int = 9, large: Boolean = false,
) = LineField(
    digits, { typed -> onChange(typed.mapNotNull { c -> Character.digit(c, 10).takeIf { it >= 0 } }.joinToString("").trimStart('0').take(max)) }, label, modifier, placeholder, error, help,
    textStyle = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), transformation = Grouping,
    trailing = { Text(unit, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft) },
)

/** 한 줄에 들어갈 만큼만 큰 금액. 글씨를 키운 휴대폰에서도 끊기지 않는다. */
@Composable
fun BigNumber(text: String, modifier: Modifier = Modifier, size: Int = 46, color: Color = Color.Unspecified) = BoxWithConstraints(modifier) {
    val base = MaterialTheme.typography.displaySmall.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp)
    val width = rememberTextMeasurer().measure(text, base, maxLines = 1, softWrap = false).size.width
    val room = with(LocalDensity.current) { maxWidth.toPx() }
    val fit = if (width > room) room / width * 0.98f else 1f
    Text(text, style = base.copy(fontSize = base.fontSize * fit, lineHeight = base.lineHeight * fit), color = color, maxLines = 1, softWrap = false)
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Card(modifier.padding(horizontal = 16.dp), content)

/** 눌러서 여는 한 줄. */
@Composable
fun Item(title: String, detail: String = "", action: String = "", value: String = "", onClick: () -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = ink.soft)
        }
        if (value.isNotEmpty()) Text(value, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall)
        if (action.isEmpty()) Icon(AppIcons.Forward, null, tint = ink.soft)
        else Text(action, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleSmall)
    }
}

/** 용돈 기간을 앞뒤로 넘긴다. */
@Composable
fun CycleBar(cycle: Cycle, canGoBack: Boolean, canGoForward: Boolean, onBack: () -> Unit, onForward: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onBack, enabled = canGoBack) { Icon(AppIcons.Back, "앞 기간") }
    Text(cycleName(cycle), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    IconButton(onForward, enabled = canGoForward) { Icon(AppIcons.Forward, "다음 기간") }
}

/** 달과 꼭 맞으면 "2026년 12월", 아니면 "11월 25일 – 12월 24일". */
fun cycleName(cycle: Cycle): String {
    val (y, m, d) = cycle.start.split("-").map { it.toInt() }
    return if (d == 1) "${y}년 ${m}월" else "${Days.monthDay(cycle.start)} – ${Days.monthDay(cycle.end)}"
}
