package ru.xrfoxyxr.journal_mobile.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import ru.xrfoxyxr.journal_mobile.models.AuthUser
import ru.xrfoxyxr.journal_mobile.models.LoginRequest
import ru.xrfoxyxr.journal_mobile.models.LoginResponse
import ru.xrfoxyxr.journal_mobile.models.LogoutResponse
import ru.xrfoxyxr.journal_mobile.models.Journal
import ru.xrfoxyxr.journal_mobile.models.JournalsResponse
import ru.xrfoxyxr.journal_mobile.models.GradesResponse
import ru.xrfoxyxr.journal_mobile.models.SaveGradesRequest
import ru.xrfoxyxr.journal_mobile.models.SaveGradesResponse


interface JournalApi {

    // Авторизация и управление пользовательским сеансом

    @POST("journal/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<LoginResponse>

    @GET("journal/users/me")
    suspend fun getMe(
        @Header("Authorization") authorization: String
    ): Response<AuthUser>

    @POST("journal/auth/logout")
    suspend fun logout(
        @Header("Authorization") authorization: String
    ): Response<LogoutResponse>


    // Получение учебных журналов с поддержкой
    // поиска, фильтрации и постраничной загрузки

    @GET("journal/journals/my")
    suspend fun getMyJournals(
        @Header("Authorization") authorization: String,

        @Query("q")
        query: String? = null,

        @Query("group_id")
        groupId: Long? = null,

        @Query("subject_id")
        subjectId: Long? = null,

        @Query("years_id")
        yearsId: Long? = null,

        @Query("course_number")
        courseNumber: String? = null,

        @Query("semester")
        semester: String? = null,

        @Query("is_active")
        isActive: Boolean? = null,

        @Query("limit")
        limit: Int = 20,

        @Query("offset")
        offset: Int = 0

    ): Response<JournalsResponse>

    @GET("journal/journals/{journal_id}")
    suspend fun getJournal(
        @Header("Authorization") authorization: String,

        @Path("journal_id")
        journalId: Long

    ): Response<Journal>


    // Получение успеваемости студентов, учебных тем,
    // статистики и полномочий пользователя

    @GET("journal/grades/{journal_id}")
    suspend fun getGrades(
        @Header("Authorization") authorization: String,

        @Path("journal_id")
        journalId: Long

    ): Response<GradesResponse>


    // Выставление и изменение оценок студентов
    // с поддержкой пакетного сохранения

    @PUT("journal/grades/{journal_id}")
    suspend fun saveGrades(
        @Header("Authorization") authorization: String,

        @Path("journal_id")
        journalId: Long,

        @Body
        request: SaveGradesRequest

    ): Response<SaveGradesResponse>
}