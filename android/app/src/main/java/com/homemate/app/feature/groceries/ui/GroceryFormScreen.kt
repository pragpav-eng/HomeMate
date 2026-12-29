package com.homemate.app.feature.groceries.ui

import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.DropdownField
import com.homemate.app.core.ui.ErrorState
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton

@Composable
fun GroceryFormScreen(onBack: () -> Unit, viewModel: GroceryFormViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    LaunchedEffect(form.saved) { if (form.saved) onBack() }

    val title = if (viewModel.itemId == null) R.string.title_add_item else R.string.title_edit_item
    AppScreen(stringResource(title), onBack = onBack) {
        Loadable(ready, viewModel::load) {
            Words(form.name, R.string.label_item_name) {
                viewModel.edit { copy(name = it.take(40)) }
            }
            DropdownField(
                label = stringResource(R.string.label_category),
                selected = form.category,
                options = Category.entries,
                text = { stringResource(it.label) },
                onSelect = { viewModel.edit { copy(category = it) } },
            )
            DropdownField(
                label = stringResource(R.string.label_unit),
                selected = form.unit,
                options = MeasureUnit.entries,
                text = { stringResource(it.label) },
                onSelect = { viewModel.edit { copy(unit = it) } },
            )
            NumberField(form.quantity, stringResource(R.string.label_quantity)) {
                viewModel.edit { copy(quantity = it) }
            }
            NumberField(form.minimum, stringResource(R.string.label_minimum)) {
                viewModel.edit { copy(minimum = it) }
            }
            NumberField(form.price, stringResource(R.string.label_estimated_price)) {
                viewModel.edit { copy(price = it) }
            }
            Words(form.brand, R.string.label_brand) {
                viewModel.edit { copy(brand = it.take(30)) }
            }
            Words(form.notes, R.string.label_notes_optional) {
                viewModel.edit { copy(notes = it.take(200)) }
            }
            if (viewModel.itemId == null) {
                ListItem(
                    modifier = Modifier.toggleable(
                        value = form.toList,
                        role = Role.Switch,
                        onValueChange = { viewModel.edit { copy(toList = it) } },
                    ),
                    headlineContent = { Text(stringResource(R.string.label_also_to_list)) },
                    trailingContent = { Switch(checked = form.toList, onCheckedChange = null) },
                )
            }

            when (val error = form.error) {
                null -> Unit
                ItemError.NoConnection -> ErrorState(
                    stringResource(R.string.error_no_connection),
                    onRetry = viewModel::submit,
                )
                else -> Text(error.text(), color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(
                stringResource(R.string.action_save_item),
                viewModel::submit,
                busy = form.submitting,
            )
        }
    }
}

@Composable
private fun Words(value: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ItemError.text(): String = when (this) {
    ItemError.MissingName -> stringResource(R.string.error_bill_name)
    ItemError.BadQuantity -> stringResource(R.string.error_quantity)
    ItemError.BadPrice -> stringResource(R.string.error_amount)
    ItemError.NoConnection -> stringResource(R.string.error_no_connection)
    is ItemError.FromServer -> message
}
