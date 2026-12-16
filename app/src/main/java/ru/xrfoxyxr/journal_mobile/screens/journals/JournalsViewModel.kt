package ru.xrfoxyxr.journal_mobile.screens.journals

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.xrfoxyxr.journal_mobile.api.JournalRepository
import ru.xrfoxyxr.journal_mobile.api.JournalResult
import ru.xrfoxyxr.journal_mobile.models.Journal


// Параметры поиска и фильтрации учебных журналов

data class JournalFilters(
    val query: String = "",
    val groupId: Long? = null,
    val subjectId: Long? = null,
    val yearsId: Long? = null,
    val courseNumber: String? = null,
    val semester: String? = null,
    val isActive: Boolean? = null
)


// Состояние пользовательского сеанса

enum class JournalSessionIssue {
    UNAUTHORIZED,
    SESSION_CHANGED
}


// Состояние интерфейса списка журналов

data class JournalsUiState(
    val journals: List<Journal> = emptyList(),
    val filters: JournalFilters = JournalFilters(),
    val total: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val retryAfterSeconds: Long = 0,
    val sessionIssue: JournalSessionIssue? = null
)


class JournalsViewModel(
    private val repository: JournalRepository
) : ViewModel() {

    companion object {
        private const val PAGE_SIZE = 20
    }

    private val _uiState =
        MutableStateFlow(JournalsUiState())

    val uiState = _uiState.asStateFlow()

    private var requestJob: Job? = null
    private var cooldownJob: Job? = null

    private var requestGeneration = 0L
    private var nextOffset = 0
    private var failedLoadMore = false

    init {
        refresh()
    }


    // Управление поиском, фильтрацией и обновлением списка

    fun search(query: String) {
        applyFilters(
            _uiState.value.filters.copy(
                query = query.trim()
            )
        )
    }

    fun applyFilters(filters: JournalFilters) {

        if (!canRequest()) return

        if (_uiState.value.filters == filters) return

        _uiState.value = _uiState.value.copy(
            filters = filters
        )

        refresh()
    }

    fun resetFilters() {
        applyFilters(JournalFilters())
    }

    fun refresh() {

        if (!canRequest()) return

        loadJournals(append = false)
    }

    fun loadMore() {

        val state = _uiState.value

        if (
            !canRequest() ||
            state.isLoading ||
            state.isLoadingMore ||
            !state.hasMore ||
            requestJob?.isActive == true
        ) {
            return
        }

        loadJournals(append = true)
    }

    fun retry() {

        if (
            !canRequest() ||
            requestJob?.isActive == true
        ) {
            return
        }

        if (failedLoadMore) {
            loadMore()
        } else {
            refresh()
        }
    }


    // Загрузка страниц и защита от устаревших ответов
    // при изменении параметров запроса

    private fun loadJournals(append: Boolean) {

        requestJob?.cancel()

        val generation = ++requestGeneration

        val filters = _uiState.value.filters

        if (!append) {

            nextOffset = 0

            _uiState.value = JournalsUiState(
                filters = filters,
                isLoading = true
            )

        } else {

            _uiState.value = _uiState.value.copy(
                isLoadingMore = true,
                errorMessage = null
            )
        }

        val offset = nextOffset

        requestJob = viewModelScope.launch {

            val result = repository.getMyJournals(
                query = filters.query,
                groupId = filters.groupId,
                subjectId = filters.subjectId,
                yearsId = filters.yearsId,
                courseNumber = filters.courseNumber,
                semester = filters.semester,
                isActive = filters.isActive,
                limit = PAGE_SIZE,
                offset = offset
            )

            if (generation != requestGeneration) {
                return@launch
            }

            when (result) {

                is JournalResult.Success -> {

                    val page = result.data

                    val journals = if (append) {

                        (
                                _uiState.value.journals +
                                        page.journals
                                ).distinctBy { it.id }

                    } else {
                        page.journals
                    }

                    nextOffset =
                        offset + page.journals.size

                    failedLoadMore = false

                    _uiState.value = _uiState.value.copy(
                        journals = journals,
                        total = page.total,
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = page.journals.isNotEmpty() &&
                                nextOffset < page.total,
                        errorMessage = null
                    )
                }

                JournalResult.Unauthorized -> {
                    invalidateSession(
                        JournalSessionIssue.UNAUTHORIZED
                    )
                }

                JournalResult.SessionChanged -> {
                    invalidateSession(
                        JournalSessionIssue.SESSION_CHANGED
                    )
                }

                is JournalResult.Error -> {

                    failedLoadMore = append

                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = result.message,
                        retryAfterSeconds =
                            result.retryAfterSeconds ?: 0
                    )

                    startCooldown(
                        result.retryAfterSeconds
                    )
                }
            }
        }
    }


    // Управление ограничениями запросов к серверу

    private fun canRequest(): Boolean {

        val state = _uiState.value

        return state.sessionIssue == null &&
                state.retryAfterSeconds == 0L
    }

    private fun startCooldown(seconds: Long?) {

        cooldownJob?.cancel()

        if (seconds == null || seconds <= 0) return

        val startedAt = SystemClock.elapsedRealtime()

        cooldownJob = viewModelScope.launch {

            while (true) {

                val elapsed =
                    (SystemClock.elapsedRealtime() -
                            startedAt) / 1000

                val remaining =
                    (seconds - elapsed).coerceAtLeast(0)

                _uiState.value = _uiState.value.copy(
                    retryAfterSeconds = remaining
                )

                if (remaining == 0L) break

                delay(1000)
            }
        }
    }


    // Очистка данных при завершении или смене сеанса

    private fun invalidateSession(
        issue: JournalSessionIssue
    ) {

        cooldownJob?.cancel()

        requestGeneration++
        nextOffset = 0
        failedLoadMore = false

        _uiState.value = JournalsUiState(
            sessionIssue = issue
        )
    }

    fun clear() {

        requestGeneration++

        requestJob?.cancel()
        cooldownJob?.cancel()

        requestJob = null
        cooldownJob = null

        nextOffset = 0
        failedLoadMore = false

        _uiState.value = JournalsUiState()
    }
}