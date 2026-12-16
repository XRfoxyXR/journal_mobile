package ru.xrfoxyxr.journal_mobile.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import retrofit2.Response
import ru.xrfoxyxr.journal_mobile.models.AuthUser
import ru.xrfoxyxr.journal_mobile.models.LoginRequest
import ru.xrfoxyxr.journal_mobile.storage.TokenStorage
import java.io.IOException
import java.util.Locale

// ==================================================
// Результаты авторизации
// ==================================================

sealed interface LoginResult {

    data class Success(
        val user: AuthUser
    ) : LoginResult

    data class Error(
        val message: String,
        val retryAfterSeconds: Long? = null
    ) : LoginResult
}

// ==================================================
// Результаты восстановления сеанса
// ==================================================

sealed interface RestoreSessionResult {

    data class Success(
        val user: AuthUser
    ) : RestoreSessionResult

    data class NoSession(
        val message: String? = null
    ) : RestoreSessionResult

    data class Error(
        val message: String,
        val canResetSession: Boolean = true,
        val retryAfterSeconds: Long? = null
    ) : RestoreSessionResult
}

// ==================================================
// Результаты завершения сеанса
// ==================================================

sealed interface LogoutResult {

    data object Success : LogoutResult

    data object LocalOnly : LogoutResult

    data class Error(
        val message: String
    ) : LogoutResult
}

// ==================================================
// Репозиторий авторизации
// ==================================================

class AuthRepository(
    private val tokenStorage: TokenStorage,
    private val api: JournalApi =
        ApiClient.retrofit.create(JournalApi::class.java)
) {

    companion object {

        private val accessCodePattern =
            Regex("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{12}$")

        private val tokenPattern =
            Regex("^[A-Za-z0-9_-]{1,4096}$")

        private const val LOGOUT_TIMEOUT = 10_000L
    }

    // Защита от параллельных операций с сеансом
    private val authMutex = Mutex()

    // ==================================================
    // Авторизация по коду доступа
    // ==================================================

    suspend fun login(code: String): LoginResult =
        authMutex.withLock {

            val normalizedCode = code
                .trim()
                .uppercase(Locale.ROOT)

            // Проверка формата кода доступа
            if (!accessCodePattern.matches(normalizedCode)) {
                return@withLock LoginResult.Error(
                    "Неверный формат кода доступа"
                )
            }

            // Предотвращение перезаписи существующего сеанса
            try {
                if (tokenStorage.getToken() != null) {
                    return@withLock LoginResult.Error(
                        "Активный сеанс уже сохранён"
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                return@withLock LoginResult.Error(
                    "Не удалось прочитать локальный сеанс"
                )
            }

            // Отправка запроса авторизации
            val response = try {

                api.login(
                    LoginRequest(code = normalizedCode)
                )

            } catch (error: CancellationException) {
                throw error
            } catch (error: SerializationException) {
                return@withLock LoginResult.Error(
                    "Некорректный ответ сервера"
                )
            } catch (error: IOException) {
                return@withLock LoginResult.Error(
                    "Не удалось подключиться к серверу"
                )
            } catch (error: Exception) {
                return@withLock LoginResult.Error(
                    "Не удалось выполнить авторизацию"
                )
            }

            // Обработка HTTP-ошибок
            if (!response.isSuccessful) {

                response.errorBody()?.close()

                val message = when (response.code()) {
                    400 -> "Некорректный запрос"
                    401 -> "Неверный код доступа"
                    403 -> "Доступ запрещён"
                    422 -> "Некорректные данные авторизации"
                    429 -> "Слишком много попыток входа"
                    in 500..599 -> "Сервер временно недоступен"
                    else -> "Не удалось выполнить авторизацию"
                }

                return@withLock LoginResult.Error(
                    message = message,
                    retryAfterSeconds = getRetryAfter(response)
                )
            }

            val body = response.body()
                ?: return@withLock LoginResult.Error(
                    "Сервер вернул пустой ответ"
                )

            // Проверка полученного токена
            if (!tokenPattern.matches(body.token)) {
                return@withLock LoginResult.Error(
                    "Сервер вернул некорректный токен"
                )
            }

            // Проверка типа токена
            if (!body.tokenType.equals("bearer", ignoreCase = true)) {

                withContext(NonCancellable) {
                    revokeSession(body.token)
                }

                return@withLock LoginResult.Error(
                    "Неподдерживаемый тип токена"
                )
            }

            // Проверка поддерживаемых ролей
            if (!isSupportedUser(body.user)) {

                withContext(NonCancellable) {
                    revokeSession(body.token)
                }

                return@withLock LoginResult.Error(
                    "Этот аккаунт не поддерживается приложением"
                )
            }

            // Безопасное сохранение токена
            try {

                tokenStorage.saveToken(body.token)

                // Проверка успешности сохранения
                check(tokenStorage.getToken() == body.token)

            } catch (error: CancellationException) {

                discardSession(body.token)

                throw error

            } catch (error: Exception) {

                val cleanupResult = discardSession(body.token)

                val message = when (cleanupResult) {

                    is LogoutResult.Error ->
                        "Ошибка очистки локального сеанса"

                    LogoutResult.LocalOnly ->
                        "Не удалось сохранить токен и закрыть сеанс на сервере"

                    LogoutResult.Success ->
                        "Не удалось сохранить сеанс"
                }

                return@withLock LoginResult.Error(message)
            }

            LoginResult.Success(
                user = body.user
            )
        }

    // ==================================================
    // Восстановление сохранённого сеанса
    // ==================================================

    suspend fun restoreSession(): RestoreSessionResult =
        authMutex.withLock {

            // Получение сохранённого токена
            val token = try {

                tokenStorage.getToken()

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                // Не удаляем токен автоматически:
                // ошибка хранилища может быть временной
                return@withLock RestoreSessionResult.Error(
                    "Не удалось прочитать локальный сеанс"
                )
            }

            // Отсутствие сохранённого сеанса
            if (token == null) {
                return@withLock RestoreSessionResult.NoSession()
            }

            // Проверка действительности сеанса на сервере
            val response = try {

                api.getMe(
                    authorization = "Bearer $token"
                )

            } catch (error: CancellationException) {
                throw error
            } catch (error: SerializationException) {
                return@withLock RestoreSessionResult.Error(
                    "Некорректный ответ сервера"
                )
            } catch (error: IOException) {
                return@withLock RestoreSessionResult.Error(
                    "Не удалось подключиться к серверу"
                )
            } catch (error: Exception) {
                return@withLock RestoreSessionResult.Error(
                    "Не удалось проверить сохранённый сеанс"
                )
            }

            // Обработка ошибок проверки сеанса
            if (!response.isSuccessful) {

                response.errorBody()?.close()

                when (response.code()) {

                    // Сервер отклонил токен
                    401 -> {

                        val cleared = withContext(NonCancellable) {
                            clearLocalSession()
                        }

                        if (!cleared) {
                            return@withLock RestoreSessionResult.Error(
                                "Не удалось удалить недействительный сеанс"
                            )
                        }

                        return@withLock RestoreSessionResult.NoSession(
                            message = "Войдите в аккаунт повторно"
                        )
                    }

                    // Доступ запрещён
                    403 -> {
                        return@withLock RestoreSessionResult.Error(
                            "Доступ к аккаунту запрещён"
                        )
                    }

                    // Ограничение количества запросов
                    429 -> {
                        return@withLock RestoreSessionResult.Error(
                            message = "Слишком много запросов",
                            retryAfterSeconds = getRetryAfter(response)
                        )
                    }

                    // Ошибка сервера
                    in 500..599 -> {
                        return@withLock RestoreSessionResult.Error(
                            "Сервер временно недоступен"
                        )
                    }

                    else -> {
                        return@withLock RestoreSessionResult.Error(
                            "Не удалось проверить сеанс"
                        )
                    }
                }
            }

            // Получение актуальной информации об аккаунте
            val user = response.body()
                ?: return@withLock RestoreSessionResult.Error(
                    "Сервер вернул пустой ответ"
                )

            // Повторная проверка ролей
            if (!isSupportedUser(user)) {

                val cleanupResult = discardSession(token)

                return@withLock when (cleanupResult) {

                    is LogoutResult.Error ->
                        RestoreSessionResult.Error(
                            cleanupResult.message
                        )

                    LogoutResult.LocalOnly ->
                        RestoreSessionResult.NoSession(
                            "Аккаунт не поддерживается. " +
                                    "Серверный сеанс не удалось завершить"
                        )

                    LogoutResult.Success ->
                        RestoreSessionResult.NoSession(
                            "Этот аккаунт больше не поддерживается приложением"
                        )
                }
            }

            // Сеанс подтверждён сервером
            RestoreSessionResult.Success(
                user = user
            )
        }

    // ==================================================
    // Выход из аккаунта
    // ==================================================

    suspend fun logout(): LogoutResult =
        authMutex.withLock {

            var storageReadFailed = false

            val token = try {

                tokenStorage.getToken()

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                storageReadFailed = true

                null
            }

            discardSession(
                token = token,
                storageReadFailed = storageReadFailed
            )
        }

    // ==================================================
    // Проверка поддерживаемых ролей
    // ==================================================

    private fun isSupportedUser(
        user: AuthUser
    ): Boolean {

        val roles = user.roles.toSet()

        return roles == setOf("group") ||
                roles == setOf("assistant")
    }

    // ==================================================
    // Получение времени ожидания повторного запроса
    // ==================================================

    private fun getRetryAfter(
        response: Response<*>
    ): Long? {

        if (response.code() != 429) {
            return null
        }

        return response.headers()["Retry-After"]
            ?.toLongOrNull()
            ?.takeIf { it > 0 }
    }

    // ==================================================
    // Очистка локального и серверного сеансов
    // ==================================================

    private suspend fun discardSession(
        token: String?,
        storageReadFailed: Boolean = false
    ): LogoutResult =
        withContext(NonCancellable) {

            // Сначала блокируем дальнейшее использование
            // сохранённого токена на устройстве
            val localCleared = clearLocalSession()

            // Затем пытаемся завершить сеанс на сервере
            val serverRevoked = if (token != null) {
                revokeSession(token)
            } else {
                !storageReadFailed
            }

            when {

                !localCleared ->
                    LogoutResult.Error(
                        "Не удалось удалить локальный сеанс"
                    )

                !serverRevoked ->
                    LogoutResult.LocalOnly

                else ->
                    LogoutResult.Success
            }
        }

    // ==================================================
    // Завершение серверного сеанса
    // ==================================================

    private suspend fun revokeSession(
        token: String
    ): Boolean {

        return withTimeoutOrNull(LOGOUT_TIMEOUT) {

            try {

                val response = api.logout(
                    authorization = "Bearer $token"
                )

                response.errorBody()?.close()

                response.isSuccessful

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                false
            }

        } ?: false
    }

    // ==================================================
    // Очистка локального хранилища
    // ==================================================

    private suspend fun clearLocalSession(): Boolean {

        return try {

            tokenStorage.clearToken()

            // Проверка успешности удаления
            tokenStorage.getToken() == null

        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            false
        }
    }
}