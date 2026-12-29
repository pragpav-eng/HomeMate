package com.homemate.app

import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.Person
import com.homemate.app.feature.notifications.BillStage
import com.homemate.app.feature.notifications.billNotices
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticesTest {

    private fun bill(id: String, dueInDays: Int, assignedTo: String? = null) = Bill(
        id = id, type = "rent", name = id, amountPaise = 100, dueDate = "2026-01-01",
        assignedTo = assignedTo?.let { Person(it, "", "son", left = false) }, status = "unpaid",
        paidOn = null, frequency = "once", everyDays = 0, notes = "", payTo = "",
        dueInDays = dueInDays, canEdit = true,
    )

    @Test
    fun remindsTheDayBeforeOnTheDayAndWhenLate() {
        val bills = listOf(bill("late", -3), bill("today", 0), bill("soon", 1), bill("far", 2))
        assertEquals(
            listOf(BillStage.OVERDUE, BillStage.DUE_TODAY, BillStage.DUE_TOMORROW),
            billNotices(bills, "me", hour = 9).map { it.stage },
        )
    }

    @Test
    fun skipsOtherPeoplesBillsAndTheNight() {
        val bills = listOf(bill("mine", 0, "me"), bill("theirs", 0, "them"), bill("open", 0))
        assertEquals(listOf("mine", "open"), billNotices(bills, "me", 9).map { it.bill.id })
        assertEquals(emptyList<Any>(), billNotices(bills, "me", hour = 23))
        assertEquals(emptyList<Any>(), billNotices(bills, "me", hour = 5))
    }
}
