package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.DateField
import com.homemate.app.core.ui.DropdownField
import com.homemate.app.core.ui.ErrorState
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton

@Composable
fun BillFormScreen(onBack: () -> Unit, viewModel: BillFormViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    LaunchedEffect(form.saved) { if (form.saved) onBack() }

    val title = if (viewModel.billId == null) R.string.title_add_bill else R.string.title_edit_bill
    AppScreen(stringResource(title), onBack = onBack) {
        Loadable(members, viewModel::load) { people ->
            val typeName = stringResource(form.type.label)
            val submit = { viewModel.submit(typeName) }

            DropdownField(
                label = stringResource(R.string.label_bill_type),
                selected = form.type,
                options = BillType.entries,
                text = { stringResource(it.label) },
                onSelect = { viewModel.edit { copy(type = it) } },
            )
            OutlinedTextField(
                value = form.name,
                onValueChange = { viewModel.edit { copy(name = it.take(40)) } },
                label = { Text(stringResource(R.string.label_bill_name)) },
                placeholder = { Text(typeName) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.amount,
                onValueChange = { viewModel.edit { copy(amount = it.take(11)) } },
                label = { Text(stringResource(R.string.label_amount)) },
                prefix = { Text("₹ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            DateField(
                label = stringResource(R.string.label_due_date),
                date = form.dueDate,
                onSelect = { viewModel.edit { copy(dueDate = it) } },
            )
            DropdownField(
                label = stringResource(R.string.label_assigned),
                selected = people.find { it.id == form.assignedTo },
                options = listOf(null) + people,
                text = { member ->
                    member?.let { personName(it.name, it.relation) }
                        ?: stringResource(R.string.nobody)
                },
                onSelect = { viewModel.edit { copy(assignedTo = it?.id) } },
            )
            ListItem(
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .toggleable(
                        value = form.repeatsMonthly,
                        role = Role.Switch,
                        onValueChange = { viewModel.edit { copy(repeatsMonthly = it) } },
                    ),
                headlineContent = { Text(stringResource(R.string.label_repeat)) },
                supportingContent = { Text(stringResource(R.string.repeat_hint)) },
                trailingContent = { Switch(checked = form.repeatsMonthly, onCheckedChange = null) },
            )

            when (val error = form.error) {
                null -> Unit
                FormError.NoConnection ->
                    ErrorState(stringResource(R.string.error_no_connection), onRetry = submit)
                else -> Text(
                    when (error) {
                        FormError.MissingName -> stringResource(R.string.error_bill_name)
                        FormError.BadAmount -> stringResource(R.string.error_amount)
                        is FormError.FromServer -> error.message
                        FormError.NoConnection -> ""
                    },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PrimaryButton(stringResource(R.string.action_save), submit, busy = form.submitting)
        }
    }
}
