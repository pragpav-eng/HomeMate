package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.LinkButton
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.feature.bills.data.BillDetail
import com.homemate.app.feature.bills.data.Payment

private enum class Ask { NOTHING, DELETE, UNDO }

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

    AppScreen(stringResource(R.string.title_bill), onBack = onBack) {
        Loadable(state, viewModel::load) { detail ->
            Summary(detail)
            actions.error?.let { message ->
                Text(
                    message.ifEmpty { stringResource(R.string.error_no_connection) },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            val bill = detail.bill
            if (bill.status == "unpaid") {
                PrimaryButton(stringResource(R.string.action_mark_paid), { onPay(bill.id) })
                if (bill.canEdit) {
                    SecondaryButton(stringResource(R.string.action_edit), { onEdit(bill.id) })
                    LinkButton(stringResource(R.string.action_delete)) { ask = Ask.DELETE }
                }
            } else if (detail.canUndo) {
                SecondaryButton(stringResource(R.string.action_undo_payment)) { ask = Ask.UNDO }
            }
            History(detail.history)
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
}

@Composable
private fun Summary(detail: BillDetail) {
    val bill = detail.bill
    val assignee = bill.assignedTo?.let { it.label() } ?: stringResource(R.string.nobody)

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(bill.name, style = MaterialTheme.typography.titleLarge)
            Text(
                formatRupees(bill.amountPaise),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            if (bill.overdue) OverdueLabel()
            Text(stringResource(BillType.of(bill.type).label))
            Text(stringResource(R.string.bill_due_on, formatDate(bill.dueDate)))
            bill.paidOn?.let { Text(stringResource(R.string.bill_paid_on, formatDate(it))) }
            Text(stringResource(R.string.bill_assigned_to, assignee))
            if (bill.repeatsMonthly) Text(stringResource(R.string.bill_repeats))
            if (detail.split) Text(stringResource(R.string.bill_was_split))
        }
    }
}

@Composable
private fun History(payments: List<Payment>) {
    Text(stringResource(R.string.payment_history), style = MaterialTheme.typography.titleMedium)
    if (payments.isEmpty()) {
        Text(
            stringResource(R.string.payment_history_empty),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    payments.forEach { payment ->
        ListItem(
            headlineContent = {
                Text(formatRupees(payment.amountPaise) + " · " + formatDate(payment.paidOn))
            },
            supportingContent = {
                Column {
                    Text(stringResource(R.string.paid_by, payment.paidBy.label()))
                    Text(stringResource(R.string.recorded_by, payment.recordedBy.label()))
                    if (payment.undone) {
                        Text(
                            stringResource(R.string.payment_undone),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )
    }
}
