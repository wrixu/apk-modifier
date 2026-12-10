package com.apkmodifier.app.data.remote

import com.apkmodifier.app.engine.model.ModificationMetadata
import com.apkmodifier.app.engine.model.ModificationRecipe
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface CatalogApiService {

    @GET("api/v1/catalog")
    suspend fun getCatalog(
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("packageName") packageName: String? = null,
        @Query("featured") featured: Boolean? = null
    ): ApiEnvelope<CatalogResponseDto>

    @GET("api/v1/modifications/{id}")
    suspend fun getModificationDetails(
        @Path("id") id: String
    ): ApiEnvelope<ModificationMetadata>

    @GET("api/v1/modifications/{id}/recipe")
    suspend fun getModificationRecipe(
        @Path("id") id: String
    ): ApiEnvelope<ModificationRecipe>

    @POST("api/v1/compatibility")
    suspend fun checkCompatibility(
        @Body request: CompatibilityCheckRequestDto
    ): ApiEnvelope<CompatibilityCheckResponseDto>

    @GET("api/v1/updates")
    suspend fun checkUpdates(
        @Query("appVersionCode") appVersionCode: Int,
        @Query("catalogVersion") catalogVersion: String
    ): ApiEnvelope<UpdatesResponseDto>
}
