package com.jeiel85.daddypocket.notification

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.jeiel85.daddypocket.MainActivity
import com.jeiel85.daddypocket.PocketApp
import com.jeiel85.daddypocket.R
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Bills
import com.jeiel85.daddypocket.domain.Cycles
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import kotlinx.coroutines.launch

/** 알람 번호는 종류 × 100000 + id. 카드값 알림의 id는 카드이고 나머지는 0이다. */
enum class ReminderType(val number: Int) {
    BILL(1), EVENING(2),
    /** 자정 조금 뒤에 고정비를 적고 위젯을 새 날로 바꾼다. 소리도 글도 없다. */
    NEW_DAY(3);

    fun code(id: Long = 0) = number * 100_000 + id.toInt()

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.number == code / 100_000 }
    }
}

data class ReminderText(val title: String, val body: String)

object Reminders {
    const val CHANNEL_ID = "reminders"
    private const val EXTRA_CODE = "id"
    private const val DAY = 86_400_000L
    const val BILL_DAYS = 3

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "카드값과 하루 정리", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "카드 결제일 사흘 전에 나갈 돈을, 밤 9시에 오늘 쓴 돈을 알려 줍니다" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** 지금 장부와 설정대로라면 울려야 할 알람(번호 → 시각). */
    fun plan(ledger: Ledger, settings: Settings, now: Long): Map<Int, Long> = buildMap {
        if (ledger.isEmpty) return@buildMap
        val today = Days.ofMillis(now)
        put(ReminderType.NEW_DAY.code(), Days.at(Days.plus(today, 1), "00:05"))
        if (settings.notifyEvening) put(ReminderType.EVENING.code(), Days.at(today, "21:00").let { if (it > now) it else Days.at(Days.plus(today, 1), "21:00") })
        if (settings.notifyBill) ledger.cards.filter { it.credit && it.payDay > 0 }.forEach { card ->
            val month = Bills.nextMonth(card, today)
            listOf(month, Cycles.month("$month-01", 1)).map { Days.at(Days.plus(Bills.payDate(card, it), -BILL_DAYS), "09:00") }
                .firstOrNull { it > now }?.let { put(ReminderType.BILL.code(card.id), it) }
        }
    }

    /** 예약된 알람을 장부에 맞춘다. */
    @Synchronized
    fun sync(context: Context, ledger: Ledger, settings: Settings, now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
        val before = prefs.all.mapNotNull { (key, value) -> key.toIntOrNull()?.let { it to (value as Long) } }.toMap()
        val plan = plan(ledger, settings, now)
        // 비정확 알람은 정한 시각보다 늦게 올 수 있다. 시각이 막 지난 알람을 다시 잡으면 오늘 알림이 사라지므로 그대로 둔다.
        val waiting = before.filter { (code, at) -> code in plan && at <= now && now - at < DAY }
        (before.keys - plan.keys).forEach { cancel(context, it) }
        val next = plan - waiting.keys
        next.forEach { (code, at) -> schedule(context, code, at) }
        prefs.edit { clear(); (next + waiting).forEach { (code, at) -> putLong(code.toString(), at) } }
    }

    fun forget(context: Context, code: Int) =
        context.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit { remove(code.toString()) }

    private fun pending(context: Context, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code, Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_CODE, code),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun schedule(context: Context, code: Int, at: Long) {
        // 정확한 알람 권한이 필요 없는 비정확 알람이다. 정한 시각 전후로 울린다.
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, code))
    }

    private fun cancel(context: Context, code: Int) {
        val intent = pending(context, code)
        context.getSystemService(AlarmManager::class.java).cancel(intent)
        intent.cancel()
    }

    /** 울릴 때 장부를 다시 읽어 글을 만든다. 그사이 껐거나 알릴 것이 없으면 null. */
    fun text(code: Int, ledger: Ledger, settings: Settings, today: String): ReminderText? = when (ReminderType.of(code)) {
        ReminderType.BILL -> ledger.cards.firstOrNull { settings.notifyBill && it.id == (code % 100_000).toLong() }
            ?.let { Bills.next(it, today, ledger.entries) }?.takeIf { it.amount > 0 && Days.between(today, it.payDate) <= BILL_DAYS }
            ?.let { ReminderText("${it.card.name} ${Money.grouped(it.amount)}원", "${Days.monthDay(it.payDate)}에 나가요. ${Days.monthDay(it.from)}부터 ${Days.monthDay(it.to)}까지 쓴 돈이에요") }
        ReminderType.EVENING -> if (!settings.notifyEvening) null else Pocket(ledger, today).let { pocket ->
            val spent = pocket.days(pocket.cycle).first { it.first == today }.second
            val rest = pocket.today().fromTomorrow?.takeIf { pocket.hasBudget }?.let { " 내일부터 하루 ${Money.grouped(it)}원이에요" }.orEmpty()
            ReminderText("오늘 쓴 돈 ${Money.grouped(spent)}원", "빠뜨린 것이 있으면 지금 적어 두세요.$rest")
        }
        else -> null
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, code: Int, text: ReminderText) {
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, code, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(text.title).setContentText(text.body).setContentIntent(open).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setStyle(NotificationCompat.BigTextStyle().bigText(text.body)).build()
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) manager.notify(code, notification)
        else Log.i("Reminders", "알림이 꺼져 있어 $code 를 보이지 않음")
    }

    fun codeOf(intent: Intent): Int = intent.getIntExtra(EXTRA_CODE, 0)
}

/** 브로드캐스트가 끝나기 전에 장부 일을 마친다. */
internal fun BroadcastReceiver.withApp(context: Context, work: suspend (PocketApp) -> Unit) {
    val app = context.applicationContext as PocketApp
    val pending = goAsync()
    app.scope.launch {
        try {
            work(app)
        } catch (e: Exception) {
            // 수신기에는 보여 줄 화면이 없다. 다음에 앱을 열면 다시 맞춘다.
            Log.e("Reminders", "알림을 처리하지 못함", e)
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = Reminders.codeOf(intent)
        withApp(context) { app ->
            Reminders.text(code, app.repository.snapshot(), app.settings.settings.value, Days.today())?.let { Reminders.show(app, code, it) }
            Reminders.forget(app, code)
            app.syncOutside()
            // 앱을 열지 않고 저절로 적힌 것도 하루에 한 번은 백업에 담는다.
            if (ReminderType.of(code) == ReminderType.NEW_DAY) app.backUp(force = false)
        }
    }
}

/** 재부팅과 앱 업데이트로 사라진 알람을 다시 예약한다. 날짜나 시간대를 바꿔도 다시 센다. */
class ReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in ACTIONS) withApp(context) { it.syncOutside() }
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}
