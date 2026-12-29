package com.homemate.app.feature.bills.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.ui.LoadState
import com.homemate.app.core.ui.toLoadState
import com.homemate.app.feature.bills.data.BillList
import com.homemate.app.feature.bills.data.BillsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BillsViewModel @Inject constructor(private val repository: BillsRepository) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<BillList>>(LoadState.Loading)
    val state: StateFlow<LoadState<BillList>> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            // Keep the old list on screen while refreshing it.
            if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
            _state.value = repository.list().toLoadState()
        }
    }
}
