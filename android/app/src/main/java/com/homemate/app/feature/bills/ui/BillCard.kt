package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.homemate.app.R
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.Badge
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.data.Bill

/** One bill: what, how much, when, its status and the next thing to do. */
@Composable
fun BillCard(bill: Bill, onOpen: () -> Unit, onPay: () -> Unit) {
    val type = BillType.of(bill.type)
    val status = bill.paymentStatus
    val late = status == BillStatus.OVERDUE || status == BillStatus.DUE_TODAY ||
        bill.dueInDays == 1 && status != BillStatus.PAID

    SoftCard(onClick = onOpen) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(type.icon, type.tone)
            Column(Modifier.weight(1f)) {
                Text(bill.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    formatRupees(bill.amountPaise),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    bill.dueText(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (late) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Badge(stringResource(status.label), status.tone)
                if (status == BillStatus.PAID) {
                    OutlinedButton(onClick = onOpen) {
                        Text(stringResource(R.string.action_view))
                    }
                } else {
                    Button(onClick = onPay) {
                        Text(
                            stringResource(
                                if (bill.payTo.isEmpty()) {
                                    R.string.action_mark_paid
                                } else {
                                    R.string.action_pay_now
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}
