package com.homemate.app.feature.groceries.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.Loadable

@Composable
fun PurchaseHistoryScreen(
    onBack: () -> Unit,
    viewModel: PurchaseHistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(stringResource(R.string.title_history), onBack = onBack) {
        Loadable(state, viewModel::load) { purchases ->
            if (purchases.isEmpty()) {
                Text(
                    stringResource(R.string.history_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            purchases.forEach { PurchaseCard(it) }
        }
    }
}
