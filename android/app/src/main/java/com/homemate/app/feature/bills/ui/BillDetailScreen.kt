package com.homemate.app.feature.bills.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.Badge
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.core.ui.SectionHeader
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.BillDetail
import com.homemate.app.feature.bills.data.Payment

private enum class Ask { NOTHING, DELETE, UNDO }

private const val HISTORY_SHOWN = 2

@Composable
fun BillDetailScreen(
    onBack: () -> Unit,
    onPay: (String) -> Unit,
    onEdit: (String) -> Unit,
    viewModel: BillDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions by viewModel.actions.collectAsStateWithLifecycle()
    var ask by rememberSaveable { mutableStateOf(Ask.NOTHING) }

    LifecycleResumeEffect(viewModel) {
        if (!viewModel.actions.value.deleted) viewModel.load()
        onPauseOrDispose {}
    }
    LaunchedEffect(actions.deleted) { if (actions.deleted) onBack() }

    val loaded = (state as? com.homemate.app.core.ui.LoadState.Ready)?.data?.bill
    AppScreen(
        title = stringResource(R.string.title_bill),
        onBack = onBack,
        actions = {
            if (loaded != null && loaded.canEdit && loaded.status == "unpaid") {
                IconButton(onClick = { onEdit(loaded.id) }) {
                    Icon(
                        painterResource(R.drawable.ic_pencil),
                        contentDescription = stringResource(R.string.action_edit),
                    )
                }
            }
        },
    ) {
        Loadable(state, viewModel::load) { detail ->
            val bill = detail.bill
            Heading(bill)
            Facts(detail)
            History(detail.history, onReceipt = viewModel::showReceipt)
            actions.error?.let { message ->
                Text(
                    message.ifEmpty { stringResource(R.string.error_no_connection) },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (bill.status == "unpaid") {
                if (bill.payTo.isNotEmpty()) {
                    PrimaryButton(stringResource(R.string.action_pay_now), { onPay(bill.id) })
                    SecondaryButton(stringResource(R.string.action_mark_as_paid)) { onPay(bill.id) }
                } else {
                    PrimaryButton(stringResource(R.string.action_mark_as_paid), { onPay(bill.id) })
                }
                if (bill.canEdit) {
                    OutlinedButton(
                        onClick = { ask = Ask.DELETE },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_trash), contentDescription = null)
                        Text(
                            stringResource(R.string.action_delete_bill),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else if (detail.canUndo) {
                SecondaryButton(stringResource(R.string.action_undo_payment)) { ask = Ask.UNDO }
            }
        }
    }

    when (ask) {
        Ask.DELETE -> ConfirmDialog(
            title = stringResource(R.string.ask_delete_bill),
            message = stringResource(R.string.explain_delete_bill),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = viewModel::delete,
            onDismiss = { ask = Ask.NOTHING },
        )
        Ask.UNDO -> ConfirmDialog(
            title = stringResource(R.string.ask_undo_payment),
            message = stringResource(R.string.explain_undo_payment),
            confirmText = stringResource(R.string.action_undo_payment),
            onConfirm = { viewModel.undoPayment() },
            onDismiss = { ask = Ask.NOTHING },
        )
        Ask.NOTHING -> Unit
    }
    actions.settledWarning?.let { warning ->
        ConfirmDialog(
            title = stringResource(R.string.ask_undo_settled),
            message = warning,
            confirmText = stringResource(R.string.action_undo_anyway),
            onConfirm = { viewModel.undoPayment(confirm = true) },
            onDismiss = viewModel::dismissWarning,
        )
    }
    actions.receipt?.let { ReceiptDialog(it, viewModel::closeReceipt) }
}

@Composable
private fun Heading(bill: Bill) {
    val type = BillType.of(bill.type)
    SoftCard {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(type.icon, type.tone, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(bill.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    formatRupees(bill.amountPaise),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(type.label), style = MaterialTheme.typography.bodyMedium)
            }
            val status = bill.paymentStatus
            Badge(stringResource(status.label), status.tone)
        }
    }
}

@Composable
private fun Facts(detail: BillDetail) {
    val bill = detail.bill
    val frequency = Frequency.of(bill.frequency)
    SoftCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Fact(
                R.drawable.ic_calendar,
                stringResource(R.string.label_due_date),
                formatDate(bill.dueDate) + " · " + bill.dueText(),
            )
            Fact(
                R.drawable.ic_person,
                stringResource(R.string.label_assigned_to),
                bill.assignedTo?.let { it.label() } ?: stringResource(R.string.nobody),
            )
            Fact(
                R.drawable.ic_clock,
                stringResource(R.string.label_frequency),
                when (frequency) {
                    null -> stringResource(R.string.repeat_once)
                    Frequency.CUSTOM ->
                        stringResource(R.string.repeat_every_days, bill.everyDays)
                    else -> stringResource(frequency.label)
                },
            )
            if (bill.payTo.isNotEmpty()) {
                Fact(R.drawable.ic_wallet, stringResource(R.string.label_pay_to), bill.payTo)
            }
            if (bill.notes.isNotEmpty()) {
                Fact(R.drawable.ic_notes, stringResource(R.string.label_notes), bill.notes)
            }
            if (detail.split) {
                Fact(
                    R.drawable.ic_family,
                    stringResource(R.string.label_split),
                    stringResource(R.string.bill_was_split),
                )
            }
        }
    }
}

@Composable
private fun Fact(@DrawableRes icon: Int, label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun History(payments: List<Payment>, onReceipt: (String) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    val more = payments.size > HISTORY_SHOWN
    SectionHeader(
        title = stringResource(R.string.payment_history),
        action = stringResource(if (all) R.string.action_show_less else R.string.action_view_all)
            .takeIf { more },
        onAction = { all = !all },
    )
    if (payments.isEmpty()) {
        Text(
            stringResource(R.string.payment_history_empty),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    payments.take(if (all) payments.size else HISTORY_SHOWN).forEach { payment ->
        SoftCard {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconCircle(
                    R.drawable.ic_check,
                    if (payment.undone) Tones.Red else Tones.Green,
                    size = 36.dp,
                )
                Column {
                    Text(
                        formatRupees(payment.amountPaise) + " · " +
                            stringResource(PaymentMethod.of(payment.method).label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(stringResource(R.string.bill_paid_on, formatDate(payment.paidOn)))
                    Text(stringResource(R.string.paid_by, payment.paidBy.label()))
                    Text(stringResource(R.string.recorded_by, payment.recordedBy.label()))
                    if (payment.undone) {
                        Text(
                            stringResource(R.string.payment_undone),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (payment.hasReceipt) {
                        TextButton(onClick = { onReceipt(payment.id) }) {
                            Text(stringResource(R.string.action_view_receipt))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptDialog(image: String, onClose: () -> Unit) {
    val bitmap = remember(image) {
        val bytes = Base64.decode(image, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        },
        text = {
            if (bitmap == null) {
                Text(stringResource(R.string.error_photo))
            } else {
                Image(
                    bitmap,
                    contentDescription = stringResource(R.string.receipt_photo),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
