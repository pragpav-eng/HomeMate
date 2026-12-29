package com.homemate.app

import androidx.lifecycle.SavedStateHandle
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.money.parseRupees
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.bills.data.BillBody
import com.homemate.app.feature.bills.data.BillDetail
import com.homemate.app.feature.bills.data.BillList
import com.homemate.app.feature.bills.data.BillsRepository
import com.homemate.app.feature.bills.data.PayBody
import com.homemate.app.feature.bills.ui.BillDetailViewModel
import com.homemate.app.feature.bills.ui.BillFormViewModel
import com.homemate.app.feature.family.data.Family
import com.homemate.app.feature.family.data.FamilyName
import com.homemate.app.feature.family.data.FamilyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BillsTest {

    private class FakeBills : BillsRepository {
        val saved = mutableListOf<BillBody>()
        var saveResult: ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun list(): ApiResult<BillList> = ApiResult.NoConnection
        override suspend fun detail(id: String): ApiResult<BillDetail> = ApiResult.NoConnection
        override suspend fun save(id: String?, body: BillBody) = saveResult.also { saved += body }
        override suspend fun delete(id: String): ApiResult<Unit> = ApiResult.Success(Unit)
        override suspend fun pay(id: String, body: PayBody): ApiResult<Unit> =
            ApiResult.Success(Unit)

        override suspend fun undoPayment(id: String, confirm: Boolean): ApiResult<Unit> =
            if (confirm) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Rejected("Money was settled", "SETTLED_WARNING")
            }
    }

    private object FakeFamily : FamilyRepository {
        override suspend fun family() =
            ApiResult.Success(Family(FamilyName("Sharma"), emptyList()))

        override suspend fun setAdmin(memberId: String, admin: Boolean) = ApiResult.Success(Unit)
        override suspend fun remove(memberId: String) = ApiResult.Success(Unit)
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun moneyUsesIndianGroupingAndWholePaise() {
        assertEquals("₹999", formatRupees(99_900))
        assertEquals("₹1,23,45,678.05", formatRupees(1_234_567_805))
        assertEquals(24_950L, parseRupees("249.5"))
        assertEquals(150_000L, parseRupees("1,500"))
        assertNull(parseRupees("0"))
        assertNull(parseRupees("12.345"))
    }

    @Test
    fun retryingASaveSendsTheSameRequestId() {
        val bills = FakeBills()
        val viewModel = BillFormViewModel(SavedStateHandle(), bills, FakeFamily)
        viewModel.edit { copy(amount = "1500") }

        bills.saveResult = ApiResult.NoConnection
        viewModel.submit("Rent")
        bills.saveResult = ApiResult.Success(Unit)
        viewModel.submit("Rent")

        assertEquals(bills.saved[0].requestId, bills.saved[1].requestId)
        assertEquals("Rent", bills.saved[1].name)
        assertTrue(viewModel.form.value.saved)
    }

    @Test
    fun undoAsksAgainWhenMoneyWasSettled() {
        val viewModel = BillDetailViewModel(SavedStateHandle(mapOf("id" to "1")), FakeBills())
        viewModel.undoPayment()
        assertEquals("Money was settled", viewModel.actions.value.settledWarning)

        viewModel.undoPayment(confirm = true)
        assertNull(viewModel.actions.value.settledWarning)
    }
}
