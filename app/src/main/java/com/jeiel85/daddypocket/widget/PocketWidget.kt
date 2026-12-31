package com.jeiel85.daddypocket.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jeiel85.daddypocket.MainActivity
import com.jeiel85.daddypocket.R
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Money
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.notification.withApp

/** 오늘 쓸 수 있는 돈과 적기 단추. */
class PocketWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        withApp(context) { update(it, it.repository.snapshot(), it.settings.settings.value) }

    companion object {
        fun update(context: Context, ledger: Ledger, settings: Settings) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PocketWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, ledger, settings, Days.today()))
        }

        fun views(context: Context, ledger: Ledger, settings: Settings, date: String): RemoteViews {
            val pocket = Pocket(ledger, date)
            val today = pocket.today()
            val (label, amount, note) = when {
                // 앱을 잠갔으면 홈 화면에서도 금액을 보이지 않는다.
                settings.appLock -> Triple("아빠 용돈", "잠겨 있어요", "")
                !pocket.hasBudget -> Triple("아빠 용돈", "용돈을 정해 주세요", "")
                today.left < 0 -> Triple("오늘 더 쓴 돈", "${Money.grouped(-today.left)}원", today.fromTomorrow?.let { "내일부터 하루 ${Money.grouped(it)}원" }.orEmpty())
                else -> Triple("오늘 쓸 수 있는 돈", "${Money.grouped(today.left)}원", "남은 용돈 ${Money.grouped(today.sum.left)}원 · ${today.daysLeft}일")
            }
            return RemoteViews(context.packageName, R.layout.widget_pocket).apply {
                setTextViewText(R.id.widget_label, label)
                setTextViewText(R.id.widget_amount, amount)
                setTextViewText(R.id.widget_note, note)
                setOnClickPendingIntent(R.id.widget_root, open(context, 1, Intent.ACTION_MAIN))
                setOnClickPendingIntent(R.id.widget_add, open(context, 2, MainActivity.ACTION_ADD))
            }
        }

        private fun open(context: Context, code: Int, action: String): PendingIntent = PendingIntent.getActivity(
            context, code, Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
