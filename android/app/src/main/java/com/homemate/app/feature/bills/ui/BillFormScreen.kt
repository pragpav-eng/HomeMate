package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
import com.homemate.app.feature.family.data.Member

@Composable
fun BillFormScreen(onBack: () -> Unit, viewModel: BillFormViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    LaunchedEffect(form.saved) { if (form.saved) onBack() }

    val title = if (viewModel.billId == null) R.string.title_add_bill else R.string.title_edit_bill
    AppScreen(stringResource(title), onBack = onBack) {
        Loadable(members, viewModel::load) { people ->
            Image(
                painterResource(R.drawable.ill_bill),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().heightIn(max = 96.dp),
            )
            Input(
                value = form.name,
                label = R.string.label_bill_name,
                hint = R.string.hint_bill_name,
                onChange = { viewModel.edit { copy(name = it.take(40)) } },
            )
            DropdownField(
                label = stringResource(R.string.label_bill_type),
                selected = form.type,
                options = BillType.entries,
                text = { stringResource(it.label) },
                onSelect = { viewModel.edit { copy(type = it) } },
            )
            Input(
                value = form.amount,
                label = R.string.label_amount_required,
                hint = R.string.hint_amount,
                keyboard = KeyboardType.Decimal,
                onChange = { viewModel.edit { copy(amount = it.take(11)) } },
            )
            DateField(
                label = stringResource(R.string.label_due_date_required),
                date = form.dueDate,
                onSelect = { viewModel.edit { copy(dueDate = it) } },
            )
            Recurrence(form, viewModel)
            Assignee(people, form.assignedTo) { viewModel.edit { copy(assignedTo = it) } }
            Input(
                value = form.payTo,
                label = R.string.label_pay_to_optional,
                hint = R.string.hint_pay_to,
                keyboard = KeyboardType.Email,
                onChange = { viewModel.edit { copy(payTo = it.take(200)) } },
            )
            Input(
                value = form.notes,
                label = R.string.label_notes_optional,
                hint = R.string.hint_notes,
                onChange = { viewModel.edit { copy(notes = it.take(200)) } },
                singleLine = false,
            )

            when (val error = form.error) {
                null -> Unit
                FormError.NoConnection -> ErrorState(
                    stringResource(R.string.error_no_connection),
                    onRetry = viewModel::submit,
                )
                else -> Text(error.text(), color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(
                stringResource(R.string.action_save_bill),
                viewModel::submit,
                busy = form.submitting,
            )
        }
    }
}

@Composable
private fun Recurrence(form: BillForm, viewModel: BillFormViewModel) {
    ListItem(
        modifier = Modifier.toggleable(
            value = form.recurring,
            role = Role.Switch,
            onValueChange = { viewModel.edit { copy(recurring = it) } },
        ),
        headlineContent = { Text(stringResource(R.string.label_recurring)) },
        supportingContent = { Text(stringResource(R.string.repeat_hint)) },
        trailingContent = { Switch(checked = form.recurring, onCheckedChange = null) },
    )
    if (!form.recurring) return
    DropdownField(
        label = stringResource(R.string.label_frequency),
        selected = form.frequency,
        options = Frequency.entries,
        text = { stringResource(it.label) },
        onSelect = { viewModel.edit { copy(frequency = it) } },
    )
    if (form.frequency == Frequency.CUSTOM) {
        Input(
            value = form.everyDays,
            label = R.string.label_every_days,
            hint = R.string.hint_every_days,
            keyboard = KeyboardType.Number,
            onChange = { viewModel.edit { copy(everyDays = it.filter(Char::isDigit).take(3)) } },
        )
    }
}

@Composable
private fun Assignee(people: List<Member>, selected: String?, onSelect: (String?) -> Unit) {
    DropdownField(
        label = stringResource(R.string.label_assigned),
        selected = people.find { it.id == selected },
        options = listOf(null) + people,
        text = { member ->
            member?.let { personName(it.name, it.relation) } ?: stringResource(R.string.nobody)
        },
        onSelect = { onSelect(it?.id) },
    )
}

@Composable
private fun Input(
    value: String,
    label: Int,
    hint: Int,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(hint)) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) {
                KeyboardCapitalization.Sentences
            } else {
                KeyboardCapitalization.None
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FormError.text(): String = when (this) {
    FormError.MissingName -> stringResource(R.string.error_bill_name)
    FormError.BadAmount -> stringResource(R.string.error_amount)
    FormError.BadDays -> stringResource(R.string.error_days)
    FormError.NoConnection -> stringResource(R.string.error_no_connection)
    is FormError.FromServer -> message
}
