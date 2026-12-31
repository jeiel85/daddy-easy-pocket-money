package com.jeiel85.daddypocket.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.BundleCompat
import com.jeiel85.daddypocket.MainActivity
import com.jeiel85.daddypocket.PocketApp
import com.jeiel85.daddypocket.R
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Recorded
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.domain.ReceiptParser
import kotlinx.coroutines.launch

/**
 * 결제 알림을 읽어 장부에 옮긴다. 사용자가 앱에서 켜고 휴대폰 설정에서도 허용해야 움직인다.
 * 결제 알림이 아닌 글은 보자마자 버리고, 결제 알림도 읽은 값만 남긴다. 앱에 인터넷 권한이 없어 밖으로 나갈 길이 없다.
 */
class CardListener : NotificationListenerService() {
    /** 휴대폰을 막 켰거나 방금 허용했을 때, 아직 지우지 않은 알림부터 읽는다. */
    override fun onListenerConnected() {
        runCatching { activeNotifications }.onFailure { Log.w(TAG, "떠 있는 알림을 읽지 못함", it) }.getOrNull()?.sortedBy { it.postTime }?.forEach(::read)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = read(sbn)

    private fun read(sbn: StatusBarNotification) {
        val app = applicationContext as PocketApp
        val settings = app.settings.settings.value
        if (!settings.autoRecord || sbn.packageName == packageName || sbn.packageName in settings.mutedApps) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val at = sbn.notification.`when`.takeIf { it > 0 } ?: sbn.postTime
        val texts = NoticeText.of(sbn.notification.extras).filter(ReceiptParser::isPayment)
        if (texts.isEmpty()) return
        app.scope.launch {
            texts.forEach { text -> runCatching { app.receive(sbn.packageName, text, at) }.onFailure { Log.e(TAG, "알림을 옮기지 못함", it) } }
        }
    }

    companion object {
        private const val TAG = "CardListener"

        fun allowed(context: Context): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        fun component(context: Context) = ComponentName(context, CardListener::class.java)
    }
}

/** 알림에서 글을 꺼낸다. 문자 앱은 한 알림에 여러 문자를 담는다. */
object NoticeText {
    fun of(extras: Bundle): List<String> {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val messages = BundleCompat.getParcelableArray(extras, Notification.EXTRA_MESSAGES, Bundle::class.java).orEmpty()
            .mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }
        // 문자 앱의 제목은 보낸 번호라 "(2)"처럼 바뀌기도 한다. 글만으로 알 수 있으면 제목을 붙이지 않는다.
        if (messages.isNotEmpty()) return messages.map { if (ReceiptParser.isPayment(it)) it else "$title\n$it" }
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        return listOf(if (ReceiptParser.isPayment(body)) body else "$title\n$body")
    }
}

/** 저절로 적은 것을 소리 없이 보여 주고, 그 자리에서 고치게 한다. */
object RecordedNotice {
    const val CHANNEL_ID = "recorded"
    private const val BASE = 500_000
    const val ACTION_COUNTED = "com.jeiel85.daddypocket.COUNTED"
    const val ACTION_DELETE = "com.jeiel85.daddypocket.DELETE"
    const val EXTRA_ID = "entry"
    const val EXTRA_COUNTED = "counted"

    fun text(recorded: Recorded, ledger: Ledger, today: String): ReminderText = when (recorded) {
        is Recorded.Foreign -> ReminderText("해외 결제 ${recorded.price}", "원화 금액이 없는 알림이에요. 눌러서 금액을 적어 주세요")
        is Recorded.Cancelled -> ReminderText("${name(recorded.entry)} ${Money.grouped(recorded.entry.amount)}원 취소", "적어 둔 기록을 셈에서 뺐어요")
        is Recorded.Added, is Recorded.Merged -> {
            val e = checkNotNull(recorded.entry)
            val pocket = Pocket(ledger, today)
            val left = pocket.today().left
            ReminderText(
                "${name(e)} ${Money.grouped(e.amount)}원" + if (e.income) " 돌려받음" else "",
                when {
                    !e.counted -> "적어 두고 용돈에서는 빼지 않았어요"
                    !pocket.hasBudget -> "적어 두었어요"
                    left >= 0 -> "오늘 ${Money.grouped(left)}원 남았어요"
                    else -> "오늘 몫보다 ${Money.grouped(-left)}원 더 썼어요"
                },
            )
        }
    }

    private fun name(entry: Entry) = entry.place.ifBlank { "결제" }

    @SuppressLint("MissingPermission")
    fun show(context: Context, recorded: Recorded, ledger: Ledger, settings: Settings) {
        // 해외 결제는 사람이 적어야 하므로 조용한 알림을 꺼 두었어도 알린다.
        if (!settings.notifyRecorded && recorded !is Recorded.Foreign) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "저절로 적은 기록", NotificationManager.IMPORTANCE_LOW).apply { description = "카드 알림을 읽어 적을 때마다 소리 없이 보여 줍니다" },
        )
        val text = text(recorded, ledger, Days.today())
        val entry = recorded.entry
        val number = BASE + (entry?.id ?: 0L).toInt()
        // 묶인 기록은 앞서 띄운 알림이 아직 있을 때만 그 글을 고친다. 지운 알림을 되살리지 않는다.
        if (recorded is Recorded.Merged && context.getSystemService(NotificationManager::class.java).activeNotifications.none { it.id == number }) return
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (recorded is Recorded.Foreign) open.setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, recorded.text)
        else open.setAction(MainActivity.ACTION_ENTRY).putExtra(EXTRA_ID, entry?.id ?: 0L)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(text.title).setContentText(text.body).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(PendingIntent.getActivity(context, number, open, FLAGS))
        if (entry != null && recorded !is Recorded.Cancelled) {
            val counted = entry.counted
            builder.addAction(0, if (counted) "용돈 아님" else "용돈에서 빼기", action(context, number, ACTION_COUNTED, entry.id, !counted))
            builder.addAction(0, "지우기", action(context, number, ACTION_DELETE, entry.id, false))
        }
        manager.notify(number, builder.build())
    }

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun action(context: Context, number: Int, action: String, id: Long, counted: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context, number, Intent(context, RecordedActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id).putExtra(EXTRA_COUNTED, counted), FLAGS,
    )

    fun dismiss(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel(BASE + id.toInt())
}

class RecordedActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(RecordedNotice.EXTRA_ID, 0)
        withApp(context) { app ->
            when (intent.action) {
                RecordedNotice.ACTION_COUNTED -> app.repository.setCounted(id, intent.getBooleanExtra(RecordedNotice.EXTRA_COUNTED, true))
                RecordedNotice.ACTION_DELETE -> app.repository.deleteById(id)
            }
            app.changed()
            RecordedNotice.dismiss(app, id)
        }
    }
}
