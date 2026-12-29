package com.homemate.app.feature.bills.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SummaryTile
import com.homemate.app.feature.bills.data.Totals

@Composable
fun BillsScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onPay: (String) -> Unit,
    viewModel: BillsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(stringResource(R.string.tab_bills)) {
        Loadable(state, viewModel::load) { list ->
            Summary(list.summary)
            // Wraps, so the chosen filter is never off the edge of the screen.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BillFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { viewModel.show(option) },
                        label = { Text(stringResource(option.label)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            val bills = list.matching(filter)
            if (bills.isEmpty()) {
                Text(
                    stringResource(filter.empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            bills.forEach { bill ->
                BillCard(bill, onOpen = { onOpen(bill.id) }, onPay = { onPay(bill.id) })
            }
        }
        PrimaryButton(stringResource(R.string.action_add_bill), onAdd)
    }
}

@Composable
private fun Summary(totals: Totals) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f)
        SummaryTile(
            R.drawable.ic_wallet,
            Tones.Teal,
            formatRupees(totals.monthTotalPaise),
            stringResource(R.string.summary_month),
            tile,
        )
        SummaryTile(
            R.drawable.ic_clock,
            Tones.Red,
            formatRupees(totals.pendingPaise),
            stringResource(R.string.summary_pending),
            tile,
        )
        SummaryTile(
            R.drawable.ic_check,
            Tones.Green,
            formatRupees(totals.paidThisMonthPaise),
            stringResource(R.string.summary_paid),
            tile,
        )
    }
}
