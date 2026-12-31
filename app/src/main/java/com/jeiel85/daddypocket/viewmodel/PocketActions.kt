package com.jeiel85.daddypocket.viewmodel

import android.net.Uri
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Settings
import com.jeiel85.daddypocket.domain.Receipt

/** 화면 아래에 잠깐 뜨는 글. */
class Message(val text: String, val undo: (() -> Unit)? = null)

class RestoreRequest(val fileName: String, val ledger: Ledger)

/** 앱 밖에서 부탁한 일. */
sealed interface Request {
    data class Shared(val text: String) : Request
    data class Open(val entryId: Long) : Request
    data object Add : Request
}

/** 화면이 부탁하는 일. 화면 그림 시험에서는 아무 일도 하지 않는 것으로 바꿔 넣는다. */
interface PocketActions {
    fun savePlan(amount: Long, startDay: Int, carry: Boolean, done: () -> Unit)
    fun save(entry: Entry, receipt: Receipt?, done: () -> Unit, failed: () -> Unit)
    fun saveReceipts(receipts: List<Receipt>, done: () -> Unit)
    fun delete(entry: Entry)
    fun setCounted(entry: Entry, counted: Boolean)
    fun seeAll()
    fun save(card: Card, done: () -> Unit)
    fun delete(card: Card)
    fun save(fixed: Fixed, done: () -> Unit)
    fun delete(fixed: Fixed)
    fun updateSettings(change: (Settings) -> Settings)
    fun muteApp(app: String)
    fun chooseBackupFile(uri: Uri)
    fun stopAutoBackup()
    fun backUpNow()
    fun openBackup(uri: Uri)
    fun confirmRestore()
    fun cancelRestore()
    fun undoRestore()
    fun exportCsv(uri: Uri)
    fun clearAll()
    fun notify(text: String)
}
