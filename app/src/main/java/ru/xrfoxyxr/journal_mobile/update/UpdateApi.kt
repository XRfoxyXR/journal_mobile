package ru.xrfoxyxr.journal_mobile.update

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import java.util.concurrent.TimeUnit

interface UpdateApi {

    // Получение информации об актуальной версии
    @Headers(
        "Cache-Control: no-cache",
        "Accept: application/json"
    )
    @GET("journal/android/version.json")
    suspend fun getVersion(): Response<UpdateInfo>

}

object UpdateApiClient {

    // Адрес сервера обновлений
    private const val BASE_URL = "https://files.xrfoxyxr.ru/"

    // Настройки обработки JSON
    private val json = Json {
        ignoreUnknownKeys = true
    }

    // Отдельный HTTP-клиент для проверки обновлений
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // Экземпляр Retrofit
    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(httpClient)
        .addConverterFactory(
            json.asConverterFactory(
                "application/json".toMediaType()
            )
        )
        .build()

    // API обновлений
    val api: UpdateApi = retrofit.create(UpdateApi::class.java)

}