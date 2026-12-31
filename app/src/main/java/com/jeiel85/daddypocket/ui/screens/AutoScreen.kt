package com.jeiel85.daddypocket.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
import android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.notification.CardListener
import com.jeiel85.daddypocket.ui.components.Centered
import com.jeiel85.daddypocket.ui.components.Group
import com.jeiel85.daddypocket.ui.components.Item
import com.jeiel85.daddypocket.ui.components.Line
import com.jeiel85.daddypocket.ui.components.PrimaryButton
import com.jeiel85.daddypocket.ui.components.SectionTitle
import com.jeiel85.daddypocket.ui.components.Toggle
import com.jeiel85.daddypocket.ui.components.TopBar
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketActions

/** 알림 접근을 켜기 전에 무엇을 읽고 무엇을 남기는지 알린다. */
@Composable
fun AutoScreen(pocket: Pocket, settings: Settings, listening: Boolean, actions: PocketActions, go: Navigator) {
    val context = LocalContext.current
    val apps = remember(pocket, settings) { (pocket.ledger.entries.map { it.app }.filter { it.isNotEmpty() } + settings.mutedApps).distinct().map { it to appName(context, it) }.sortedBy { it.second } }
    val on = settings.autoRecord && listening
    Column(Modifier.fillMaxSize()) {
        TopBar("카드 알림으로 적기", go::back)
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(if (on) "카드 알림을 읽고 있어요" else "카드 알림이 오면 저절로 적어요", style = MaterialTheme.typography.headlineSmall)
                    Point("무엇을 읽나요", "카드사 문자와 카드·은행·페이 앱이 띄우는 결제 알림이에요. 휴대폰은 알림 전체에 대한 접근을 한 번에 묻지만, 결제 알림이 아니면 보자마자 버려요.")
                    Point("무엇을 남기나요", "금액, 날짜, 가게, 어느 카드인지만 장부에 적어요. 알림에 있던 글은 저장하지 않아요.")
                    Point("밖으로 나가나요", "이 앱에는 인터넷 권한이 없어요. 읽은 것은 이 휴대폰을 벗어나지 않아요.")
                    Point("두 번 적히지 않나요", "한 번 쓴 돈으로 문자와 앱 알림이 함께 와도 한 건으로 묶고, 승인이 취소되면 셈에서 빼요. 카드값이 통장에서 나간 알림은 적지 않아요.")
                }
                if (!on) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("알림 접근 켜러 가기", { actions.updateSettings { it.copy(autoRecord = true) }; openListenerSettings(context, actions) }, Modifier.fillMaxWidth())
                    Text(
                        "휴대폰 설정이 열리면 '아빠 용돈'을 켜 주세요. '제한된 설정'이라며 켜지지 않으면 앱 정보 화면 오른쪽 위 점 세 개에서 '제한된 설정 허용'을 누른 뒤 다시 켜면 돼요.",
                        style = MaterialTheme.typography.bodySmall, color = LocalInk.current.soft,
                    )
                }
                SectionTitle("설정")
                Group {
                    if (settings.autoRecord) { Toggle("알림 읽어 적기", "끄면 알림이 와도 적지 않아요", true, Modifier.padding(horizontal = 16.dp)) { actions.updateSettings { it.copy(autoRecord = false) } }; Line() }
                    Toggle("적을 때마다 조용히 알리기", "소리 없이 떠서 그 자리에서 고치거나 지울 수 있어요", settings.notifyRecorded, Modifier.padding(horizontal = 16.dp)) { v -> actions.updateSettings { it.copy(notifyRecorded = v) } }
                    if (listening) { Line(); Item("휴대폰의 알림 접근 설정", "접근을 아주 끊을 때") { openListenerSettings(context, actions) } }
                    else { Line(); Item("앱 정보 열기", "제한된 설정을 허용할 때") { open(context, Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)), actions) } }
                }
                if (apps.isNotEmpty()) {
                    SectionTitle("알림을 읽는 앱")
                    Group {
                        apps.forEachIndexed { i, (id, name) ->
                            if (i > 0) Line()
                            Toggle(name, "", id !in settings.mutedApps, Modifier.padding(horizontal = 16.dp)) { v -> actions.updateSettings { it.copy(mutedApps = if (v) it.mutedApps - id else it.mutedApps + id) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Point(title: String, body: String) = Column {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.soft)
}

private fun open(context: Context, intent: Intent, actions: PocketActions) { runCatching { context.startActivity(intent) }.onFailure { actions.notify("설정을 열지 못했어요") } }

private fun openListenerSettings(context: Context, actions: PocketActions) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val detail = Intent(ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, CardListener.component(context).flattenToString())
        if (runCatching { context.startActivity(detail) }.isSuccess) return
    }
    open(context, Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS), actions)
}
