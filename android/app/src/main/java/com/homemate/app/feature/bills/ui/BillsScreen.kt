package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.Loadable
import com.homemate.app.feature.bills.data.Bill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    viewModel: BillsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(
        title = stringResource(R.string.tab_bills),
        fab = {
            ExtendedFloatingActionButton(onClick = onAdd) {
                Text(stringResource(R.string.action_add_bill))
            }
        },
    ) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            listOf(R.string.bills_upcoming, R.string.bills_paid).forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(stringResource(title)) },
                )
            }
        }
        Loadable(state, viewModel::load) { lists ->
            val bills = if (tab == 0) lists.upcoming else lists.paid
            if (bills.isEmpty()) {
                Text(
                    stringResource(
                        if (tab == 0) R.string.bills_none_upcoming else R.string.bills_none_paid,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            bills.forEach { BillRow(it, onClick = { onOpen(it.id) }) }
        }
        Spacer(Modifier.height(80.dp)) // room for the button over the last bill
    }
}

@Composable
private fun BillRow(bill: Bill, onClick: () -> Unit) {
    val date = bill.paidOn?.let { stringResource(R.string.bill_paid_on, formatDate(it)) }
        ?: stringResource(R.string.bill_due_on, formatDate(bill.dueDate))
    val assignee = bill.assignedTo?.let { it.label() }

    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(bill.name) },
            supportingContent = {
                Column {
                    Text(stringResource(BillType.of(bill.type).label) + " · " + date)
                    if (assignee != null) Text(assignee)
                }
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatRupees(bill.amountPaise),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (bill.overdue) OverdueLabel()
                }
            },
        )
    }
}

@Composable
fun OverdueLabel() {
    Text(
        stringResource(R.string.bill_overdue),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
    )
}
