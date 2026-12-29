package com.homemate.app

import androidx.lifecycle.SavedStateHandle
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.money.parseRupees
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.BillBody
import com.homemate.app.feature.bills.data.BillDetail
import com.homemate.app.feature.bills.data.BillList
import com.homemate.app.feature.bills.data.BillsRepository
import com.homemate.app.feature.bills.data.PayBody
import com.homemate.app.feature.bills.data.Totals
import com.homemate.app.feature.bills.ui.BillDetailViewModel
import com.homemate.app.feature.bills.ui.BillFilter
import com.homemate.app.feature.bills.ui.BillFormViewModel
import com.homemate.app.feature.bills.ui.BillStatus
import com.homemate.app.feature.bills.ui.FormError
import com.homemate.app.feature.bills.ui.Frequency
import com.homemate.app.feature.bills.ui.matching
import com.homemate.app.feature.bills.ui.paymentAddress
import com.homemate.app.feature.bills.ui.paymentStatus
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
        override suspend fun receipt(paymentId: String): ApiResult<String> =
            ApiResult.NoConnection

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
        override suspend fun answer(requestId: String, accept: Boolean) =
            ApiResult.Success(Unit)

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
        viewModel.edit { copy(name = "Rent", amount = "1500") }

        bills.saveResult = ApiResult.NoConnection
        viewModel.submit()
        bills.saveResult = ApiResult.Success(Unit)
        viewModel.submit()

        assertEquals(bills.saved[0].requestId, bills.saved[1].requestId)
        assertEquals("Rent", bills.saved[1].name)
        assertTrue(viewModel.form.value.saved)
    }

    @Test
    fun aCustomRepeatNeedsANumberOfDays() {
        val bills = FakeBills()
        val viewModel = BillFormViewModel(SavedStateHandle(), bills, FakeFamily)
        viewModel.edit {
            copy(name = "Water can", amount = "90", recurring = true, frequency = Frequency.CUSTOM)
        }

        viewModel.submit()
        assertEquals(FormError.BadDays, viewModel.form.value.error)
        assertTrue(bills.saved.isEmpty())

        viewModel.edit { copy(everyDays = "10") }
        viewModel.submit()
        assertEquals("custom", bills.saved.single().frequency)
        assertEquals(10, bills.saved.single().everyDays)
    }

    @Test
    fun filtersAndStatusFollowTheDueDate() {
        fun bill(id: String, dueInDays: Int, status: String = "unpaid") = Bill(
            id = id, type = "rent", name = id, amountPaise = 100, dueDate = "2026-01-01",
            assignedTo = null, status = status, paidOn = null, frequency = "once",
            everyDays = 0, notes = "", payTo = "", dueInDays = dueInDays, canEdit = true,
        )
        val list = BillList(
            Totals(0, 0, 0, 0),
            upcoming = listOf(bill("late", -2), bill("today", 0), bill("soon", 7), bill("far", 8)),
            paid = listOf(bill("done", -30, "paid")),
        )

        assertEquals(
            listOf(
                BillStatus.OVERDUE,
                BillStatus.DUE_TODAY,
                BillStatus.PENDING,
                BillStatus.UPCOMING,
                BillStatus.PAID,
            ),
            list.matching(BillFilter.ALL).map { it.paymentStatus },
        )
        assertEquals(listOf("late"), list.matching(BillFilter.OVERDUE).map { it.id })
        assertEquals(listOf("soon", "far"), list.matching(BillFilter.UPCOMING).map { it.id })
        assertEquals(4, list.matching(BillFilter.PENDING).size)
        assertEquals(listOf("done"), list.matching(BillFilter.PAID).map { it.id })
    }

    @Test
    fun onlyUpiIdsAndHttpsLinksAreOpened() {
        assertEquals(
            "upi://pay?pa=owner@okbank&pn=House%20%26%20rent&am=1500&cu=INR",
            paymentAddress("owner@okbank", "House & rent", 150_000),
        )
        assertEquals("https://example.com/pay", paymentAddress("https://example.com/pay", "a", 1))
        assertNull(paymentAddress("http://example.com", "a", 1))
        assertNull(paymentAddress("intent://evil", "a", 1))
        assertNull(paymentAddress("owner@okbank&am=1", "a", 1))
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
