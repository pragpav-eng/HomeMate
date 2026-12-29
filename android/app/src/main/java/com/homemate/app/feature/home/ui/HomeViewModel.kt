package com.homemate.app.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.core.ui.toLoadState
import com.homemate.app.feature.family.data.Family
import com.homemate.app.feature.family.data.FamilyRepository
import com.homemate.app.feature.home.data.HomeRepository
import com.homemate.app.feature.home.data.HomeSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Dashboard(val family: Family, val summary: HomeSummary)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val home: HomeRepository,
    private val families: FamilyRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<LoadState<Dashboard>>(LoadState.Loading)
    val state: StateFlow<LoadState<Dashboard>> = _state.asStateFlow()

    fun load() {
        // Keep showing the old numbers while refreshing them.
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        viewModelScope.launch {
            val summary = async { home.home() }
            val family = families.family()
            _state.value = combine(family, summary.await()).toLoadState()
        }
    }

    private fun combine(
        family: ApiResult<Family>,
        summary: ApiResult<HomeSummary>,
    ): ApiResult<Dashboard> = when {
        family !is ApiResult.Success -> family.failure()
        summary !is ApiResult.Success -> summary.failure()
        else -> ApiResult.Success(Dashboard(family.value, summary.value))
    }

    private fun ApiResult<*>.failure(): ApiResult<Dashboard> =
        if (this is ApiResult.Rejected) this else ApiResult.NoConnection
}
