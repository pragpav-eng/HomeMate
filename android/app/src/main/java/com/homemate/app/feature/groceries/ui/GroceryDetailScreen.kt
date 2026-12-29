package com.homemate.app.feature.groceries.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
import com.homemate.app.core.ui.Badge
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.LoadState
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.core.ui.SectionHeader
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.ui.label
import com.homemate.app.feature.groceries.data.GroceryItem

@Composable
fun GroceryDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onShopping: () -> Unit,
    viewModel: GroceryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var listing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }
    LaunchedEffect(deleted) { if (deleted) onBack() }

    val loaded = (state as? LoadState.Ready)?.data?.item
    AppScreen(
        title = stringResource(R.string.title_item),
        onBack = onBack,
        actions = {
            if (loaded != null && loaded.canEdit) {
                IconButton(onClick = { onEdit(loaded.id) }) {
                    Icon(
                        painterResource(R.drawable.ic_pencil),
                        contentDescription = stringResource(R.string.action_edit),
                    )
                }
            }
        },
    ) {
        Loadable(state, viewModel::load) { (item, purchases) ->
            Heading(item)
            SoftCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StockStepper(item, action.busy, viewModel::adjust)
                    Facts(item)
                }
            }
            action.error?.let { ActionError(it) }
            if (item.listId == null) {
                PrimaryButton(
                    stringResource(R.string.action_add_to_list),
                    { listing = true },
                    busy = action.busy,
                )
            } else {
                PrimaryButton(stringResource(R.string.action_see_list), onShopping)
            }
            if (item.canEdit) {
                SecondaryButton(stringResource(R.string.action_delete_item)) { deleting = true }
            }
            SectionHeader(stringResource(R.string.title_history))
            if (purchases.isEmpty()) Text(stringResource(R.string.history_none_item))
            purchases.forEach { PurchaseCard(it) }

            if (listing) {
                AddToListDialog(item, onAdd = viewModel::addToList) { listing = false }
            }
            if (deleting) {
                ConfirmDialog(
                    title = stringResource(R.string.ask_delete_item, item.name),
                    message = stringResource(R.string.explain_delete_item),
                    confirmText = stringResource(R.string.action_delete),
                    onConfirm = viewModel::delete,
                    onDismiss = { deleting = false },
                )
            }
        }
    }
}

@Composable
private fun Heading(item: GroceryItem) {
    val category = Category.of(item.category)
    val stock = Stock.of(item.status)
    SoftCard {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(R.drawable.ic_basket, category.tone, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(category.label))
            }
            Badge(stringResource(stock.label), stock.tone)
        }
    }
}

@Composable
private fun Facts(item: GroceryItem) {
    if (item.minimum > 0) {
        Text(
            stringResource(R.string.fact_minimum, quantityWithUnit(item.minimum, item.unit)),
        )
    }
    if (item.listId != null) {
        Text(stringResource(R.string.fact_to_buy, quantityWithUnit(item.listQuantity, item.unit)))
    }
    if (item.brand.isNotEmpty()) Text(stringResource(R.string.fact_brand, item.brand))
    if (item.pricePaise > 0) {
        Text(stringResource(R.string.fact_price, formatRupees(item.pricePaise)))
    }
    if (item.notes.isNotEmpty()) Text(stringResource(R.string.fact_notes, item.notes))
    Text(
        stringResource(R.string.fact_added, item.addedBy.label(), formatDate(item.addedOn)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
