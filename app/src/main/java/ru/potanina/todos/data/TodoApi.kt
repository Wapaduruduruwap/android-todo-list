package ru.potanina.todos.data

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

internal data class StorageObject(
    val id: String,
    val payload: JsonElement?,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("changed_at") val changedAt: Long,
    @SerializedName("last_updated_by") val lastUpdatedBy: String
)

internal data class ObjectsResponse(val objects: List<StorageObject>?, val revision: Long?)

internal data class ObjectResponse(
    @SerializedName("object") val item: StorageObject?,
    val revision: Long?
)

internal interface TodoApi {
    @GET("objects")
    suspend fun getAll(): ObjectsResponse

    @POST("objects")
    suspend fun create(
        @Header("X-Last-Known-Revision") revision: Long,
        @Body item: StorageObject
    ): ObjectResponse

    @PUT("objects/{id}")
    suspend fun update(
        @Path("id") id: String,
        @Header("X-Last-Known-Revision") revision: Long,
        @Body item: StorageObject
    ): ObjectResponse

    @DELETE("objects/{id}")
    suspend fun delete(
        @Path("id") id: String,
        @Header("X-Last-Known-Revision") revision: Long
    ): ObjectResponse
}
