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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.xrfoxyxr.journal_mobile.api.GradeRepository
import ru.xrfoxyxr.journal_mobile.api.JournalResult
import ru.xrfoxyxr.journal_mobile.models.Grade
import ru.xrfoxyxr.journal_mobile.models.GradeStudent
import ru.xrfoxyxr.journal_mobile.models.GradesResponse
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalSessionIssue
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage


// Состояние успеваемости и персонализации пользователя

data class GradesUiState(
    val data: GradesResponse? = null,
    val gradesByStudent: Map<Long, Map<Long, Grade>> = emptyMap(),

    val searchQuery: String = "",
    val selectedStudentId: Long? = null,

    val ownStudentId: Long? = null,
    val isPersonalizationLoading: Boolean = true,
    val personalizationError: String? = null,

    val showStudentSelection: Boolean = false,
    val isSavingStudent: Boolean = false,
    val studentSelectionError: String? = null,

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

    val ownStudent: GradeStudent?
        get() = data?.students?.firstOrNull {
            it.id == ownStudentId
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
    private val repository: GradeRepository,
    private val userId: Long,
    private val preferencesStorage: PreferencesStorage
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(GradesUiState())

    val uiState = _uiState.asStateFlow()

    private var requestJob: Job? = null
    private var cooldownJob: Job? = null
    private var personalizationJob: Job? = null
    private var studentSelectionJob: Job? = null

    private var requestGeneration = 0L

    init {
        observePersonalization()
        refresh()
    }


    // Загрузка и обновление успеваемости с контролем
    // состояния сеанса и актуальности полученных данных

    fun refresh() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.retryAfterSeconds > 0 ||
            state.isSavingStudent ||
            state.showStudentSelection ||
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


    // Получение и наблюдение за локальной персонализацией

    private fun observePersonalization() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            personalizationJob?.isActive == true
        ) {
            return
        }

        _uiState.value = state.copy(
            isPersonalizationLoading = true,
            personalizationError = null
        )

        personalizationJob = viewModelScope.launch {

            try {

                preferencesStorage
                    .observeSelectedStudent(userId)
                    .collect { studentId ->

                        if (_uiState.value.sessionIssue == null) {

                            _uiState.value = _uiState.value.copy(
                                ownStudentId = studentId,
                                isPersonalizationLoading = false,
                                personalizationError = null
                            )
                        }
                    }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                if (_uiState.value.sessionIssue == null) {

                    _uiState.value = _uiState.value.copy(
                        isPersonalizationLoading = false,
                        personalizationError =
                            "Не удалось загрузить персонализацию"
                    )
                }
            }
        }
    }

    fun retryPersonalization() {
        observePersonalization()
    }


    // Быстрый переход к собственным оценкам

    fun openMyGrades() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isLoading ||
            state.isPersonalizationLoading ||
            state.personalizationError != null ||
            state.isSavingStudent
        ) {
            return
        }

        val student = state.ownStudent ?: return

        selectStudent(student.id)
    }


    // Управление интерфейсом выбора собственного профиля

    fun openStudentSelection() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isLoading ||
            state.isPersonalizationLoading ||
            state.personalizationError != null ||
            state.isSavingStudent ||
            state.data?.students.isNullOrEmpty()
        ) {
            return
        }

        _uiState.value = state.copy(
            showStudentSelection = true,
            studentSelectionError = null
        )
    }

    fun dismissStudentSelection() {

        val state = _uiState.value

        if (state.isSavingStudent) return

        _uiState.value = state.copy(
            showStudentSelection = false,
            studentSelectionError = null
        )
    }


    // Проверка и сохранение выбранного студента

    fun saveOwnStudent(studentId: Long) {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isLoading ||
            state.isPersonalizationLoading ||
            state.personalizationError != null ||
            state.isSavingStudent ||
            !state.showStudentSelection ||
            studentSelectionJob?.isActive == true
        ) {
            return
        }

        val studentExists = state.data?.students?.any {
            it.id == studentId
        } == true

        if (!studentExists) {

            _uiState.value = state.copy(
                studentSelectionError = "Студент не найден"
            )

            return
        }

        _uiState.value = state.copy(
            isSavingStudent = true,
            studentSelectionError = null
        )

        studentSelectionJob = viewModelScope.launch {

            try {

                preferencesStorage.setSelectedStudent(
                    userId = userId,
                    studentId = studentId
                )

                if (_uiState.value.sessionIssue != null) {
                    return@launch
                }

                _uiState.value = _uiState.value.copy(
                    ownStudentId = studentId,
                    showStudentSelection = false,
                    isSavingStudent = false,
                    studentSelectionError = null
                )

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                if (_uiState.value.sessionIssue == null) {

                    _uiState.value = _uiState.value.copy(
                        isSavingStudent = false,
                        studentSelectionError =
                            "Не удалось сохранить выбранного студента"
                    )
                }
            }
        }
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
        personalizationJob?.cancel()
        studentSelectionJob?.cancel()

        _uiState.value = GradesUiState(
            isPersonalizationLoading = false,
            sessionIssue = issue
        )
    }

    fun clear() {

        requestGeneration++

        requestJob?.cancel()
        cooldownJob?.cancel()
        personalizationJob?.cancel()
        studentSelectionJob?.cancel()

        requestJob = null
        cooldownJob = null
        personalizationJob = null
        studentSelectionJob = null

        _uiState.value = GradesUiState()
    }
}