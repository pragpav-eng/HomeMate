package com.homemate.app.feature.notifications

import com.homemate.app.feature.bills.data.Bill

/** Bill reminders are not sent at night. */
private val WAKING_HOURS = 8..21

enum class BillStage { DUE_TOMORROW, DUE_TODAY, OVERDUE }

data class BillNotice(val bill: Bill, val stage: BillStage) {
    /** Sent once per bill, date and stage. */
    val key = "bill:${bill.id}:${bill.dueDate}:$stage"
}

/** Unpaid bills worth a reminder: mine, or nobody's in particular. */
fun billNotices(unpaid: List<Bill>, myId: String, hour: Int): List<BillNotice> {
    if (hour !in WAKING_HOURS) return emptyList()
    return unpaid
        .filter { it.assignedTo == null || it.assignedTo.id == myId }
        .mapNotNull { bill ->
            val stage = when {
                bill.dueInDays < 0 -> BillStage.OVERDUE
                bill.dueInDays == 0 -> BillStage.DUE_TODAY
                bill.dueInDays == 1 -> BillStage.DUE_TOMORROW
                else -> null
            }
            stage?.let { BillNotice(bill, it) }
        }
}
