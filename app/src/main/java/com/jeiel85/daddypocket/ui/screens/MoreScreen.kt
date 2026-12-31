package com.jeiel85.daddypocket.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.jeiel85.daddypocket.AppLock
import com.jeiel85.daddypocket.BuildConfig
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.data.ThemeMode
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Choice
import com.jeiel85.daddypocket.ui.components.Confirm
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Item
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

/** 파일 고르기 창을 여는 일. 결과는 [PocketActions]로 간다. */
class FilePickers(val createBackup: () -> Unit, val openBackup: () -> Unit, val exportCsv: () -> Unit)

@Composable
fun MoreScreen(pocket: Pocket, settings: Settings, listening: Boolean, actions: PocketActions, go: Navigator, pickers: FilePickers, canUndoRestore: Boolean) {
    val context = LocalContext.current
    var clearing by rememberSaveable { mutableStateOf(false) }
    var undoing by rememberSaveable { mutableStateOf(false) }
    val row = Modifier.padding(horizontal = 16.dp)
    Column(Modifier.fillMaxSize()) {
        TopBar("더보기")
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                Group {
                    Item("한 달 용돈", "매달 ${pocket.startDay}일" + if (pocket.ledger.plan.carryFrom.isEmpty()) "" else " · 남은 돈 넘기기", value = "${Money.grouped(pocket.budget(pocket.cycle) ?: 0)}원", onClick = go::plan)
                    Line()
                    Item("매달 나가는 돈", pocket.ledger.fixed.count { it.active }.let { if (it == 0) "휴대폰 요금, 구독료를 저절로 적어요" else "${it}개" }, value = pocket.ledger.fixed.filter { it.active }.sumOf { it.amount }.let { if (it == 0L) "" else "${Money.grouped(it)}원" }, onClick = go::fixed)
                    Line()
                    Item("카드 알림으로 적기", if (settings.autoRecord && listening) "켜져 있어요" else if (settings.autoRecord) "휴대폰 설정에서 알림 접근이 꺼져 있어요" else "꺼져 있어요", onClick = go::auto)
                }

                SectionTitle("알림")
                Group {
                    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                        Item("휴대폰 설정에서 알림이 꺼져 있어요", "눌러서 켜기") {
                            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }.onFailure { actions.notify("설정을 열지 못했어요") }
                        }
                        Line()
                    }
                    Toggle("카드 결제일 사흘 전", "나갈 카드값을 아침 9시쯤 알려요", settings.notifyBill, row) { v -> actions.updateSettings { it.copy(notifyBill = v) } }
                    Line()
                    Toggle("밤 9시쯤 하루 정리", "오늘 쓴 돈과 내일부터 쓸 하루치를 알려요", settings.notifyEvening, row) { v -> actions.updateSettings { it.copy(notifyEvening = v) } }
                }

                SectionTitle("백업")
                Group {
                    if (settings.backupUri.isEmpty()) Item("자동 백업 켜기", "파일을 한 번 정해 두면 장부가 바뀔 때마다 저장해요. 구글 드라이브에 두면 휴대폰을 잃어버려도 남아요", onClick = pickers.createBackup)
                    else {
                        Item(settings.backupName, backupStatus(settings, pocket.ledger.isEmpty, pocket.today), "지금 백업", onClick = actions::backUpNow)
                        Line()
                        Item("백업 파일 바꾸기", onClick = pickers.createBackup)
                        Line()
                        Item("자동 백업 끄기", "이미 만든 파일은 그대로 남아요", onClick = actions::stopAutoBackup)
                    }
                    Line()
                    Item("백업 파일로 되살리기", "새 휴대폰으로 옮길 때도 써요", onClick = pickers.openBackup)
                    if (canUndoRestore) { Line(); Item("되살리기 전으로 돌아가기", "마지막으로 되살리기 직전의 장부로 바꿔요") { undoing = true } }
                    Line()
                    Item("CSV로 내보내기", "엑셀에서 바로 열려요", onClick = pickers.exportCsv)
                }

                SectionTitle("화면")
                Group {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("밝기", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        listOf(ThemeMode.SYSTEM to "자동", ThemeMode.LIGHT to "밝게", ThemeMode.DARK to "어둡게").forEach { (mode, label) -> Choice(label, settings.theme == mode, { actions.updateSettings { it.copy(theme = mode) } }) }
                    }
                    Line()
                    Toggle("앱 잠그기", "휴대폰의 지문이나 비밀번호로 열어요. 위젯에서도 금액을 가려요", settings.appLock, row) { on ->
                        if (on && !AppLock.available(context)) actions.notify("휴대폰에 화면 잠금부터 걸어 주세요") else actions.updateSettings { it.copy(appLock = on) }
                    }
                }

                SectionTitle("정보")
                Group {
                    Item("장부 모두 지우기", "기록 ${pocket.ledger.entries.size}건, 카드 ${pocket.ledger.cards.size}장") { clearing = true }
                    Line()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("버전 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "장부는 이 휴대폰에만 저장되고, 이 앱은 인터넷을 쓰지 않아요. 백업·내보내기 파일은 암호가 걸려 있지 않으니 아무에게나 보내지 마세요.\n\n글꼴: Pretendard (SIL Open Font License 1.1)",
                            style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft,
                        )
                    }
                }
            }
        }
    }
    if (clearing) Confirm(
        "장부를 모두 지울까요?", "용돈, 기록 ${pocket.ledger.entries.size}건, 카드와 고정비가 이 휴대폰에서 사라지고 되돌릴 수 없어요. 따로 저장한 백업 파일은 그대로 남아요.",
        "모두 지우기", actions::clearAll, { clearing = false },
    )
    if (undoing) Confirm("되살리기 전으로 돌아갈까요?", "되살린 뒤에 새로 적은 기록은 사라져요.", "돌아가기", actions::undoRestore, { undoing = false })
}

private fun backupStatus(settings: Settings, empty: Boolean, today: String): String = when {
    settings.backupError.isNotEmpty() -> settings.backupError
    settings.lastBackupAt == 0L -> "기록이 생기면 저장해요"
    else -> {
        val day = Days.ofMillis(settings.lastBackupAt)
        "마지막 백업 " + (if (day == today) "오늘" else Days.dotted(day)) + if (settings.needsBackup && !empty) ". 앱을 나가면 바뀐 내용을 저장해요" else ""
    }
}
