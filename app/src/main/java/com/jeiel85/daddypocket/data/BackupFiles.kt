package com.jeiel85.daddypocket.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.jeiel85.daddypocket.domain.BackupJson
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** 사용자가 고른 파일을 읽고 쓴다. 쓰고 나면 다시 읽어 내용이 온전한지 확인한다. */
class BackupFiles(private val context: Context) {
    private val resolver = context.contentResolver

    fun write(uri: Uri, bytes: ByteArray) {
        // "wt"가 아니면 전보다 짧은 내용을 쓸 때 옛 내용의 꼬리가 남는다.
        (resolver.openOutputStream(uri, "wt") ?: throw IOException("파일을 열 수 없어요")).use { it.write(bytes) }
    }

    fun writeBackup(uri: Uri, ledger: Ledger, now: Long) {
        val bytes = BackupJson.write(ledger, now).toByteArray()
        write(uri, bytes)
        if (!read(uri).contentEquals(bytes)) throw IOException("저장한 파일이 원본과 달라요")
    }

    fun read(uri: Uri): ByteArray {
        val input = resolver.openInputStream(uri) ?: throw IOException("파일을 열 수 없어요")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_BYTES) throw IOException("파일이 너무 커요(30MB까지)")
            }
            out.toByteArray()
        }
    }

    fun displayName(uri: Uri): String =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "백업 파일"

    /** 복원 직전의 장부를 앱 안에 한 벌 남긴다. */
    fun saveSafetyCopy(ledger: Ledger, now: Long) {
        val temp = File(context.filesDir, "$SAFETY_COPY.tmp")
        temp.writeText(BackupJson.write(ledger, now))
        if (!temp.renameTo(File(context.filesDir, SAFETY_COPY))) throw IOException("되돌리기용 사본을 남기지 못했어요")
    }

    fun safetyCopy(): Ledger? =
        File(context.filesDir, SAFETY_COPY).takeIf { it.exists() }?.let { BackupJson.read(it.readText()) }

    fun deleteSafetyCopy() {
        File(context.filesDir, SAFETY_COPY).delete()
    }

    private companion object {
        const val SAFETY_COPY = "before-restore.json"
        const val MAX_BYTES = 30 * 1024 * 1024
    }
}
