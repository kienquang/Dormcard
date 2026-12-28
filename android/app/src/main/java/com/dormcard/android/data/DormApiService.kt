package com.dormcard.android.data

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Khớp 100% Dormcard/docs/contracts/openapi.yaml (các endpoint `/api/`).
 */
interface DormApiService {
    // --- Auth ---
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("auth/refresh")
    fun refreshSync(@Body request: RefreshRequest): Call<AuthResponse>

    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshRequest): Response<Unit>

    @GET("auth/me")
    suspend fun currentUser(): UserDto

    @POST("auth/password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<Unit>

    // --- Student Me (/api/me/*) ---
    @GET("me/profile")
    suspend fun getMyProfile(): StudentDto

    @GET("me/photo")
    suspend fun getMyPhoto(): Response<ResponseBody>

    @GET("me/cards")
    suspend fun getMyCards(): List<CardViewDto>

    @GET("me/transactions")
    suspend fun getMyTransactions(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): PageResultDto<TransactionDto>

    @GET("me/access-logs")
    suspend fun getMyAccessLogs(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): PageResultDto<AccessEventDto>

    @GET("me/invoices")
    suspend fun getMyInvoices(): List<InvoiceDto>

    @POST("me/cards/{cardId}/report-lost")
    suspend fun reportCardLost(@Path("cardId") cardId: String): Response<Unit>

    // --- Student Self-Service (/api/me/requests & /api/me/topup-orders) ---
    @GET("me/requests")
    suspend fun getMyRequests(): List<SupportRequestDto>

    @POST("me/requests")
    suspend fun createSupportRequest(@Body body: CreateSupportRequestBody): CreatedIdResponse

    @GET("me/topup-orders")
    suspend fun getMyTopupOrders(): List<TopupOrderDto>

    @POST("me/topup-orders")
    suspend fun createTopupOrder(@Body body: CreateTopupOrderBody): CreatedIdResponse

    @POST("me/topup-orders/{id}/cancel")
    suspend fun cancelTopupOrder(@Path("id") id: Long): Response<Unit>
}
