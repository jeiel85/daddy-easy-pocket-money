package com.jeiel85.daddypocket.domain

import com.jeiel85.daddypocket.data.Budget
import com.jeiel85.daddypocket.data.Card
import com.jeiel85.daddypocket.data.Entry
import com.jeiel85.daddypocket.data.Fixed
import com.jeiel85.daddypocket.data.Ledger
import com.jeiel85.daddypocket.data.Method
import com.jeiel85.daddypocket.data.Plan
import com.jeiel85.daddypocket.data.Source
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class BackupFormatException(message: String) : Exception(message)

/** 장부 전체를 담는 백업 파일. 읽을 때 앞뒤가 맞는지 확인해, 깨진 파일로 장부를 덮어쓰지 않게 한다. */
object BackupJson {
    private const val APP = "daddypocket"
    private const val VERSION = 1

    fun write(ledger: Ledger, exportedAt: Long): String = JSONObject()
        .put("app", APP).put("version", VERSION).put("exportedAt", exportedAt)
        .put("plan", JSONObject().put("startDay", ledger.plan.startDay).put("carryFrom", ledger.plan.carryFrom))
        .put("budgets", ledger.budgets.toJson { put("from", it.from).put("amount", it.amount) })
        .put("cards", ledger.cards.toJson {
            put("id", it.id).put("name", it.name).put("credit", it.credit).put("payDay", it.payDay).put("shift", it.shift).put("digits", it.digits).put("counted", it.counted)
        })
        .put("fixed", ledger.fixed.toJson {
            put("id", it.id).put("title", it.title).put("amount", it.amount).put("category", it.category).put("day", it.day).put("method", it.method.name)
                .put("cardId", it.cardId ?: JSONObject.NULL).put("counted", it.counted).put("active", it.active).put("doneUntil", it.doneUntil)
        })
        .put("entries", ledger.entries.toJson {
            put("id", it.id).put("date", it.date).put("amount", it.amount).put("income", it.income).put("place", it.place).put("category", it.category)
                .put("method", it.method.name).put("cardId", it.cardId ?: JSONObject.NULL).put("months", it.months).put("counted", it.counted).put("memo", it.memo)
                .put("source", it.source.name).put("app", it.app).put("fixedId", it.fixedId ?: JSONObject.NULL).put("seen", it.seen).put("cancelled", it.cancelled).put("createdAt", it.createdAt)
        })
        .toString()

    fun read(text: String): Ledger = try {
        val root = JSONObject(text.removePrefix("\uFEFF"))
        if (root.optString("app") != APP) throw BackupFormatException("이 앱에서 만든 백업 파일이 아니에요")
        if (root.getInt("version") > VERSION) throw BackupFormatException("더 새로운 버전에서 만든 백업이에요. 앱을 업데이트해 주세요")
        Ledger(
            root.getJSONArray("entries").map {
                Entry(
                    it.getLong("id"), it.getString("date"), it.getLong("amount"), it.getBoolean("income"), it.getString("place"), it.getString("category"), Method.valueOf(it.getString("method")),
                    it.longOrNull("cardId"), it.getInt("months"), it.getBoolean("counted"), it.getString("memo"), Source.valueOf(it.getString("source")), it.getString("app"),
                    it.longOrNull("fixedId"), it.getBoolean("seen"), it.getBoolean("cancelled"), it.getLong("createdAt"),
                )
            }.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id }),
            root.getJSONArray("cards").map { Card(it.getLong("id"), it.getString("name"), it.getBoolean("credit"), it.getInt("payDay"), it.getInt("shift"), it.getString("digits"), it.getBoolean("counted")) },
            root.getJSONArray("fixed").map {
                Fixed(
                    it.getLong("id"), it.getString("title"), it.getLong("amount"), it.getString("category"), it.getInt("day"), Method.valueOf(it.getString("method")), it.longOrNull("cardId"),
                    it.getBoolean("counted"), it.getBoolean("active"), it.getString("doneUntil"),
                )
            },
            root.getJSONArray("budgets").map { Budget(it.getString("from"), it.getLong("amount")) }.sortedBy { it.from },
            root.getJSONObject("plan").let { Plan(startDay = it.getInt("startDay"), carryFrom = it.getString("carryFrom")) },
        ).also(::check)
    } catch (e: JSONException) {
        throw BackupFormatException("백업 파일이 깨졌거나 다른 파일이에요")
    } catch (e: IllegalArgumentException) {
        throw BackupFormatException("백업 파일의 내용이 올바르지 않아요")
    }

    private fun check(ledger: Ledger) {
        listOf(ledger.entries.map { it.id }, ledger.cards.map { it.id }, ledger.fixed.map { it.id }).forEach { ids -> require(ids.all { it > 0 } && ids.toSet().size == ids.size) }
        val cards = ledger.cards.map { it.id }.toSet()
        require(ledger.entries.all { DateInput.isValid(it.date) && it.amount >= 0 && it.months in 1..60 && (it.cardId == null || it.cardId in cards) })
        require(ledger.cards.all { it.payDay in 0..31 && it.shift in -15..15 })
        require(ledger.fixed.all { it.day in 1..31 && it.amount >= 0 && DateInput.isValid(it.doneUntil) && (it.cardId == null || it.cardId in cards) })
        require(ledger.budgets.all { DateInput.isValid(it.from) && it.amount >= 0 })
        require(ledger.plan.startDay in 1..31 && (ledger.plan.carryFrom.isEmpty() || DateInput.isValid(ledger.plan.carryFrom)))
    }

    private fun <T> List<T>.toJson(fill: JSONObject.(T) -> JSONObject): JSONArray = JSONArray().also { array -> forEach { array.put(JSONObject().fill(it)) } }
    private fun <T> JSONArray.map(read: (JSONObject) -> T): List<T> = List(length()) { read(getJSONObject(it)) }
    private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)
}
