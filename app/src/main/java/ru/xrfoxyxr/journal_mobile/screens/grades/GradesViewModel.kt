package ru.xrfoxyxr.journal_mobile.screens.grades

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.xrfoxyxr.journal_mobile.api.GradeRepository
import ru.xrfoxyxr.journal_mobile.api.JournalResult
import ru.xrfoxyxr.journal_mobile.models.Grade
import ru.xrfoxyxr.journal_mobile.models.GradeStudent
import ru.xrfoxyxr.journal_mobile.models.GradesResponse
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalSessionIssue


// Состояние журнала успеваемости и параметры отображения данных

data class GradesUiState(
    val data: GradesResponse? = null,
    val gradesByStudent: Map<Long, Map<Long, Grade>> = emptyMap(),

    val searchQuery: String = "",
    val selectedStudentId: Long? = null,

    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val retryAfterSeconds: Long = 0,
    val sessionIssue: JournalSessionIssue? = null
) {

    val visibleStudents: List<GradeStudent>
        get() {
            val searchTerms = searchQuery
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            return data?.students.orEmpty().filter { student ->
                searchTerms.all {
                    student.fullName.contains(
                        it,
                        ignoreCase = true
                    )
                }
            }
        }

    val selectedStudent: GradeStudent?
        get() = data?.students?.firstOrNull {
            it.id == selectedStudentId
        }

    fun getGrade(
        studentId: Long,
        topicId: Long
    ): Grade? {
        return gradesByStudent[studentId]?.get(topicId)
    }
}


class GradesViewModel(
    private val journalId: Long,
    private val repository: GradeRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(GradesUiState())

    val uiState = _uiState.asStateFlow()

    private var requestJob: Job? = null
    private var cooldownJob: Job? = null
    private var requestGeneration = 0L

    init {
        refresh()
    }


    // Загрузка и обновление успеваемости с контролем
    // состояния сеанса и актуальности полученных данных

    fun refresh() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.retryAfterSeconds > 0 ||
            requestJob?.isActive == true
        ) {
            return
        }

        cooldownJob?.cancel()

        val generation = ++requestGeneration

        _uiState.value = state.copy(
            data = null,
            gradesByStudent = emptyMap(),
            isLoading = true,
            errorMessage = null,
            retryAfterSeconds = 0
        )

        requestJob = viewModelScope.launch {

            try {

                val result = repository.getGrades(journalId)

                if (generation != requestGeneration) {
                    return@launch
                }

                when (result) {

                    is JournalResult.Success -> {

                        val data = result.data

                        val gradesIndex =
                            withContext(Dispatchers.Default) {

                                data.grades
                                    .groupBy { it.studentId }
                                    .mapValues { (_, grades) ->
                                        grades.associateBy {
                                            it.topicId
                                        }
                                    }
                            }

                        if (generation != requestGeneration) {
                            return@launch
                        }

                        val currentState = _uiState.value

                        val selectedStudentId =
                            currentState.selectedStudentId
                                ?.takeIf { id ->
                                    data.students.any {
                                        it.id == id
                                    }
                                }

                        _uiState.value = currentState.copy(
                            data = data,
                            gradesByStudent = gradesIndex,
                            selectedStudentId = selectedStudentId,
                            isLoading = false,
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

                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = result.message,
                            retryAfterSeconds =
                                result.retryAfterSeconds ?: 0
                        )

                        startCooldown(result.retryAfterSeconds)
                    }
                }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                if (generation == requestGeneration) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage =
                            "Не удалось загрузить успеваемость"
                    )
                }
            }
        }
    }


    // Управление локальным поиском студентов

    fun search(query: String) {

        if (_uiState.value.sessionIssue != null) return

        _uiState.value = _uiState.value.copy(
            searchQuery = query.take(255)
        )
    }

    fun resetFilters() {

        if (_uiState.value.sessionIssue != null) return

        _uiState.value = _uiState.value.copy(
            searchQuery = ""
        )
    }


    // Управление просмотром индивидуальной успеваемости

    fun selectStudent(studentId: Long) {

        val state = _uiState.value

        if (state.sessionIssue != null) return

        val studentExists = state.data?.students?.any {
            it.id == studentId
        } == true

        if (!studentExists) return

        _uiState.value = state.copy(
            selectedStudentId = studentId
        )
    }

    fun clearSelectedStudent() {

        _uiState.value = _uiState.value.copy(
            selectedStudentId = null
        )
    }


    // Управление ограничениями повторных запросов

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

        requestGeneration++

        cooldownJob?.cancel()

        _uiState.value = GradesUiState(
            sessionIssue = issue
        )
    }

    fun clear() {

        requestGeneration++

        requestJob?.cancel()
        cooldownJob?.cancel()

        requestJob = null
        cooldownJob = null

        _uiState.value = GradesUiState()
    }
}