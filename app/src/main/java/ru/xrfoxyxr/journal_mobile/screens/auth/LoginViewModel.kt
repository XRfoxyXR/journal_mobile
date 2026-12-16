package ru.xrfoxyxr.journal_mobile.screens.auth

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.xrfoxyxr.journal_mobile.api.AuthRepository
import ru.xrfoxyxr.journal_mobile.api.LoginResult
import ru.xrfoxyxr.journal_mobile.api.LogoutResult
import ru.xrfoxyxr.journal_mobile.api.RestoreSessionResult
import ru.xrfoxyxr.journal_mobile.models.AuthUser


// Состояния авторизации и управления сеансом приложения

sealed interface AuthUiState {

    data object Restoring : AuthUiState

    data class SignedOut(
        val isLoading: Boolean = false,
        val message: String? = null,
        val retryAfterSeconds: Long = 0
    ) : AuthUiState

    data class SignedIn(
        val user: AuthUser
    ) : AuthUiState

    data class RestoreError(
        val message: String,
        val canResetSession: Boolean = true,
        val retryAfterSeconds: Long = 0
    ) : AuthUiState

    data object SigningOut : AuthUiState

    data class LogoutError(
        val message: String
    ) : AuthUiState
}


class LoginViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow<AuthUiState>(AuthUiState.Restoring)

    val uiState = _uiState.asStateFlow()

    private var operationJob: Job? = null
    private var cooldownJob: Job? = null

    init {
        restoreSession()
    }


    // Восстановление сохранённого сеанса и получение
    // актуальной информации об аккаунте

    private fun restoreSession() {

        if (operationJob?.isActive == true) return

        stopCooldown()

        _uiState.value = AuthUiState.Restoring

        operationJob = viewModelScope.launch {

            try {

                when (
                    val result = authRepository.restoreSession()
                ) {

                    is RestoreSessionResult.Success -> {
                        _uiState.value = AuthUiState.SignedIn(
                            user = result.user
                        )
                    }

                    is RestoreSessionResult.NoSession -> {
                        _uiState.value = AuthUiState.SignedOut(
                            message = result.message
                        )
                    }

                    is RestoreSessionResult.Error -> {
                        _uiState.value = AuthUiState.RestoreError(
                            message = result.message,
                            canResetSession = result.canResetSession,
                            retryAfterSeconds =
                                result.retryAfterSeconds ?: 0
                        )

                        startCooldown(result.retryAfterSeconds)
                    }
                }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = AuthUiState.RestoreError(
                    message = "Не удалось восстановить сеанс"
                )
            }
        }
    }


    // Повторная проверка сеанса после ошибки восстановления

    fun retryRestore() {

        val state = _uiState.value

        if (
            state is AuthUiState.RestoreError &&
            state.retryAfterSeconds == 0L
        ) {
            restoreSession()
        }
    }


    // Авторизация по коду доступа с контролем состояния
    // интерфейса и ограничением повторных запросов

    fun login(code: String) {

        val state = _uiState.value

        if (
            state !is AuthUiState.SignedOut ||
            state.isLoading ||
            state.retryAfterSeconds > 0 ||
            operationJob?.isActive == true
        ) {
            return
        }

        stopCooldown()

        _uiState.value = AuthUiState.SignedOut(
            isLoading = true
        )

        operationJob = viewModelScope.launch {

            try {

                when (
                    val result = authRepository.login(code)
                ) {

                    is LoginResult.Success -> {
                        _uiState.value = AuthUiState.SignedIn(
                            user = result.user
                        )
                    }

                    is LoginResult.Error -> {
                        _uiState.value = AuthUiState.SignedOut(
                            message = result.message,
                            retryAfterSeconds =
                                result.retryAfterSeconds ?: 0
                        )

                        startCooldown(result.retryAfterSeconds)
                    }
                }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = AuthUiState.RestoreError(
                    message = "Не удалось завершить авторизацию"
                )
            }
        }
    }


    // Завершение текущего сеанса или сброс локальной
    // авторизации при невозможности её восстановления

    fun logout() {

        if (operationJob?.isActive == true) return

        val state = _uiState.value

        val canLogout = when (state) {

            is AuthUiState.SignedIn -> true

            is AuthUiState.RestoreError ->
                state.canResetSession

            is AuthUiState.LogoutError -> true

            else -> false
        }

        if (!canLogout) return

        stopCooldown()

        _uiState.value = AuthUiState.SigningOut

        operationJob = viewModelScope.launch {

            try {

                when (
                    val result = authRepository.logout()
                ) {

                    LogoutResult.Success -> {
                        _uiState.value = AuthUiState.SignedOut()
                    }

                    LogoutResult.LocalOnly -> {
                        _uiState.value = AuthUiState.SignedOut(
                            message = "Выход выполнен на устройстве. " +
                                    "Серверный сеанс не удалось завершить."
                        )
                    }

                    is LogoutResult.Error -> {
                        _uiState.value = AuthUiState.LogoutError(
                            message = result.message
                        )
                    }
                }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = AuthUiState.LogoutError(
                    message = "Не удалось завершить сеанс"
                )
            }
        }
    }


    // Управление сообщениями интерфейса

    fun clearMessage() {

        val state = _uiState.value

        if (state is AuthUiState.SignedOut) {
            _uiState.value = state.copy(
                message = null
            )
        }
    }


    // Управление временем ожидания повторного запроса
    // на основании заголовка Retry-After центрального API

    private fun startCooldown(seconds: Long?) {

        stopCooldown()

        if (seconds == null || seconds <= 0) return

        val startedAt = SystemClock.elapsedRealtime()

        cooldownJob = viewModelScope.launch {

            while (true) {

                val elapsedSeconds =
                    (SystemClock.elapsedRealtime() - startedAt) / 1000

                val remaining =
                    (seconds - elapsedSeconds).coerceAtLeast(0)

                when (val state = _uiState.value) {

                    is AuthUiState.SignedOut -> {
                        _uiState.value = state.copy(
                            retryAfterSeconds = remaining
                        )
                    }

                    is AuthUiState.RestoreError -> {
                        _uiState.value = state.copy(
                            retryAfterSeconds = remaining
                        )
                    }

                    else -> break
                }

                if (remaining == 0L) break

                delay(1000)
            }
        }
    }

    private fun stopCooldown() {

        cooldownJob?.cancel()
        cooldownJob = null
    }
}