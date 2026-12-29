package com.homemate.app.feature.family.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.ErrorState
import com.homemate.app.core.ui.LoadingState
import com.homemate.app.feature.family.data.Member

/** Loading, error and retry states shared by the screens that list people. */
@Composable
fun FamilyContent(viewModel: FamilyViewModel, content: @Composable (List<Member>) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Also shows people who joined while the app was in the background.
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    when (val current = state) {
        FamilyState.Loading ->
            LoadingState(stringResource(R.string.loading), Modifier.fillMaxWidth())
        FamilyState.NoConnection -> ErrorState(
            stringResource(R.string.error_no_connection),
            onRetry = viewModel::load,
            modifier = Modifier.fillMaxWidth(),
        )
        is FamilyState.Failed ->
            ErrorState(current.message, viewModel::load, Modifier.fillMaxWidth())
        is FamilyState.Loaded -> content(current.members)
    }
}
