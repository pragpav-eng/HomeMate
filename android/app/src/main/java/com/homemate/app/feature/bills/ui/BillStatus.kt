package com.homemate.app.feature.bills.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.designsystem.Tone
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.BillList

enum class BillStatus(@param:StringRes val label: Int, val tone: Tone) {
    OVERDUE(R.string.status_overdue, Tones.Red),
    DUE_TODAY(R.string.status_due_today, Tones.Red),
    PENDING(R.string.status_pending, Tones.Amber),
    UPCOMING(R.string.status_upcoming, Tones.Blue),
    PAID(R.string.status_paid, Tones.Green),
}

val Bill.paymentStatus: BillStatus
    get() = when {
        status == "paid" -> BillStatus.PAID
        dueInDays < 0 -> BillStatus.OVERDUE
        dueInDays == 0 -> BillStatus.DUE_TODAY
        dueInDays <= 7 -> BillStatus.PENDING
        else -> BillStatus.UPCOMING
    }

/** "Due in 3 days", "Overdue by 2 days", "Paid on …". */
@Composable
fun Bill.dueText(): String = when {
    status == "paid" -> stringResource(R.string.bill_paid_on, formatDate(paidOn ?: dueDate))
    dueInDays < 0 -> pluralStringResource(R.plurals.overdue_by, -dueInDays, -dueInDays)
    dueInDays == 0 -> stringResource(R.string.status_due_today)
    dueInDays == 1 -> stringResource(R.string.due_tomorrow)
    dueInDays <= 7 -> stringResource(R.string.due_in_days, dueInDays)
    else -> stringResource(R.string.bill_due_on, formatDate(dueDate))
}

enum class BillFilter(@param:StringRes val label: Int, @param:StringRes val empty: Int) {
    ALL(R.string.filter_all, R.string.bills_none),
    UPCOMING(R.string.filter_upcoming, R.string.bills_none_upcoming),
    PENDING(R.string.filter_pending, R.string.bills_none_pending),
    PAID(R.string.filter_paid, R.string.bills_none_paid),
    OVERDUE(R.string.filter_overdue, R.string.bills_none_overdue),
}

/** "Pending" is everything not paid; "Upcoming" is not yet due. */
fun BillList.matching(filter: BillFilter): List<Bill> = when (filter) {
    BillFilter.ALL -> upcoming + paid
    BillFilter.UPCOMING -> upcoming.filter { it.dueInDays > 0 }
    BillFilter.PENDING -> upcoming
    BillFilter.PAID -> paid
    BillFilter.OVERDUE -> upcoming.filter { it.dueInDays < 0 }
}
