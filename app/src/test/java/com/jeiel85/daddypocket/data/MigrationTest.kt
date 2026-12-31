package com.jeiel85.daddypocket.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.jeiel85.daddypocket.domain.Days
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 1.0이 만든 표 그대로에서 시작해, 업데이트한 사용자의 장부가 하나도 빠지지 않는지 본다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val born = Days.at("2026-06-20", "12:00")
    private val yesterday = Days.plus(Days.today(), -1)

    private fun version1(fill: SQLiteDatabase.() -> Unit): Ledger {
        val file = context.getDatabasePath("old.db").also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE budgets (month TEXT NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY(month))")
            db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, paymentType TEXT NOT NULL, cardId INTEGER, memo TEXT NOT NULL, date TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE cards (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, paymentDay INTEGER NOT NULL, isActive INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE fixed_expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, paymentDay INTEGER NOT NULL, isActive INTEGER NOT NULL, autoApply INTEGER NOT NULL)")
            db.fill()
            db.version = 1
        }
        val room = AppDatabase.open(context, "old.db")
        return try { runBlocking { PocketRepository(room).snapshot() } } finally { room.close() }
    }

    private fun SQLiteDatabase.samples() {
        listOf("국민카드" to 14, "신한카드" to 25, "삼성카드" to 10, "현대카드" to 12).forEachIndexed { i, (name, day) -> execSQL("INSERT INTO cards VALUES (${i + 1},'$name',$day,1)") }
    }

    @Test
    fun keepsEveryRecordCardAndBudget() {
        val ledger = version1 {
            samples()
            execSQL("INSERT INTO budgets VALUES ('2026-06',400000)")
            execSQL("INSERT INTO budgets VALUES ('2026-07',450000)")
            execSQL("INSERT INTO expenses VALUES (3,12000,'식비','CREDIT_CARD',2,'점심','2026-06-21',$born)")
            execSQL("INSERT INTO expenses VALUES (4,5000,'카페','CHECK_CARD',1,'','2026-06-22',$born)")
            execSQL("INSERT INTO expenses VALUES (5,3000,'기타','CASH',NULL,'','2026-06-23',$born)")
            execSQL("INSERT INTO expenses VALUES (6,65000,'통신비','TRANSFER',NULL,'[고정비] 휴대폰 요금','2026-07-25',$born)")
            execSQL("INSERT INTO expenses VALUES (7,1000,'기타','CREDIT_CARD',9,'지운 카드','2026-06-24',$born)")
            execSQL("INSERT INTO fixed_expenses VALUES (1,'휴대폰 요금',65000,'통신비',25,1,1)")
            execSQL("INSERT INTO fixed_expenses VALUES (2,'헬스장',50000,'취미',31,1,0)")
        }
        assertEquals(
            setOf(
                Entry(3, "2026-06-21", 12_000, place = "점심", category = "식비", method = Method.CARD, cardId = 2, createdAt = born),
                Entry(4, "2026-06-22", 5_000, category = "카페", method = Method.CARD, cardId = 1, createdAt = born),
                Entry(5, "2026-06-23", 3_000, category = "기타", method = Method.CASH, createdAt = born),
                Entry(6, "2026-07-25", 65_000, place = "휴대폰 요금", category = "통신비", method = Method.TRANSFER, source = Source.FIXED, fixedId = 1, createdAt = born),
                Entry(7, "2026-06-24", 1_000, place = "지운 카드", category = "기타", method = Method.CARD, createdAt = born),
            ),
            ledger.entries.toSet(),
        )
        assertEquals(listOf(Card(1, "국민카드", credit = false, payDay = 14), Card(2, "신한카드", payDay = 25), Card(3, "삼성카드", payDay = 10), Card(4, "현대카드", payDay = 12)), ledger.cards)
        assertEquals(
            // 1.0은 7월 치를 이미 적었다. 7월 안에서는 다시 적지 않는다.
            listOf(Fixed(1, "휴대폰 요금", 65_000, "통신비", 25, doneUntil = "2026-07-31"), Fixed(2, "헬스장", 50_000, "취미", 31, active = false, doneUntil = yesterday)),
            ledger.fixed,
        )
        assertEquals(listOf(Budget("2026-06-01", 400_000), Budget("2026-07-01", 450_000)), ledger.budgets)
        assertEquals(Plan(), ledger.plan)
    }

    @Test
    fun sampleCardsNobodyTouchedAreNotMine() {
        assertTrue(version1 { samples() }.isEmpty)
    }

    @Test
    fun oneRemovedSampleMeansTheRestAreMine() = assertEquals(3, version1 { samples(); execSQL("DELETE FROM cards WHERE id = 4") }.cards.size)

    @Test
    fun datesThatDoNotExistSurvive() {
        val ledger = version1 {
            execSQL("INSERT INTO expenses VALUES (1,50000,'보험','TRANSFER',NULL,'[고정비] 보험','2026-02-31',$born)")
            execSQL("INSERT INTO expenses VALUES (2,1000,'기타','CASH',NULL,'','어제',$born)")
        }
        assertEquals(setOf("2026-02-28", "2026-06-20"), ledger.entries.map { it.date }.toSet())
    }
}
