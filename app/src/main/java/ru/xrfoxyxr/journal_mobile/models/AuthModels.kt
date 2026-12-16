package ru.xrfoxyxr.journal_mobile.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Запрос авторизации
@Serializable
data class LoginRequest(
    val code: String
)

// Ответ сервера при успешной авторизации
@Serializable
data class LoginResponse(
    val token: String,

    @SerialName("token_type")
    val tokenType: String,

    val user: AuthUser
)

// Информация об авторизованном пользователе
@Serializable
data class AuthUser(
    val id: Long,
    val name: String,
    val roles: List<String>
)

// Ответ сервера при выходе из аккаунта
@Serializable
data class LogoutResponse(
    val message: String
)

// Сообщение об ошибке API
@Serializable
data class ApiErrorResponse(
    val detail: String
)