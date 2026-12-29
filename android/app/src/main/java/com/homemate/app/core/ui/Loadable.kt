package com.homemate.app.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.core.network.ApiResult

/** What a screen knows about data it asked the server for. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val data: T) : LoadState<T>
    data object NoConnection : LoadState<Nothing>
    data class Failed(val message: String) : LoadState<Nothing>
}

fun <T> ApiResult<T>.toLoadState(): LoadState<T> = when (this) {
    is ApiResult.Success -> LoadState.Ready(value)
    is ApiResult.Rejected -> LoadState.Failed(message)
    ApiResult.NoConnection -> LoadState.NoConnection
}

/** The loading, error and retry parts, then the content once it has arrived. */
@Composable
fun <T> Loadable(state: LoadState<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        LoadState.Loading ->
            LoadingState(stringResource(R.string.loading), Modifier.fillMaxWidth())
        LoadState.NoConnection -> ErrorState(
            stringResource(R.string.error_no_connection),
            onRetry,
            Modifier.fillMaxWidth(),
        )
        is LoadState.Failed -> ErrorState(state.message, onRetry, Modifier.fillMaxWidth())
        is LoadState.Ready -> content(state.data)
    }
}
