package com.dolg.app.data

import java.time.LocalDate

enum class Employee(val displayName: String) {
    KRISTINA("Кристина"), YARIK("Ярик"), NASTYA("Настя"), BOGDAN("Богдан");
    companion object { fun fromName(name: String) = entries.firstOrNull { it.displayName == name } }
}

enum class OperationType { CONTRIBUTION, PAYOUT, TRANSFER }

data class Operation(
    val id: String = "",
    val type: String = OperationType.CONTRIBUTION.name,
    val fromUid: String = "",
    val fromName: String = "",
    val toUid: String = "",
    val toName: String = "",
    val amountKopecks: Long = 0,
    val date: String = LocalDate.now().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    val authorUid: String = "",
    val authorName: String = "",
    val correctionOf: String = ""
)

data class ChatMessage(
    val id: String = "", val text: String = "", val senderUid: String = "",
    val senderName: String = "", val createdAt: Long = System.currentTimeMillis()
)

data class PersonBalance(val employee: Employee, val share: Long, val paid: Long) {
    val balance: Long get() = share - paid
}

data class DaySummary(
    val gross: Long, val tax: Long, val net: Long, val share: Long,
    val paid: Long, val remaining: Long, val people: List<PersonBalance>
)

object FinanceCalculator {
    fun calculate(operations: List<Operation>, day: String): DaySummary {
        val daily = operations.filter { it.date == day }
        val gross = daily.filter { it.type == OperationType.CONTRIBUTION.name }.sumOf { it.amountKopecks }
        val tax = (gross * 13L + 50L) / 100L
        val net = gross - tax
        val share = net / Employee.entries.size
        val people = Employee.entries.map { person ->
            val paid = daily.filter { it.type == OperationType.PAYOUT.name && it.toName == person.displayName }.sumOf { it.amountKopecks }
            PersonBalance(person, share, paid)
        }
        val paid = people.sumOf { it.paid }
        return DaySummary(gross, tax, net, share, paid, (net - paid).coerceAtLeast(0), people)
    }

    /** Matches positive and negative net positions to present a deterministic settlement suggestion. */
    fun settlements(balances: List<PersonBalance>): List<Triple<String, String, Long>> {
        val creditors = balances.filter { it.balance > 0 }.map { it.employee.displayName to it.balance }.toMutableList()
        val debtors = balances.filter { it.balance < 0 }.map { it.employee.displayName to -it.balance }.toMutableList()
        val result = mutableListOf<Triple<String, String, Long>>()
        var i = 0; var j = 0
        while (i < debtors.size && j < creditors.size) {
            val amount = minOf(debtors[i].second, creditors[j].second)
            if (amount > 0) result += Triple(debtors[i].first, creditors[j].first, amount)
            debtors[i] = debtors[i].first to (debtors[i].second - amount)
            creditors[j] = creditors[j].first to (creditors[j].second - amount)
            if (debtors[i].second == 0L) i++
            if (creditors[j].second == 0L) j++
        }
        return result
    }
}

fun rubles(kopecks: Long): String = "%.2f ₽".format(kopecks / 100.0)
