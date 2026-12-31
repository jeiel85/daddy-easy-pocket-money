package com.jeiel85.daddypocket.data

import androidx.room.withTransaction
import com.jeiel85.daddypocket.domain.Categories
import com.jeiel85.daddypocket.domain.Cycles
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.FixedBook
import com.jeiel85.daddypocket.domain.Receipt
import com.jeiel85.daddypocket.domain.ReceiptParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import kotlin.math.abs

/** 알림 한 건을 읽고 한 일. */
sealed interface Recorded {
    val entry: Entry?

    data class Added(override val entry: Entry) : Recorded
    data class Cancelled(override val entry: Entry) : Recorded
    /** 이미 적힌 기록에 묶이면서 카드나 가게, 용돈에서 뺄지가 채워졌다. 새로 알리지는 않는다. */
    data class Merged(override val entry: Entry) : Recorded
    /** 원화 금액이 없어 사람이 적어야 하는 해외 결제. */
    data class Foreign(val price: String, val text: String) : Recorded { override val entry get() = null }
}

class PocketRepository(private val db: AppDatabase) {
    private val dao = db.dao()

    /** 표마다 따로 구독하면 여러 표를 함께 바꾸는 사이에 서로 맞지 않는 장부가 보인다. 바뀔 때마다 한 번에 읽는다. */
    val ledger: Flow<Ledger> = db.invalidationTracker.createFlow("entries", "cards", "fixed", "budgets", "plan").conflate().map { snapshot() }

    suspend fun snapshot(): Ledger = db.withTransaction { Ledger(dao.entries(), dao.cards(), dao.fixed(), dao.budgets(), dao.plan() ?: Plan()) }

    suspend fun save(entry: Entry): Long = if (entry.id == 0L) dao.insert(entry) else entry.id.also { dao.update(entry) }
    suspend fun saveAll(entries: List<Entry>) = db.withTransaction { entries.forEach { dao.insert(it) } }
    suspend fun delete(entry: Entry) = dao.delete(entry)
    suspend fun deleteById(id: Long): Entry? = db.withTransaction { dao.entry(id)?.also { dao.delete(it) } }
    suspend fun entry(id: Long): Entry? = dao.entry(id)
    suspend fun setCounted(id: Long, counted: Boolean) = db.withTransaction { dao.entry(id)?.let { dao.update(it.copy(counted = counted, seen = true)) } }
    suspend fun seeAll() = dao.seeAll()

    suspend fun save(card: Card): Long = if (card.id == 0L) dao.insert(card) else card.id.also { dao.update(card) }

    /** 카드를 지워도 그 카드로 쓴 기록은 남는다. */
    suspend fun delete(card: Card) = db.withTransaction { dao.forgetCard(card.id); dao.forgetCardInFixed(card.id); dao.delete(card) }

    suspend fun restore(card: Card, entries: List<Long>, fixed: List<Long>) = db.withTransaction {
        dao.insert(card)
        dao.entries().filter { it.id in entries }.forEach { dao.update(it.copy(cardId = card.id)) }
        dao.fixed().filter { it.id in fixed }.forEach { dao.update(it.copy(cardId = card.id)) }
    }

    suspend fun save(fixed: Fixed): Long = if (fixed.id == 0L) dao.insert(fixed) else fixed.id.also { dao.update(fixed) }
    suspend fun delete(fixed: Fixed) = dao.delete(fixed)

    /** 이번 기간부터 받는 용돈을 정한다. 지난 기간의 금액은 그대로 남는다. */
    suspend fun savePlan(amount: Long, startDay: Int, carry: Boolean, today: String) = db.withTransaction {
        val before = dao.plan() ?: Plan()
        val cycle = Cycles.of(today, startDay)
        val budgets = dao.budgets()
        dao.clearBudgets()
        budgets.filter { it.from < cycle.start }.forEach { dao.insert(it) }
        dao.insert(Budget(cycle.start, amount))
        dao.insert(Plan(startDay = startDay, carryFrom = if (!carry) "" else before.carryFrom.ifEmpty { cycle.start }))
    }

    /** 날이 된 고정비를 장부에 적는다. 카드 알림으로 먼저 적힌 것이 있으면 새로 적지 않고 잇는다. */
    suspend fun recordFixed(today: String, now: Long): Int = db.withTransaction {
        var added = 0
        dao.fixed().filter { it.doneUntil < today }.forEach { fixed ->
            if (fixed.active) FixedBook.dates(fixed, today).forEach { date ->
                val paid = FixedBook.alreadyPaid(dao.entries(), fixed, date)
                if (paid != null) dao.update(paid.copy(fixedId = fixed.id, category = paid.category.ifBlank { fixed.category }, counted = fixed.counted))
                else {
                    dao.insert(
                        Entry(
                            date = date, amount = fixed.amount, place = fixed.title, category = fixed.category, method = fixed.method, cardId = fixed.cardId,
                            counted = fixed.counted, source = Source.FIXED, fixedId = fixed.id, createdAt = now,
                        ),
                    )
                    added++
                }
            }
            dao.update(fixed.copy(doneUntil = today))
        }
        added
    }

    /**
     * 알림 한 건을 장부에 옮긴다. 결제 알림이 아니거나 이미 읽은 것이면 null.
     * 한 번 결제해도 문자, 카드 앱, 페이 앱, 통장 알림이 따로 오므로 같은 금액이 잇따라 오면 한 건으로 묶는다.
     */
    suspend fun record(app: String, text: String, at: Long, today: String): Recorded? {
        if (!ReceiptParser.isPayment(text)) return null
        val receipt = ReceiptParser.parse(text, today)
        return db.withTransaction {
            val key = key(app, text, at)
            if (dao.notice(key) != null) return@withTransaction null
            dao.forgetNotices(at - KEEP)
            fun notice(entryId: Long) = Notice(key, app, receipt.withdrawal, receipt.cancelled, at, entryId)
            if (receipt.amount == null) {
                if (receipt.foreign.isEmpty()) return@withTransaction null
                dao.insert(notice(0))
                return@withTransaction Recorded.Foreign(receipt.foreign, text)
            }
            val entries = dao.entries()
            val card = card(receipt)
            if (receipt.cancelled) {
                // 취소도 문자와 카드 앱이 따로 알린다. 두 번째 알림으로 다른 결제를 또 취소하거나 돈을 두 번 돌려받지 않는다.
                val done = cancelTwin(app, receipt, receipt.amount, card, at, entries)
                val result = if (done == null) cancel(receipt, receipt.amount, card, entries, app, at, today) else null
                dao.insert(notice(done?.id ?: result?.entry?.id ?: 0))
                return@withTransaction result
            }
            val date = receipt.date ?: today
            val twin = twin(app, receipt, receipt.amount, at, date, entries)
            if (twin != null) {
                val merged = merge(twin, receipt, card, app)
                dao.update(merged)
                dao.insert(notice(twin.id))
                return@withTransaction if (merged == twin) null else Recorded.Merged(merged)
            }
            val last = Categories.lastAt(receipt.place, entries)
            val entry = Entry(
                date = date, amount = receipt.amount, place = receipt.place, category = last?.category ?: Categories.guess(receipt.place),
                method = if (receipt.withdrawal) Method.TRANSFER else Method.CARD, cardId = card?.id, months = receipt.months,
                // 통장에서 나간 돈은 생활비나 월세일 때가 많아, 사람이 고르기 전에는 용돈에서 빼지 않는다.
                counted = last?.counted ?: card?.counted ?: !receipt.withdrawal, source = Source.NOTICE, app = app, seen = false, createdAt = at,
            )
            val id = dao.insert(entry)
            dao.insert(notice(id))
            Recorded.Added(entry.copy(id = id))
        }
    }

    /** 문자를 보여 주며 적게 할 때 쓰는 카드. 처음 보는 카드면 만들지 않고 null. */
    suspend fun findCard(receipt: Receipt): Card? = match(receipt, dao.cards())

    /** 문자에 나온 카드. 처음 보는 카드면 새로 만든다. */
    suspend fun card(receipt: Receipt): Card? {
        val cards = dao.cards()
        match(receipt, cards)?.let { found ->
            // 번호를 적지 않은 카드가 하나뿐이면 문자에서 본 번호를 붙여 둔다.
            return if (found.digits.isEmpty() && receipt.digits.isNotEmpty()) found.copy(digits = receipt.digits).also { dao.update(it) } else found
        }
        if (receipt.card.isEmpty()) return null
        val name = if (cards.any { it.name == receipt.card }) "${receipt.card} ${receipt.digits}".trim() else receipt.card
        val card = Card(name = name, credit = receipt.credit, digits = receipt.digits)
        return card.copy(id = dao.insert(card))
    }

    private fun match(receipt: Receipt, cards: List<Card>): Card? {
        val sameKind = { c: Card -> receipt.card.isEmpty() || c.credit == receipt.credit }
        if (receipt.digits.isNotEmpty()) cards.firstOrNull { it.digits == receipt.digits && sameKind(it) }?.let { return it }
        if (receipt.card.isEmpty()) return null
        fun core(name: String) = name.replace(" ", "").replace("체크카드", "").replace("카드", "").replace("KB", "").replace("NH", "").replace("IBK", "").replace("은행", "")
        val same = cards.filter { sameKind(it) && core(receipt.card) in core(it.name) }
        return same.firstOrNull { it.digits.isEmpty() } ?: same.singleOrNull()?.takeIf { receipt.digits.isEmpty() }
    }

    private suspend fun twin(app: String, receipt: Receipt, amount: Long, at: Long, date: String, entries: List<Entry>): Entry? {
        FixedBook.recorded(entries, amount, date)?.let { return it }
        val recent = dao.notices(at - TOGETHER).filter { !it.cancel && abs(it.at - at) <= TOGETHER }.groupBy { it.entryId }
        return entries.firstOrNull { e ->
            if (e.cancelled || e.income || e.amount != amount) return@firstOrNull false
            val seen = recent[e.id]
            if (seen != null) seen.none { it.app == app && it.withdrawal == receipt.withdrawal }
            // 결제하고 바로 손으로 적은 것.
            else e.source == Source.MANUAL && e.app.isEmpty() && e.date == date && at - e.createdAt in -TOGETHER..TOGETHER
        }
    }

    /** 다른 앱이 조금 전에 알려 이미 반영한 취소. */
    private suspend fun cancelTwin(app: String, receipt: Receipt, amount: Long, card: Card?, at: Long, entries: List<Entry>): Entry? {
        val recent = dao.notices(at - TOGETHER).filter { it.cancel && abs(it.at - at) <= TOGETHER }.groupBy { it.entryId }
        return entries.firstOrNull { e ->
            (e.cancelled || e.income) && e.amount == amount && recent[e.id]?.none { it.app == app } == true &&
                (card == null || e.cardId == null || e.cardId == card.id) && (receipt.place.isEmpty() || e.place.isEmpty() || e.place == receipt.place)
        }
    }

    private fun merge(entry: Entry, receipt: Receipt, card: Card?, app: String): Entry {
        val better = entry.source == Source.NOTICE && !entry.seen && entry.method == Method.TRANSFER && !receipt.withdrawal
        return entry.copy(
            place = entry.place.ifBlank { receipt.place }, category = entry.category.ifBlank { Categories.guess(receipt.place) },
            cardId = entry.cardId ?: card?.id, method = if (better || (entry.cardId == null && card != null)) Method.CARD else entry.method,
            months = if (entry.months == 1) receipt.months else entry.months, counted = if (better) card?.counted ?: true else entry.counted, app = entry.app.ifEmpty { app },
        )
    }

    private suspend fun cancel(receipt: Receipt, amount: Long, card: Card?, entries: List<Entry>, app: String, at: Long, today: String): Recorded? {
        val same = entries.filter { e ->
            !e.income && !e.cancelled && Days.between(e.date, today) <= CANCEL_WITHIN && (card == null || e.cardId == null || e.cardId == card.id) &&
                (receipt.place.isEmpty() || e.place.isEmpty() || e.place == receipt.place)
        }
        same.firstOrNull { it.amount == amount }?.let { found ->
            val next = found.copy(cancelled = true, seen = true)
            dao.update(next)
            return Recorded.Cancelled(next)
        }
        // 일부만 취소됐다. 산 기록은 두고 돌려받은 돈을 적는다.
        val bought = same.firstOrNull { it.amount > amount && it.place.isNotEmpty() && it.place == receipt.place } ?: return null
        val refund = Entry(
            date = receipt.date ?: today, amount = amount, income = true, place = bought.place, category = bought.category, method = bought.method, cardId = bought.cardId,
            counted = bought.counted, memo = "일부 취소", source = Source.NOTICE, app = app, seen = false, createdAt = at,
        )
        return Recorded.Added(refund.copy(id = dao.insert(refund)))
    }

    suspend fun replaceAll(ledger: Ledger) = db.withTransaction {
        dao.clearEntries(); dao.clearCards(); dao.clearFixed(); dao.clearBudgets(); dao.clearPlan(); dao.clearNotices()
        ledger.entries.forEach { dao.insert(it) }
        ledger.cards.forEach { dao.insert(it) }
        ledger.fixed.forEach { dao.insert(it) }
        ledger.budgets.forEach { dao.insert(it) }
        dao.insert(ledger.plan)
    }

    private companion object {
        const val TOGETHER = 10 * 60_000L
        const val KEEP = 40 * 86_400_000L
        const val CANCEL_WITHIN = 90

        /** 시각이 적힌 글은 글만으로 가린다. 시각이 없으면 "5,000원 결제"가 이튿날 또 올 수 있어 알림이 뜬 때를 함께 본다. */
        fun key(app: String, text: String, at: Long): String {
            val source = "$app\n${text.filterNot { it.isWhitespace() }}" + if (ReceiptParser.hasTime(text)) "" else "\n$at"
            return MessageDigest.getInstance("SHA-256").digest(source.toByteArray()).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        }
    }
}
