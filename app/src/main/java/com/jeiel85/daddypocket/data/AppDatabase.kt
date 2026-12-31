package com.jeiel85.daddypocket.data

import android.content.Context
import android.database.Cursor
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.OldBudget
import com.jeiel85.daddypocket.domain.OldCard
import com.jeiel85.daddypocket.domain.OldExpense
import com.jeiel85.daddypocket.domain.OldFixed
import com.jeiel85.daddypocket.domain.OldPocket

@Database(entities = [Entry::class, Card::class, Fixed::class, Budget::class, Plan::class, Notice::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PocketDao

    companion object {
        const val NAME = "daddy_pocket_db"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: open(context.applicationContext, NAME).also { instance = it }
        }

        // 업그레이드 경로가 빠지면 장부를 비우는 대신 여는 데 실패해야 한다. 그래서 fallbackToDestructiveMigration을 쓰지 않는다.
        fun open(context: Context, name: String): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(FROM_1_TO_2).build()

        /** 1.0 장부를 옮긴다. 무엇을 어떻게 바꾸는지는 [OldPocket]에 있다. */
        val FROM_1_TO_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val old = OldPocket(
                    db.read("SELECT month, amount FROM budgets ORDER BY month") { OldBudget(it.getString(0), it.getLong(1)) },
                    db.read("SELECT id, amount, category, paymentType, cardId, memo, date, createdAt FROM expenses ORDER BY id") {
                        OldExpense(it.getLong(0), it.getLong(1), it.getString(2), it.getString(3), if (it.isNull(4)) null else it.getLong(4), it.getString(5), it.getString(6), it.getLong(7))
                    },
                    db.read("SELECT id, name, paymentDay, isActive FROM cards ORDER BY id") { OldCard(it.getLong(0), it.getString(1), it.getInt(2), it.getInt(3) != 0) },
                    db.read("SELECT id, title, amount, category, paymentDay, isActive, autoApply FROM fixed_expenses ORDER BY id") {
                        OldFixed(it.getLong(0), it.getString(1), it.getLong(2), it.getString(3), it.getInt(4), it.getInt(5) != 0, it.getInt(6) != 0)
                    },
                ).convert(Days.today())

                listOf("budgets", "expenses", "cards", "fixed_expenses").forEach { db.execSQL("DROP TABLE $it") }
                TABLES.forEach(db::execSQL)

                old.entries.forEach {
                    db.execSQL(
                        "INSERT INTO entries (id, date, amount, income, place, category, method, cardId, months, counted, memo, source, app, fixedId, seen, cancelled, createdAt) VALUES (?,?,?,0,?,?,?,?,1,1,'',?,'',?,1,0,?)",
                        arrayOf<Any?>(it.id, it.date, it.amount, it.place, it.category, it.method.name, it.cardId, it.source.name, it.fixedId, it.createdAt),
                    )
                }
                old.cards.forEach {
                    db.execSQL("INSERT INTO cards (id, name, credit, payDay, shift, digits, counted) VALUES (?,?,?,?,0,'',1)", arrayOf<Any?>(it.id, it.name, if (it.credit) 1 else 0, it.payDay))
                }
                old.fixed.forEach {
                    db.execSQL(
                        "INSERT INTO fixed (id, title, amount, category, day, method, cardId, counted, active, doneUntil) VALUES (?,?,?,?,?,?,NULL,1,?,?)",
                        arrayOf<Any?>(it.id, it.title, it.amount, it.category, it.day, it.method.name, if (it.active) 1 else 0, it.doneUntil),
                    )
                }
                old.budgets.forEach { db.execSQL("INSERT INTO budgets (`from`, amount) VALUES (?,?)", arrayOf<Any?>(it.from, it.amount)) }
                db.execSQL("INSERT INTO `plan` (id, startDay, carryFrom) VALUES (1, 1, '')")
            }
        }

        private val TABLES = listOf(
            "CREATE TABLE IF NOT EXISTS `entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `amount` INTEGER NOT NULL, `income` INTEGER NOT NULL, `place` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `method` TEXT NOT NULL, `cardId` INTEGER, `months` INTEGER NOT NULL, `counted` INTEGER NOT NULL, `memo` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                "`app` TEXT NOT NULL, `fixedId` INTEGER, `seen` INTEGER NOT NULL, `cancelled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_entries_date` ON `entries` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_entries_cardId` ON `entries` (`cardId`)",
            "CREATE TABLE IF NOT EXISTS `cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `credit` INTEGER NOT NULL, `payDay` INTEGER NOT NULL, `shift` INTEGER NOT NULL, " +
                "`digits` TEXT NOT NULL, `counted` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `fixed` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `category` TEXT NOT NULL, `day` INTEGER NOT NULL, " +
                "`method` TEXT NOT NULL, `cardId` INTEGER, `counted` INTEGER NOT NULL, `active` INTEGER NOT NULL, `doneUntil` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `budgets` (`from` TEXT NOT NULL, `amount` INTEGER NOT NULL, PRIMARY KEY(`from`))",
            "CREATE TABLE IF NOT EXISTS `plan` (`id` INTEGER NOT NULL, `startDay` INTEGER NOT NULL, `carryFrom` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `notices` (`key` TEXT NOT NULL, `app` TEXT NOT NULL, `withdrawal` INTEGER NOT NULL, `cancel` INTEGER NOT NULL, `at` INTEGER NOT NULL, `entryId` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        )

        private fun <T> SupportSQLiteDatabase.read(sql: String, row: (Cursor) -> T): List<T> =
            query(sql).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }
    }
}
