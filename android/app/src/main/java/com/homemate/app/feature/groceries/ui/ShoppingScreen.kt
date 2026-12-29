package com.homemate.app.feature.groceries.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.date.todayInIndia
import com.homemate.app.core.money.parseRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.DateField
import com.homemate.app.core.ui.DropdownField
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.ui.personName
import com.homemate.app.feature.family.data.Member

@Composable
fun ShoppingScreen(
    onBack: () -> Unit,
    onAddNew: () -> Unit,
    viewModel: ShoppingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val buying by viewModel.buying.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(stringResource(R.string.title_shopping), onBack = onBack) {
        Loadable(state, viewModel::load) { data ->
            if (buying == null) action.error?.let { ActionError(it) }
            if (data.items.isEmpty()) {
                Text(
                    stringResource(R.string.shopping_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            data.items.forEach { item ->
                SoftCard {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconCircle(R.drawable.ic_basket, Category.of(item.category).tone)
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(quantityWithUnit(item.listQuantity, item.unit))
                            TextButton(
                                onClick = { viewModel.remove(item) },
                                enabled = !action.busy,
                            ) { Text(stringResource(R.string.action_remove)) }
                        }
                        Button(onClick = { viewModel.startBuying(item) }, enabled = !action.busy) {
                            Text(stringResource(R.string.action_bought))
                        }
                    }
                }
            }
            if (data.low > 0) {
                PrimaryButton(
                    pluralStringResource(R.plurals.action_add_low, data.low, data.low),
                    viewModel::addLow,
                    busy = action.busy,
                )
            }
            SecondaryButton(stringResource(R.string.action_add_new_to_list), onAddNew)

            buying?.let { BuyDialog(it, data.members, action, viewModel) }
        }
    }
}

@Composable
private fun BuyDialog(
    form: BuyForm,
    members: List<Member>,
    action: ActionState,
    viewModel: ShoppingViewModel,
) {
    val quantity = parseQuantity(form.quantity)?.takeIf { it > 0 }
    val price = if (form.price.isBlank()) 0L else parseRupees(form.price)
    AlertDialog(
        onDismissRequest = viewModel::stopBuying,
        title = { Text(stringResource(R.string.title_bought, form.item.name)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NumberField(form.quantity, quantityLabel(form.item.unit)) {
                    viewModel.edit { copy(quantity = it) }
                }
                NumberField(form.price, stringResource(R.string.label_price_paid)) {
                    viewModel.edit { copy(price = it) }
                }
                DropdownField(
                    label = stringResource(R.string.label_who_bought),
                    selected = members.find { it.id == form.boughtBy },
                    options = members,
                    text = { it?.let { m -> personName(m.name, m.relation) }.orEmpty() },
                    onSelect = { viewModel.edit { copy(boughtBy = it?.id.orEmpty()) } },
                )
                DateField(
                    label = stringResource(R.string.label_bought_on),
                    date = form.date,
                    onSelect = { viewModel.edit { copy(date = it) } },
                    latest = todayInIndia(),
                )
                action.error?.let { ActionError(it) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (quantity != null && price != null) {
                        viewModel.confirmPurchase(quantity, price)
                    }
                },
                enabled = !action.busy && quantity != null && price != null,
            ) { Text(stringResource(R.string.action_add_to_stock)) }
        },
        dismissButton = {
            TextButton(onClick = viewModel::stopBuying) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
