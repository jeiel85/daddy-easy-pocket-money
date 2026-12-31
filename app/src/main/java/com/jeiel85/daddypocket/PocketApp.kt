package com.jeiel85.daddypocket

import android.app.Application
import android.net.Uri
import android.util.Log
import com.jeiel85.daddypocket.data.AppDatabase
import com.jeiel85.daddypocket.data.BackupFiles
import com.jeiel85.daddypocket.data.PocketRepository
import com.jeiel85.daddypocket.data.SettingsStore
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.notification.RecordedNotice
import com.jeiel85.daddypocket.notification.Reminders
import com.jeiel85.daddypocket.widget.PocketWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PocketApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val repository by lazy { PocketRepository(AppDatabase.get(this)) }
    val settings by lazy { SettingsStore.get(this) }
    val files by lazy { BackupFiles(this) }
    private val backupLock = Mutex()

    /** 문자와 카드 앱의 알림은 거의 같은 때에 온다. 한 건씩 차례로 읽어야 같은 결제인지 알 수 있다. */
    private val recordLock = Mutex()

    /** 장부가 바뀐 뒤 부른다. */
    suspend fun changed() {
        settings.update { it.copy(lastChangeAt = System.currentTimeMillis()) }
        syncOutside()
    }

    /** 날이 된 고정비를 적고, 앱 밖에 보이는 것(알림, 위젯)을 장부에 맞춘다. */
    suspend fun syncOutside() {
        val now = System.currentTimeMillis()
        if (repository.recordFixed(Days.today(), now) > 0) settings.update { it.copy(lastChangeAt = now) }
        val ledger = repository.snapshot()
        Reminders.sync(this, ledger, settings.settings.value)
        PocketWidget.update(this, ledger, settings.settings.value)
    }

    /** 다른 앱이 띄운 알림 한 건. */
    suspend fun receive(app: String, text: String, at: Long) = recordLock.withLock {
        val recorded = repository.record(app, text, at, Days.ofMillis(at)) ?: return@withLock
        changed()
        RecordedNotice.show(this, recorded, repository.snapshot(), settings.settings.value)
    }

    /** 고른 파일에 장부를 쓴다. 성공하면 true. 실패한 까닭은 설정에 남겨 화면에 보인다. */
    suspend fun backUp(force: Boolean): Boolean = backupLock.withLock {
        val current = settings.settings.value
        if (current.backupUri.isEmpty() || (!force && !current.needsBackup)) return@withLock false
        try {
            val now = System.currentTimeMillis()
            val ledger = repository.snapshot()
            // 비어 있는 장부로 멀쩡한 백업을 덮어쓰지 않는다.
            if (ledger.isEmpty) return@withLock false
            files.writeBackup(Uri.parse(current.backupUri), ledger, now)
            settings.update { it.copy(lastBackupAt = now, backupError = "") }
            true
        } catch (e: Exception) {
            Log.w("Backup", "자동 백업 실패", e)
            val reason = if (e is SecurityException) "백업 파일을 쓸 권한이 없어요. 파일을 다시 골라 주세요" else "백업 파일에 쓰지 못했어요"
            settings.update { it.copy(backupError = reason) }
            false
        }
    }
}
