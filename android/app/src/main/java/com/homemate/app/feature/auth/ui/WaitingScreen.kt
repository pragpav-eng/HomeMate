package com.homemate.app.feature.auth.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.homemate.app.R
import com.homemate.app.core.auth.PendingJoin
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.SecondaryButton
import com.homemate.app.feature.auth.data.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val CHECK_EVERY_MS = 10_000L

@HiltViewModel
class WaitingViewModel @Inject constructor(
    private val repository: AuthRepository,
) : ViewModel() {
    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    private var checking: Job? = null

    /** One at a time: a sleeping server can take a minute to answer. */
    fun check() {
        if (checking?.isActive == true) return
        checking = viewModelScope.launch {
            _offline.value = repository.checkJoin() is ApiResult.NoConnection
        }
    }
}

/** Shown after asking to join, until an admin answers. */
@Composable
fun WaitingScreen(
    pending: PendingJoin,
    onCancel: () -> Unit,
    viewModel: WaitingViewModel = hiltViewModel(),
) {
    val offline by viewModel.offline.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current

    // Only while the screen is showing.
    LaunchedEffect(owner, viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.check()
                delay(CHECK_EVERY_MS)
            }
        }
    }

    if (pending.declined) {
        AppScreen(stringResource(R.string.title_declined)) {
            Text(stringResource(R.string.declined_explanation, pending.familyName))
            PrimaryButton(stringResource(R.string.action_ok), onCancel)
        }
    } else {
        AppScreen(stringResource(R.string.title_waiting)) {
            Text(
                stringResource(R.string.waiting_explanation, pending.familyName),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (pending.code.isNotEmpty()) {
                Text(
                    stringResource(R.string.your_check_code, pending.code),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            Text(stringResource(R.string.waiting_no_admin))
            if (offline) {
                Text(
                    stringResource(R.string.error_no_connection),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PrimaryButton(stringResource(R.string.action_check_now), viewModel::check)
            SecondaryButton(stringResource(R.string.action_cancel_request), onCancel)
        }
    }
}
