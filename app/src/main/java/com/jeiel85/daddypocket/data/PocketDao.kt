package com.jeiel85.daddypocket.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface PocketDao {
    @Query("SELECT * FROM entries ORDER BY date DESC, id DESC") suspend fun entries(): List<Entry>
    @Query("SELECT * FROM entries WHERE id = :id") suspend fun entry(id: Long): Entry?
    @Query("SELECT * FROM cards ORDER BY id") suspend fun cards(): List<Card>
    @Query("SELECT * FROM fixed ORDER BY day, id") suspend fun fixed(): List<Fixed>
    @Query("SELECT * FROM budgets ORDER BY `from`") suspend fun budgets(): List<Budget>
    @Query("SELECT * FROM `plan` WHERE id = 1") suspend fun plan(): Plan?
    @Query("SELECT * FROM notices WHERE at > :after") suspend fun notices(after: Long): List<Notice>
    @Query("SELECT * FROM notices WHERE `key` = :key") suspend fun notice(key: String): Notice?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(entry: Entry): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(card: Card): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(fixed: Fixed): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(budget: Budget)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(plan: Plan)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(notice: Notice)
    @Update suspend fun update(entry: Entry)
    @Update suspend fun update(card: Card)
    @Update suspend fun update(fixed: Fixed)
    @Delete suspend fun delete(entry: Entry)
    @Delete suspend fun delete(card: Card)
    @Delete suspend fun delete(fixed: Fixed)

    @Query("UPDATE entries SET cardId = NULL WHERE cardId = :id") suspend fun forgetCard(id: Long)
    @Query("UPDATE fixed SET cardId = NULL WHERE cardId = :id") suspend fun forgetCardInFixed(id: Long)
    @Query("UPDATE entries SET seen = 1 WHERE seen = 0") suspend fun seeAll()
    @Query("DELETE FROM notices WHERE at < :before") suspend fun forgetNotices(before: Long)
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM cards") suspend fun clearCards()
    @Query("DELETE FROM fixed") suspend fun clearFixed()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM `plan`") suspend fun clearPlan()
    @Query("DELETE FROM notices") suspend fun clearNotices()
}
