package com.homemate.app.feature.groceries.data

import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import com.homemate.app.core.network.orThrow
import com.homemate.app.feature.bills.data.Person
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import javax.inject.Inject

/** Quantities are whole thousandths of the unit: 1.5 kg is 1500. */
@Serializable
data class GroceryItem(
    val id: String,
    val name: String,
    val category: String,
    val quantity: Long,
    val unit: String,
    val minimum: Long,
    val pricePaise: Long,
    val brand: String,
    val notes: String,
    val status: String,
    /** Set while the item is on the shopping list. */
    val listId: String?,
    val listQuantity: Long,
    val addedBy: Person?,
    val addedOn: String,
    val canEdit: Boolean,
)

@Serializable
data class GroceryCounts(val total: Int, val low: Int, val out: Int, val shopping: Int)

@Serializable
data class GroceryList(val counts: GroceryCounts, val items: List<GroceryItem>)

@Serializable
data class Purchase(
    val id: String,
    val itemId: String,
    val name: String,
    val unit: String,
    val quantity: Long,
    val pricePaise: Long,
    val date: String,
    val boughtBy: Person?,
    val recordedBy: Person?,
)

@Serializable
data class PurchaseList(val purchases: List<Purchase>)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ItemBody(
    val name: String,
    val category: String,
    val quantity: Long,
    val unit: String,
    val minimum: Long,
    val pricePaise: Long,
    val brand: String,
    val notes: String,
    /** Only used when adding. */
    @EncodeDefault(EncodeDefault.Mode.NEVER) val requestId: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val listQuantity: Long = 0,
)

@Serializable
data class AdjustBody(val change: Long)

@Serializable
data class ListBody(val quantity: Long)

@Serializable
data class PurchaseBody(
    val requestId: String,
    val listId: String,
    val quantity: Long,
    val pricePaise: Long,
    val boughtBy: String,
    val date: String,
)

@Serializable
data class AddedCount(val added: Int)

interface GroceryApi {
    @GET("groceries")
    suspend fun list(): GroceryList

    @POST("groceries")
    suspend fun create(@Body body: ItemBody): GroceryItem

    @PUT("groceries/{id}")
    suspend fun update(@Path("id") id: String, @Body body: ItemBody): GroceryItem

    @DELETE("groceries/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("groceries/{id}/adjust")
    suspend fun adjust(@Path("id") id: String, @Body body: AdjustBody): GroceryItem

    @PUT("groceries/{id}/list")
    suspend fun addToList(@Path("id") id: String, @Body body: ListBody): GroceryItem

    @DELETE("groceries/{id}/list")
    suspend fun removeFromList(@Path("id") id: String): Response<Unit>

    @POST("shopping-list/add-low")
    suspend fun addLow(): AddedCount

    @POST("groceries/{id}/purchase")
    suspend fun purchase(@Path("id") id: String, @Body body: PurchaseBody): Response<Unit>

    @GET("purchases")
    suspend fun history(@Query("itemId") itemId: String?): PurchaseList
}

interface GroceryRepository {
    suspend fun list(): ApiResult<GroceryList>

    /** Adds an item when [id] is null, otherwise changes it. */
    suspend fun save(id: String?, body: ItemBody): ApiResult<Unit>
    suspend fun delete(id: String): ApiResult<Unit>
    suspend fun adjust(id: String, change: Long): ApiResult<Unit>
    suspend fun addToList(id: String, quantity: Long): ApiResult<Unit>
    suspend fun removeFromList(id: String): ApiResult<Unit>
    suspend fun addLow(): ApiResult<Int>
    suspend fun purchase(id: String, body: PurchaseBody): ApiResult<Unit>
    suspend fun history(itemId: String? = null): ApiResult<List<Purchase>>
}

class RemoteGroceryRepository @Inject constructor(
    private val api: GroceryApi,
) : GroceryRepository {
    override suspend fun list() = apiCall { api.list() }

    override suspend fun save(id: String?, body: ItemBody): ApiResult<Unit> = apiCall {
        if (id == null) api.create(body) else api.update(id, body)
        Unit
    }

    override suspend fun delete(id: String) = apiCall { api.delete(id).orThrow() }

    override suspend fun adjust(id: String, change: Long): ApiResult<Unit> = apiCall {
        api.adjust(id, AdjustBody(change))
        Unit
    }

    override suspend fun addToList(id: String, quantity: Long): ApiResult<Unit> = apiCall {
        api.addToList(id, ListBody(quantity))
        Unit
    }

    override suspend fun removeFromList(id: String) =
        apiCall { api.removeFromList(id).orThrow() }

    override suspend fun addLow() = apiCall { api.addLow().added }

    override suspend fun purchase(id: String, body: PurchaseBody) =
        apiCall { api.purchase(id, body).orThrow() }

    override suspend fun history(itemId: String?) = apiCall { api.history(itemId).purchases }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class GroceryModule {
    @Binds
    abstract fun groceryRepository(impl: RemoteGroceryRepository): GroceryRepository

    companion object {
        @Provides
        fun groceryApi(retrofit: Retrofit): GroceryApi = retrofit.create(GroceryApi::class.java)
    }
}
