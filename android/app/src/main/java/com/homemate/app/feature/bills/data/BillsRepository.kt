package com.homemate.app.feature.bills.data

import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import com.homemate.app.core.network.orThrow
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import javax.inject.Inject

@Serializable
data class Person(val id: String, val name: String, val relation: String, val left: Boolean)

@Serializable
data class Bill(
    val id: String,
    val type: String,
    val name: String,
    val amountPaise: Long,
    val dueDate: String,
    val assignedTo: Person?,
    val status: String,
    val paidOn: String?,
    val frequency: String,
    val everyDays: Int,
    val notes: String,
    val payTo: String,
    val dueInDays: Int,
    val canEdit: Boolean,
)

@Serializable
data class Totals(
    val monthTotalPaise: Long,
    val pendingPaise: Long,
    val overduePaise: Long,
    val paidThisMonthPaise: Long,
)

@Serializable
data class BillList(val summary: Totals, val upcoming: List<Bill>, val paid: List<Bill>)

@Serializable
data class Payment(
    val id: String,
    val amountPaise: Long,
    val paidOn: String,
    val paidBy: Person?,
    val recordedBy: Person?,
    val undone: Boolean,
    val method: String,
    val hasReceipt: Boolean,
)

@Serializable
data class BillDetail(
    val bill: Bill,
    val canUndo: Boolean,
    val split: Boolean,
    val history: List<Payment>,
)

/** [requestId] is null when editing: only new bills need it. */
@Serializable
data class BillBody(
    val type: String,
    val name: String,
    val amountPaise: Long,
    val dueDate: String,
    val assignedTo: String?,
    val frequency: String,
    val everyDays: Int,
    val notes: String,
    val payTo: String,
    val requestId: String? = null,
)

@Serializable
data class PayBody(
    val requestId: String,
    val paidBy: String,
    val paidOn: String,
    val splitBetween: List<String>,
    val method: String,
    /** A JPEG photo, base64. */
    val receipt: String? = null,
)

@Serializable
data class UndoBody(val confirm: Boolean)

@Serializable
data class ReceiptDto(val image: String)

interface BillsApi {
    @GET("receipts/{id}")
    suspend fun receipt(@Path("id") paymentId: String): ReceiptDto

    @GET("bills")
    suspend fun list(): BillList

    @GET("bills/{id}")
    suspend fun detail(@Path("id") id: String): BillDetail

    @POST("bills")
    suspend fun create(@Body body: BillBody): Bill

    @PUT("bills/{id}")
    suspend fun update(@Path("id") id: String, @Body body: BillBody): Bill

    @DELETE("bills/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("bills/{id}/pay")
    suspend fun pay(@Path("id") id: String, @Body body: PayBody): Response<Unit>

    @POST("bills/{id}/undo-payment")
    suspend fun undoPayment(@Path("id") id: String, @Body body: UndoBody): Response<Unit>
}

interface BillsRepository {
    suspend fun list(): ApiResult<BillList>

    /** The photo as base64. */
    suspend fun receipt(paymentId: String): ApiResult<String>
    suspend fun detail(id: String): ApiResult<BillDetail>

    /** Adds a bill when [id] is null, otherwise changes it. */
    suspend fun save(id: String?, body: BillBody): ApiResult<Unit>
    suspend fun delete(id: String): ApiResult<Unit>
    suspend fun pay(id: String, body: PayBody): ApiResult<Unit>
    suspend fun undoPayment(id: String, confirm: Boolean): ApiResult<Unit>
}

class RemoteBillsRepository @Inject constructor(private val api: BillsApi) : BillsRepository {
    override suspend fun list() = apiCall { api.list() }
    override suspend fun receipt(paymentId: String) = apiCall { api.receipt(paymentId).image }
    override suspend fun detail(id: String) = apiCall { api.detail(id) }

    override suspend fun save(id: String?, body: BillBody): ApiResult<Unit> = apiCall {
        if (id == null) api.create(body) else api.update(id, body)
        Unit
    }

    override suspend fun delete(id: String) = apiCall { api.delete(id).orThrow() }

    override suspend fun pay(id: String, body: PayBody) = apiCall { api.pay(id, body).orThrow() }

    override suspend fun undoPayment(id: String, confirm: Boolean) =
        apiCall { api.undoPayment(id, UndoBody(confirm)).orThrow() }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BillsModule {
    @Binds
    abstract fun billsRepository(impl: RemoteBillsRepository): BillsRepository

    companion object {
        @Provides
        fun billsApi(retrofit: Retrofit): BillsApi = retrofit.create(BillsApi::class.java)
    }
}
