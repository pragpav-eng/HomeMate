package com.homemate.app.feature.groceries.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.homemate.app.R
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.bills.ui.label
import com.homemate.app.feature.groceries.data.GroceryItem
import com.homemate.app.feature.groceries.data.Purchase

/** − quantity +. Big enough to tap in a kitchen. */
@Composable
fun StockStepper(item: GroceryItem, busy: Boolean, onChange: (Long) -> Unit) {
    val step = MeasureUnit.of(item.unit).step
    val less = stringResource(R.string.action_use, item.name)
    val more = stringResource(R.string.action_add_stock, item.name)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = { onChange(-step) },
            enabled = !busy && item.quantity > 0,
            modifier = Modifier.size(48.dp).semantics { contentDescription = less },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            quantityWithUnit(item.quantity, item.unit),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        OutlinedButton(
            onClick = { onChange(step) },
            enabled = !busy,
            modifier = Modifier.size(48.dp).semantics { contentDescription = more },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

/** Asks how much to buy before putting an item on the shopping list. */
@Composable
fun AddToListDialog(item: GroceryItem, onAdd: (Long) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable {
        mutableStateOf(quantityText(MeasureUnit.of(item.unit).usual))
    }
    val quantity = parseQuantity(text)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.ask_add_to_list, item.name)) },
        text = { NumberField(text, quantityLabel(item.unit)) { text = it } },
        confirmButton = {
            TextButton(
                onClick = {
                    quantity?.let(onAdd)
                    onClose()
                },
                enabled = quantity != null,
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun quantityLabel(unit: String): String =
    stringResource(R.string.label_quantity_in, stringResource(MeasureUnit.of(unit).label))

@Composable
fun NumberField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(10)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun PurchaseCard(purchase: Purchase) {
    SoftCard {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconCircle(R.drawable.ic_check, Stock.IN.tone, size = 36.dp)
            Column {
                Text(
                    purchase.name + " · " + quantityWithUnit(purchase.quantity, purchase.unit),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (purchase.pricePaise > 0) Text(formatRupees(purchase.pricePaise))
                Text(stringResource(R.string.bought_by_on, purchase.boughtBy.label(), formatDate(purchase.date)))
            }
        }
    }
}
