package ru.xrfoxyxr.journal_mobile.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import ru.xrfoxyxr.journal_mobile.models.LoginRequest
import ru.xrfoxyxr.journal_mobile.models.LoginResponse
import ru.xrfoxyxr.journal_mobile.models.LogoutResponse

interface JournalApi {

    // Авторизация по коду доступа
    @POST("journal/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<LoginResponse>

    // Завершение текущего сеанса
    @POST("journal/auth/logout")
    suspend fun logout(
        @Header("Authorization") authorization: String
    ): Response<LogoutResponse>
}