package com.homemate.app.feature.groceries.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.Badge
import com.homemate.app.core.ui.DropdownField
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.core.ui.SummaryTile
import com.homemate.app.feature.groceries.data.GroceryCounts
import com.homemate.app.feature.groceries.data.GroceryItem

@Composable
fun GroceriesScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onShopping: () -> Unit,
    onHistory: () -> Unit,
    viewModel: GroceriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    var listing by remember { mutableStateOf<GroceryItem?>(null) }

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(stringResource(R.string.tab_groceries)) {
        Loadable(state, viewModel::load) { list ->
            Counts(list.counts, filter.stock) { viewModel.show { copy(stock = it) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onShopping,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.button_shopping_list, list.counts.shopping)) }
                OutlinedButton(
                    onClick = onHistory,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.button_history)) }
            }
            PrimaryButton(stringResource(R.string.action_add_item), onAdd)

            if (list.items.isEmpty()) {
                Hint(stringResource(R.string.groceries_none))
            } else {
                Filters(filter, viewModel)
                action.error?.let { ActionError(it) }
                val items = list.items.matching(filter)
                if (items.isEmpty()) Hint(stringResource(R.string.groceries_no_match))
                items.forEach { item ->
                    ItemCard(
                        item = item,
                        busy = action.busy,
                        onOpen = { onOpen(item.id) },
                        onChange = { viewModel.adjust(item, it) },
                        onList = { listing = item },
                        onShopping = onShopping,
                    )
                }
            }
        }
    }

    listing?.let { item ->
        AddToListDialog(item, onAdd = { viewModel.addToList(item, it) }) { listing = null }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun ActionError(message: String) {
    Text(
        message.ifEmpty { stringResource(R.string.error_no_connection) },
        color = MaterialTheme.colorScheme.error,
    )
}

/** Tapping a count shows just those items; tapping "Items" shows all. */
@Composable
private fun Counts(counts: GroceryCounts, selected: Stock?, onSelect: (Stock?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f)
        SummaryTile(
            R.drawable.ic_basket,
            Tones.Teal,
            counts.total.toString(),
            stringResource(R.string.count_items),
            tile,
        ) { onSelect(null) }
        SummaryTile(
            R.drawable.ic_clock,
            Tones.Amber,
            counts.low.toString(),
            stringResource(R.string.count_low),
            tile,
        ) { onSelect(if (selected == Stock.LOW) null else Stock.LOW) }
        SummaryTile(
            R.drawable.ic_basket,
            Tones.Red,
            counts.out.toString(),
            stringResource(R.string.count_out),
            tile,
        ) { onSelect(if (selected == Stock.OUT) null else Stock.OUT) }
    }
}

@Composable
private fun Filters(filter: GroceryFilter, viewModel: GroceriesViewModel) {
    OutlinedTextField(
        value = filter.query,
        onValueChange = { viewModel.show { copy(query = it) } },
        label = { Text(stringResource(R.string.label_search)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    DropdownField(
        label = stringResource(R.string.label_category),
        selected = filter.category,
        options = listOf(null) + Category.entries,
        text = { stringResource(it?.label ?: R.string.all_categories) },
        onSelect = { viewModel.show { copy(category = it) } },
    )
    DropdownField(
        label = stringResource(R.string.label_sort),
        selected = filter.sort,
        options = SortBy.entries,
        text = { stringResource(it.label) },
        onSelect = { viewModel.show { copy(sort = it) } },
    )
    filter.stock?.let {
        TextButton(onClick = { viewModel.show { copy(stock = null) } }) {
            Text(stringResource(R.string.showing_only, stringResource(it.label)))
        }
    }
}

@Composable
private fun ItemCard(
    item: GroceryItem,
    busy: Boolean,
    onOpen: () -> Unit,
    onChange: (Long) -> Unit,
    onList: () -> Unit,
    onShopping: () -> Unit,
) {
    val category = Category.of(item.category)
    val stock = Stock.of(item.status)
    SoftCard(onClick = onOpen) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconCircle(R.drawable.ic_basket, category.tone)
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val detail = listOf(item.brand, stringResource(category.label))
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")
                    Text(detail, style = MaterialTheme.typography.bodyMedium)
                }
                Badge(stringResource(stock.label), stock.tone)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StockStepper(item, busy, onChange)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    if (item.listId == null) {
                        TextButton(onClick = onList, enabled = !busy) {
                            Text(stringResource(R.string.action_add_to_list))
                        }
                    } else {
                        TextButton(onClick = onShopping) {
                            Text(stringResource(R.string.on_list))
                        }
                    }
                }
            }
        }
    }
}
