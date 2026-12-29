package com.homemate.app.feature.groceries.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.date.todayInIndia
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.core.ui.toLoadState
import com.homemate.app.feature.family.data.FamilyRepository
import com.homemate.app.feature.family.data.Member
import com.homemate.app.feature.groceries.data.GroceryItem
import com.homemate.app.feature.groceries.data.GroceryList
import com.homemate.app.feature.groceries.data.GroceryRepository
import com.homemate.app.feature.groceries.data.Purchase
import com.homemate.app.feature.groceries.data.PurchaseBody
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class GroceriesViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: GroceryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<GroceryList>>(LoadState.Loading)
    val state: StateFlow<LoadState<GroceryList>> = _state.asStateFlow()

    private val _filter = MutableStateFlow(
        GroceryFilter(stock = Stock.entries.find { it.code == saved.get<String>("stock") }),
    )
    val filter: StateFlow<GroceryFilter> = _filter.asStateFlow()

    private val actions = Actions()
    val action = actions.state

    fun show(change: GroceryFilter.() -> GroceryFilter) = _filter.update(change)

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun adjust(item: GroceryItem, change: Long) =
        actions.run(viewModelScope, { repository.adjust(item.id, change) }) { refresh() }

    fun addToList(item: GroceryItem, quantity: Long) =
        actions.run(viewModelScope, { repository.addToList(item.id, quantity) }) { refresh() }

    private suspend fun refresh() {
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        _state.value = repository.list().toLoadState()
    }
}

data class ItemData(val item: GroceryItem, val purchases: List<Purchase>)

@HiltViewModel
class GroceryDetailViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: GroceryRepository,
) : ViewModel() {
    private val itemId: String = checkNotNull(saved["id"])

    private val _state = MutableStateFlow<LoadState<ItemData>>(LoadState.Loading)
    val state: StateFlow<LoadState<ItemData>> = _state.asStateFlow()

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private val actions = Actions()
    val action = actions.state

    fun load() {
        if (_deleted.value) return
        viewModelScope.launch { refresh() }
    }

    fun adjust(change: Long) =
        actions.run(viewModelScope, { repository.adjust(itemId, change) }) { refresh() }

    fun addToList(quantity: Long) =
        actions.run(viewModelScope, { repository.addToList(itemId, quantity) }) { refresh() }

    fun delete() = actions.run(viewModelScope, { repository.delete(itemId) }) {
        if (it is ApiResult.Success) _deleted.value = true
    }

    private suspend fun refresh() {
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        val list = repository.list()
        val history = repository.history(itemId)
        _state.value = when {
            list is ApiResult.Success && history is ApiResult.Success -> {
                val item = list.value.items.find { it.id == itemId }
                if (item == null) {
                    LoadState.Failed("This item was deleted")
                } else {
                    LoadState.Ready(ItemData(item, history.value))
                }
            }
            list is ApiResult.Rejected -> LoadState.Failed(list.message)
            history is ApiResult.Rejected -> LoadState.Failed(history.message)
            else -> LoadState.NoConnection
        }
    }
}

data class ShoppingData(val items: List<GroceryItem>, val low: Int, val members: List<Member>)

/** The "Bought" box for one item. */
data class BuyForm(
    val item: GroceryItem,
    /** Kept while retrying, so a purchase is never recorded twice. */
    val requestId: String = UUID.randomUUID().toString(),
    val quantity: String,
    val price: String = "",
    val boughtBy: String,
    val date: String = todayInIndia(),
)

@HiltViewModel
class ShoppingViewModel @Inject constructor(
    private val repository: GroceryRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<ShoppingData>>(LoadState.Loading)
    val state: StateFlow<LoadState<ShoppingData>> = _state.asStateFlow()

    private val _buying = MutableStateFlow<BuyForm?>(null)
    val buying: StateFlow<BuyForm?> = _buying.asStateFlow()

    private val actions = Actions()
    val action = actions.state

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun remove(item: GroceryItem) =
        actions.run(viewModelScope, { repository.removeFromList(item.id) }) { refresh() }

    fun addLow() = actions.run(viewModelScope, { repository.addLow() }) { refresh() }

    fun startBuying(item: GroceryItem) {
        val me = (_state.value as? LoadState.Ready)?.data?.members?.find { it.you } ?: return
        actions.clear()
        _buying.value = BuyForm(
            item = item,
            quantity = quantityText(item.listQuantity),
            boughtBy = me.id,
        )
    }

    fun edit(change: BuyForm.() -> BuyForm) = _buying.update { it?.change() }

    fun stopBuying() {
        _buying.value = null
    }

    fun confirmPurchase(quantity: Long, pricePaise: Long) {
        val form = _buying.value ?: return
        val listId = form.item.listId ?: return
        val body = PurchaseBody(
            requestId = form.requestId,
            listId = listId,
            quantity = quantity,
            pricePaise = pricePaise,
            boughtBy = form.boughtBy,
            date = form.date,
        )
        actions.run(viewModelScope, { repository.purchase(form.item.id, body) }) {
            // With no connection the box stays open, ready to send again.
            if (it !is ApiResult.NoConnection) {
                _buying.value = null
                refresh()
            }
        }
    }

    private suspend fun refresh() {
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        val list = repository.list()
        val family = families.family()
        _state.value = when {
            list is ApiResult.Success && family is ApiResult.Success -> LoadState.Ready(
                ShoppingData(
                    items = list.value.items.filter { it.listId != null },
                    low = list.value.items.count { it.listId == null && it.status != "in" },
                    members = family.value.members,
                ),
            )
            list is ApiResult.Rejected -> LoadState.Failed(list.message)
            family is ApiResult.Rejected -> LoadState.Failed(family.message)
            else -> LoadState.NoConnection
        }
    }
}

@HiltViewModel
class PurchaseHistoryViewModel @Inject constructor(
    private val repository: GroceryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<Purchase>>>(LoadState.Loading)
    val state: StateFlow<LoadState<List<Purchase>>> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
            _state.value = repository.history().toLoadState()
        }
    }
}
