package ru.xrfoxyxr.journal_mobile.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage


// Состояние настроек и персонализации аккаунта

data class SettingsUiState(
    val selectedStudentId: Long? = null,

    val isLoading: Boolean = true,
    val isResetting: Boolean = false,

    val loadError: String? = null,
    val resetError: String? = null
) {

    val hasSelectedStudent: Boolean
        get() = selectedStudentId != null
}


class SettingsViewModel(
    private val userId: Long,
    private val preferencesStorage: PreferencesStorage
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(SettingsUiState())

    val uiState = _uiState.asStateFlow()

    private var preferencesJob: Job? = null
    private var resetJob: Job? = null

    init {
        observePreferences()
    }


    // Загрузка и наблюдение за настройками аккаунта

    private fun observePreferences() {

        if (preferencesJob?.isActive == true) return

        _uiState.value = _uiState.value.copy(
            isLoading = true,
            loadError = null
        )

        preferencesJob = viewModelScope.launch {

            try {

                preferencesStorage
                    .observeSelectedStudent(userId)
                    .collect { studentId ->

                        _uiState.value = _uiState.value.copy(
                            selectedStudentId = studentId,
                            isLoading = false,
                            loadError = null
                        )
                    }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    loadError =
                        "Не удалось загрузить настройки"
                )
            }
        }
    }


    // Повторная загрузка настроек после ошибки

    fun retry() {

        if (
            _uiState.value.isLoading ||
            _uiState.value.isResetting
        ) {
            return
        }

        observePreferences()
    }


    // Сброс выбранного профиля студента

    fun resetPersonalization() {

        val state = _uiState.value

        if (
            state.isLoading ||
            state.isResetting ||
            state.loadError != null ||
            !state.hasSelectedStudent ||
            resetJob?.isActive == true
        ) {
            return
        }

        _uiState.value = state.copy(
            isResetting = true,
            resetError = null
        )

        resetJob = viewModelScope.launch {

            try {

                preferencesStorage.clearSelectedStudent(
                    userId = userId
                )

                _uiState.value = _uiState.value.copy(
                    selectedStudentId = null,
                    isResetting = false,
                    resetError = null
                )

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                _uiState.value = _uiState.value.copy(
                    isResetting = false,
                    resetError =
                        "Не удалось сбросить персонализацию"
                )
            }
        }
    }


    // Очистка сообщений об ошибках изменения настроек

    fun clearResetError() {

        _uiState.value = _uiState.value.copy(
            resetError = null
        )
    }
}