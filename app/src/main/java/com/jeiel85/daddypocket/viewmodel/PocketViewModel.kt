package com.jeiel85.daddypocket.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jeiel85.daddypocket.PocketApp
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.BackupFormatException
import com.jeiel85.daddypocket.domain.BackupJson
import com.jeiel85.daddypocket.domain.Categories
import com.jeiel85.daddypocket.domain.Csv
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.Pocket
import com.jeiel85.daddypocket.domain.Receipt
import com.jeiel85.daddypocket.notification.RecordedNotice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PocketViewModel(application: Application) : AndroidViewModel(application), PocketActions {
    private val app = application as PocketApp
    private val repository = app.repository
    private val today = MutableStateFlow(Days.today())

    /** 처음 읽는 동안은 null이다. 빈 장부와 구별해 첫 화면이 깜빡이지 않게 한다. */
    val pocket: StateFlow<Pocket?> = combine(repository.ledger, today, ::Pocket).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<Settings> = app.settings.settings

    private val messageChannel = Channel<Message>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    val restoreRequest = MutableStateFlow<RestoreRequest?>(null)
    val canUndoRestore = MutableStateFlow(false)
    val request = MutableStateFlow<Request?>(null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            canUndoRestore.value = runCatching { app.files.safetyCopy() != null }.getOrDefault(false)
        }
    }

    /** 앱을 열 때마다 부른다. 날이 바뀌었으면 오늘 몫을 다시 세고, 날이 된 고정비를 적는다. */
    fun refreshToday() {
        today.value = Days.today()
        viewModelScope.launch(Dispatchers.IO) { runCatching { app.syncOutside() }.onFailure { Log.e(TAG, "고정비와 알람을 맞추지 못함", it) } }
    }

    private fun work(failure: String, onFailure: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, failure, e)
                messageChannel.send(Message(if (e is BackupFormatException) e.message.orEmpty() else failure))
                onFailure()
            }
        }
    }

    /** 장부를 바꾸는 일. 끝나면 백업할 것이 생겼다고 적고 알림과 위젯을 맞춘다. */
    private fun write(failure: String = "저장하지 못했어요", onFailure: () -> Unit = {}, block: suspend () -> Unit) = work(failure, onFailure) {
        block()
        withContext(Dispatchers.IO) { app.changed() }
    }

    private suspend fun say(text: String, undo: (() -> Unit)? = null) = messageChannel.send(Message(text, undo))

    override fun savePlan(amount: Long, startDay: Int, carry: Boolean, done: () -> Unit) = write { repository.savePlan(amount, startDay, carry, today.value); done() }

    override fun save(entry: Entry, receipt: Receipt?, done: () -> Unit, failed: () -> Unit) = write(onFailure = failed) {
        // 문자에서 처음 본 카드는 저장할 때 만든다. 화면만 열어 보고 닫으면 생기지 않는다.
        val card = if (receipt != null && entry.method == Method.CARD && entry.cardId == null) repository.card(receipt) else null
        repository.save(entry.copy(cardId = entry.cardId ?: card?.id, seen = true, createdAt = if (entry.id == 0L) System.currentTimeMillis() else entry.createdAt))
        if (entry.id != 0L) RecordedNotice.dismiss(app, entry.id)
        done()
    }

    override fun saveReceipts(receipts: List<Receipt>, done: () -> Unit) = write {
        val entries = repository.snapshot().entries
        val now = System.currentTimeMillis()
        repository.saveAll(receipts.map { r ->
            val card = repository.card(r)
            val last = Categories.lastAt(r.place, entries)
            Entry(
                date = r.date ?: today.value, amount = r.amount ?: 0, place = r.place, category = last?.category ?: Categories.guess(r.place),
                method = if (r.withdrawal) Method.TRANSFER else Method.CARD, cardId = card?.id, months = r.months, counted = last?.counted ?: card?.counted ?: !r.withdrawal, createdAt = now,
            )
        })
        say("${receipts.size}건을 적었어요")
        done()
    }

    override fun delete(entry: Entry) = write("지우지 못했어요") {
        repository.delete(entry)
        RecordedNotice.dismiss(app, entry.id)
        say("기록을 지웠어요") { write("되돌리지 못했어요") { repository.save(entry.copy(id = 0)) } }
    }

    override fun setCounted(entry: Entry, counted: Boolean) = write { repository.setCounted(entry.id, counted); RecordedNotice.dismiss(app, entry.id) }

    override fun seeAll() = work("저장하지 못했어요") { repository.seeAll() }

    override fun save(card: Card, done: () -> Unit) = write { repository.save(card); done() }

    override fun delete(card: Card) = write("지우지 못했어요") {
        val linked = repository.snapshot().run { entries.filter { it.cardId == card.id } to fixed.filter { it.cardId == card.id } }
        repository.delete(card)
        say("'${card.name}' 카드를 지웠어요. 쓴 기록은 남아 있어요") {
            write("되돌리지 못했어요") {
                repository.restore(card, linked.first.map { it.id }, linked.second.map { it.id })
            }
        }
    }

    override fun save(fixed: Fixed, done: () -> Unit) = write { repository.save(fixed); done() }

    override fun delete(fixed: Fixed) = write("지우지 못했어요") {
        repository.delete(fixed)
        say("'${fixed.title}' 고정비를 지웠어요. 적힌 기록은 남아 있어요") { write("되돌리지 못했어요") { repository.save(fixed.copy(id = 0)) } }
    }

    override fun updateSettings(change: (Settings) -> Settings) {
        app.settings.update(change)
        work("설정을 바꾸지 못했어요") { withContext(Dispatchers.IO) { app.syncOutside() } }
    }

    override fun muteApp(app: String) {
        this.app.settings.update { it.copy(mutedApps = it.mutedApps + app) }
        work("설정을 바꾸지 못했어요") { say("이 앱의 알림은 이제 읽지 않아요") { this.app.settings.update { it.copy(mutedApps = it.mutedApps - app) } } }
    }

    override fun chooseBackupFile(uri: Uri) = work("백업 파일을 만들지 못했어요") {
        withContext(Dispatchers.IO) {
            // 지속 권한을 주지 않는 저장소도 있다. 그런 곳은 나중에 쓰다 실패하면 화면에 알린다.
            runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                .onFailure { Log.w(TAG, "지속 권한을 받지 못함", it) }
            app.settings.update { it.copy(backupUri = uri.toString(), backupName = app.files.displayName(uri), lastBackupAt = 0, backupError = "") }
        }
        backUp()
    }

    override fun stopAutoBackup() = app.settings.update { it.copy(backupUri = "", backupName = "", lastBackupAt = 0, backupError = "") }

    override fun backUpNow() = work("백업하지 못했어요") { backUp() }

    private suspend fun backUp() {
        val ok = withContext(Dispatchers.IO) { app.backUp(force = true) }
        say(
            when {
                ok -> "백업했어요"
                settings.value.backupError.isNotEmpty() -> settings.value.backupError
                else -> "아직 백업할 기록이 없어요. 기록이 생기면 이 파일에 저장할게요"
            }
        )
    }

    override fun openBackup(uri: Uri) = work("백업 파일을 읽지 못했어요") {
        restoreRequest.value = withContext(Dispatchers.IO) { RestoreRequest(app.files.displayName(uri), BackupJson.read(String(app.files.read(uri), Charsets.UTF_8))) }
    }

    override fun confirmRestore() {
        val request = restoreRequest.value ?: return
        restoreRequest.value = null
        write("되살리지 못했어요. 장부는 그대로예요") {
            withContext(Dispatchers.IO) {
                val current = repository.snapshot()
                if (!current.isEmpty) app.files.saveSafetyCopy(current, System.currentTimeMillis())
                repository.replaceAll(request.ledger)
                canUndoRestore.value = !current.isEmpty
            }
            say("기록 ${request.ledger.entries.size}건을 되살렸어요")
        }
    }

    override fun cancelRestore() { restoreRequest.value = null }

    override fun undoRestore() = write("되돌리지 못했어요") {
        withContext(Dispatchers.IO) {
            repository.replaceAll(app.files.safetyCopy() ?: throw BackupFormatException("되돌릴 장부가 없어요"))
            app.files.deleteSafetyCopy()
            canUndoRestore.value = false
        }
        say("되살리기 전 장부로 돌아왔어요")
    }

    override fun exportCsv(uri: Uri) = work("파일로 내보내지 못했어요") {
        val count = withContext(Dispatchers.IO) { repository.snapshot().let { app.files.write(uri, Csv.write(it).toByteArray()); it.entries.size } }
        say("기록 ${count}건을 내보냈어요")
    }

    override fun clearAll() = write("지우지 못했어요") {
        withContext(Dispatchers.IO) {
            repository.replaceAll(Ledger())
            app.files.deleteSafetyCopy()
            canUndoRestore.value = false
        }
        say("장부를 모두 지웠어요")
    }

    override fun notify(text: String) { messageChannel.trySend(Message(text)) }

    private companion object {
        const val TAG = "Pocket"
    }
}
