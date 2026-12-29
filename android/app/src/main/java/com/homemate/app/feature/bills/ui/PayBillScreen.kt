package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton

@Composable
fun PayBillScreen(onBack: () -> Unit, viewModel: PayBillViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(form.paid) { if (form.paid) onBack() }

    AppScreen(stringResource(R.string.action_mark_paid), onBack = onBack) {
        Loadable(data, viewModel::load) { (bill, members) ->
            Text(
                bill.name + " · " + formatRupees(bill.amountPaise),
                style = MaterialTheme.typography.titleLarge,
            )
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
            if (form.split) {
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
                stringResource(R.string.action_mark_paid),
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
