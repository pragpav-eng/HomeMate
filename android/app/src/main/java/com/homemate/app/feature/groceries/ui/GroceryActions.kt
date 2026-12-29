package com.homemate.app.feature.groceries.ui

import com.homemate.app.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActionState(
    val busy: Boolean = false,
    /** Empty means there was no connection. */
    val error: String? = null,
)

/**
 * Runs one button press at a time, so a double tap cannot count twice, then
 * reloads so the screen shows what the server has.
 */
class Actions {
    private val _state = MutableStateFlow(ActionState())
    val state: StateFlow<ActionState> = _state.asStateFlow()

    fun clear() {
        _state.value = ActionState()
    }

    fun <T> run(
        scope: CoroutineScope,
        request: suspend () -> ApiResult<T>,
        after: suspend (ApiResult<T>) -> Unit,
    ) {
        if (_state.value.busy) return
        _state.value = ActionState(busy = true)
        scope.launch {
            val result = request()
            after(result)
            _state.value = ActionState(
                error = when (result) {
                    is ApiResult.Success -> null
                    is ApiResult.Rejected -> result.message
                    ApiResult.NoConnection -> ""
                },
            )
        }
    }
}
