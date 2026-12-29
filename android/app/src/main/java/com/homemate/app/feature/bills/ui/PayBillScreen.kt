package com.homemate.app.feature.bills.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.date.todayInIndia
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.DateField
import com.homemate.app.core.ui.DropdownField
import com.homemate.app.core.ui.ErrorState
import com.homemate.app.core.ui.LinkButton
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.family.data.Member
import kotlinx.coroutines.launch

@Composable
fun PayBillScreen(onBack: () -> Unit, viewModel: PayBillViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(form.paid) { if (form.paid) onBack() }

    AppScreen(stringResource(R.string.title_pay), onBack = onBack) {
        Loadable(data, viewModel::load) { (bill, members) ->
            SoftCard {
                Column(Modifier.padding(16.dp)) {
                    Text(bill.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatRupees(bill.amountPaise),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(bill.dueText())
                }
            }
            if (bill.payTo.isNotEmpty()) OpenPaymentApp(bill)

            Text(
                stringResource(R.string.record_payment),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = form.method == method,
                        onClick = { viewModel.edit { copy(method = method) } },
                        label = { Text(stringResource(method.label)) },
                    )
                }
            }
            DropdownField(
                label = stringResource(R.string.label_who_paid),
                selected = members.find { it.id == form.paidBy },
                options = members,
                text = { member -> member?.let { personName(it.name, it.relation) }.orEmpty() },
                onSelect = { member -> viewModel.edit { copy(paidBy = member?.id.orEmpty()) } },
            )
            DateField(
                label = stringResource(R.string.label_paid_on),
                date = form.paidOn,
                onSelect = { viewModel.edit { copy(paidOn = it) } },
                latest = todayInIndia(),
            )
            ReceiptPicker(form.receipt != null) { viewModel.edit { copy(receipt = it) } }
            SplitChoice(form, members, viewModel)

            form.error?.let { message ->
                if (message.isEmpty()) {
                    ErrorState(
                        stringResource(R.string.error_no_connection),
                        onRetry = viewModel::submit,
                    )
                } else {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
            val nobodyToSplit = form.split && form.sharers.isEmpty()
            if (nobodyToSplit) {
                Text(
                    stringResource(R.string.error_no_sharers),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PrimaryButton(
                stringResource(R.string.action_confirm_payment),
                { if (!nobodyToSplit) confirming = true },
                busy = form.submitting,
            )

            if (confirming) {
                ConfirmDialog(
                    title = stringResource(R.string.ask_mark_paid, bill.name),
                    message = stringResource(
                        R.string.explain_mark_paid,
                        formatRupees(bill.amountPaise),
                    ),
                    confirmText = stringResource(R.string.action_mark_paid),
                    onConfirm = viewModel::submit,
                    onDismiss = { confirming = false },
                )
            }
        }
    }
}

/** Hands over to another app. HomeMate never moves money itself. */
@Composable
private fun OpenPaymentApp(bill: Bill) {
    val context = LocalContext.current
    var failed by rememberSaveable { mutableStateOf(false) }
    val address = paymentAddress(bill.payTo, bill.name, bill.amountPaise) ?: return

    Text(stringResource(R.string.pay_to_check, bill.payTo))
    SecondaryButton(stringResource(R.string.action_open_payment)) {
        failed = try {
            context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri()))
            false
        } catch (_: ActivityNotFoundException) {
            true
        }
    }
    if (failed) {
        Text(
            stringResource(R.string.error_no_payment_app),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun ReceiptPicker(added: Boolean, onPhoto: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val photo = readReceipt(context, uri)
                failed = photo == null
                onPhoto(photo)
            }
        }
    }

    SecondaryButton(
        stringResource(if (added) R.string.action_change_receipt else R.string.action_add_receipt),
    ) { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    if (added) {
        LinkButton(stringResource(R.string.action_remove_receipt)) { onPhoto(null) }
    }
    if (failed) {
        Text(stringResource(R.string.error_photo), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SplitChoice(form: PayForm, members: List<Member>, viewModel: PayBillViewModel) {
    ListItem(
        modifier = Modifier.toggleable(
            value = form.split,
            role = Role.Switch,
            onValueChange = { viewModel.edit { copy(split = it) } },
        ),
        headlineContent = { Text(stringResource(R.string.label_split)) },
        supportingContent = { Text(stringResource(R.string.split_hint)) },
        trailingContent = { Switch(checked = form.split, onCheckedChange = null) },
    )
    if (!form.split) return
    members.forEach { member ->
        val checked = member.id in form.sharers
        ListItem(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .toggleable(value = checked, role = Role.Checkbox) {
                    viewModel.toggleSharer(member.id)
                },
            leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
            headlineContent = { Text(personName(member.name, member.relation)) },
        )
    }
}
