package com.jeiel85.daddypocket.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 카드 알림을 읽어 저절로 적는다. 휴대폰 설정의 알림 접근 허용과 함께 켜져 있어야 한다. */
    val autoRecord: Boolean = false,
    /** 알림을 읽지 않을 앱. */
    val mutedApps: Set<String> = emptySet(),
    /** 저절로 적을 때마다 조용한 알림으로 보여 준다. */
    val notifyRecorded: Boolean = true,
    val notifyBill: Boolean = true,
    /** 밤 9시에 오늘 쓴 돈을 알린다. */
    val notifyEvening: Boolean = false,
    val appLock: Boolean = false,
    /** 처음 화면의 '카드 알림 읽기' 권유를 접었다. */
    val hideAutoOffer: Boolean = false,
    /** 자동 백업이 쓰는 파일. 비어 있으면 자동 백업을 하지 않는다. */
    val backupUri: String = "",
    val backupName: String = "",
    val lastBackupAt: Long = 0,
    val backupError: String = "",
    /** 장부를 마지막으로 바꾼 때. [lastBackupAt]보다 뒤면 백업할 것이 있다. */
    val lastChangeAt: Long = 0,
) {
    val needsBackup: Boolean get() = lastChangeAt > lastBackupAt
}

class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(read())
    val settings: StateFlow<Settings> = flow

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(flow.value)
        prefs.edit {
            putString("theme", next.theme.name)
            putBoolean("autoRecord", next.autoRecord)
            putStringSet("mutedApps", next.mutedApps)
            putBoolean("notifyRecorded", next.notifyRecorded)
            putBoolean("notifyBill", next.notifyBill)
            putBoolean("notifyEvening", next.notifyEvening)
            putBoolean("appLock", next.appLock)
            putBoolean("hideAutoOffer", next.hideAutoOffer)
            putString("backupUri", next.backupUri)
            putString("backupName", next.backupName)
            putLong("lastBackupAt", next.lastBackupAt)
            putString("backupError", next.backupError)
            putLong("lastChangeAt", next.lastChangeAt)
        }
        flow.value = next
    }

    private fun read() = Settings(
        theme = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM,
        autoRecord = prefs.getBoolean("autoRecord", false),
        mutedApps = prefs.getStringSet("mutedApps", null)?.toSet().orEmpty(),
        notifyRecorded = prefs.getBoolean("notifyRecorded", true),
        notifyBill = prefs.getBoolean("notifyBill", true),
        notifyEvening = prefs.getBoolean("notifyEvening", false),
        appLock = prefs.getBoolean("appLock", false),
        hideAutoOffer = prefs.getBoolean("hideAutoOffer", false),
        backupUri = prefs.getString("backupUri", "").orEmpty(),
        backupName = prefs.getString("backupName", "").orEmpty(),
        lastBackupAt = prefs.getLong("lastBackupAt", 0),
        backupError = prefs.getString("backupError", "").orEmpty(),
        lastChangeAt = prefs.getLong("lastChangeAt", 0),
    )

    companion object {
        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
