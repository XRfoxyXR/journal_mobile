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
import ru.xrfoxyxr.journal_mobile.models.GradeTopic
import ru.xrfoxyxr.journal_mobile.models.GradesResponse
import ru.xrfoxyxr.journal_mobile.models.SaveGradeRecord
import ru.xrfoxyxr.journal_mobile.models.SaveGradesRequest
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalSessionIssue
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage


// Идентификаторы выбранной ячейки успеваемости

data class GradeDetailsSelection(
    val studentId: Long,
    val topicId: Long
)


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

    // Просмотр и редактирование оценок

    val gradeDetails: GradeDetailsSelection? = null,
    val isSavingGrade: Boolean = false,
    val gradeSaveError: String? = null,
    val gradeRequiresRefresh: Boolean = false,

    // Общее состояние журнала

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


    // Студент выбранной ячейки

    val gradeDetailsStudent: GradeStudent?
        get() {
            val selection = gradeDetails ?: return null

            return data?.students?.firstOrNull {
                it.id == selection.studentId
            }
        }


    // Тема выбранной ячейки

    val gradeDetailsTopic: GradeTopic?
        get() {
            val selection = gradeDetails ?: return null

            return data?.topics?.firstOrNull {
                it.id == selection.topicId
            }
        }


    // Оценка выбранной ячейки

    val gradeDetailsGrade: Grade?
        get() {
            val selection = gradeDetails ?: return null

            return getGrade(
                studentId = selection.studentId,
                topicId = selection.topicId
            )
        }


    // Проверка прав изменения выбранной оценки

    val canEditGradeDetails: Boolean
        get() {

            val selection = gradeDetails ?: return false
            val permissions = data?.permissions ?: return false

            return permissions.canEdit &&
                    selection.topicId in permissions.allowedTopicIds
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
    private var gradeSaveJob: Job? = null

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
            state.isSavingGrade ||
            requestJob?.isActive == true
        ) {
            return
        }

        cooldownJob?.cancel()

        val generation = ++requestGeneration

        _uiState.value = state.copy(
            data = null,
            gradesByStudent = emptyMap(),

            gradeDetails = null,
            gradeSaveError = null,
            gradeRequiresRefresh = false,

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

        if (
            state.sessionIssue != null ||
            state.gradeDetails != null
        ) {
            return
        }

        val studentExists = state.data?.students?.any {
            it.id == studentId
        } == true

        if (!studentExists) return

        _uiState.value = state.copy(
            selectedStudentId = studentId
        )
    }

    fun clearSelectedStudent() {

        if (_uiState.value.gradeDetails != null) return

        _uiState.value = _uiState.value.copy(
            selectedStudentId = null
        )
    }


    // Открытие окна просмотра и редактирования оценки

    fun openGradeDetails(
        studentId: Long,
        topicId: Long
    ) {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isLoading ||
            state.isSavingGrade ||
            state.isSavingStudent ||
            state.showStudentSelection ||
            state.gradeDetails != null ||
            state.gradeRequiresRefresh ||
            state.retryAfterSeconds > 0
        ) {
            return
        }

        val data = state.data ?: return

        val studentExists = data.students.any {
            it.id == studentId
        }

        val topicExists = data.topics.any {
            it.id == topicId
        }

        if (!studentExists || !topicExists) return

        _uiState.value = state.copy(
            gradeDetails = GradeDetailsSelection(
                studentId = studentId,
                topicId = topicId
            ),
            gradeSaveError = null,
            gradeRequiresRefresh = false
        )
    }


    // Закрытие окна просмотра и редактирования оценки

    fun dismissGradeDetails() {

        val state = _uiState.value

        if (
            state.isSavingGrade ||
            state.gradeDetails == null
        ) {
            return
        }

        // Нельзя продолжать работать с журналом,
        // актуальность которого не подтверждена

        if (state.gradeRequiresRefresh) {
            reloadGradeDetails()
            return
        }

        _uiState.value = state.copy(
            gradeDetails = null,
            gradeSaveError = null,
            gradeRequiresRefresh = false
        )
    }


    // Обновление журнала после конфликта изменений
    // или неподтверждённого сохранения

    fun reloadGradeDetails() {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isSavingGrade ||
            state.gradeDetails == null
        ) {
            return
        }

        // Удаляем устаревшие данные из интерфейса.
        // Повторное редактирование возможно только
        // после успешного получения журнала.

        _uiState.value = state.copy(
            data = null,
            gradesByStudent = emptyMap(),

            gradeDetails = null,
            gradeSaveError = null,
            gradeRequiresRefresh = false,

            errorMessage = "Необходимо обновить журнал"
        )

        refresh()
    }


    // Проверка и сохранение оценки

    fun saveGrade(record: SaveGradeRecord) {

        val state = _uiState.value

        if (
            state.sessionIssue != null ||
            state.isLoading ||
            state.isSavingGrade ||
            state.isSavingStudent ||
            state.showStudentSelection ||
            state.gradeRequiresRefresh ||
            state.retryAfterSeconds > 0 ||
            requestJob?.isActive == true ||
            gradeSaveJob?.isActive == true
        ) {
            return
        }

        val selection = state.gradeDetails ?: return
        val data = state.data ?: return


        // Проверка соответствия записи
        // открытой ячейке успеваемости

        if (
            record.studentId != selection.studentId ||
            record.topicId != selection.topicId
        ) {

            _uiState.value = state.copy(
                gradeSaveError =
                    "Некорректная запись успеваемости"
            )

            return
        }


        // Проверка существования студента и темы

        val studentExists = data.students.any {
            it.id == record.studentId
        }

        val topicExists = data.topics.any {
            it.id == record.topicId
        }

        if (!studentExists || !topicExists) {

            _uiState.value = state.copy(
                gradeSaveError =
                    "Студент или тема не найдены",
                gradeRequiresRefresh = true
            )

            return
        }


        // Повторная проверка прав пользователя

        if (!state.canEditGradeDetails) {

            _uiState.value = state.copy(
                gradeSaveError =
                    "Недостаточно прав для изменения оценки",
                gradeRequiresRefresh = true
            )

            return
        }


        // Проверка допустимого значения оценки

        if (record.grade !in 2..5) {

            _uiState.value = state.copy(
                gradeSaveError =
                    "Оценка должна быть от 2 до 5"
            )

            return
        }


        // Проверка исходного значения оценки

        val currentGrade = state.getGrade(
            studentId = record.studentId,
            topicId = record.topicId
        )

        if (record.expectedGrade != currentGrade?.grade) {

            _uiState.value = state.copy(
                gradeSaveError =
                    "Исходная оценка изменилась. " +
                            "Обновите журнал",
                gradeRequiresRefresh = true
            )

            return
        }


        // Подготовка запроса

        val request = SaveGradesRequest(
            records = listOf(record)
        )

        val generation = requestGeneration

        _uiState.value = state.copy(
            isSavingGrade = true,
            gradeSaveError = null,
            gradeRequiresRefresh = false
        )


        // Сохранение оценки через репозиторий

        gradeSaveJob = viewModelScope.launch {

            try {

                val result = repository.saveGrades(
                    journalId = journalId,
                    request = request
                )

                if (generation != requestGeneration) {
                    return@launch
                }

                when (result) {

                    is JournalResult.Success -> {

                        // Сохранение подтверждено сервером.
                        // Не изменяем локальные оценки вручную:
                        // запрашиваем актуальные данные журнала.

                        _uiState.value = _uiState.value.copy(
                            isSavingGrade = false,
                            gradeDetails = null,
                            gradeSaveError = null,
                            gradeRequiresRefresh = false
                        )

                        refresh()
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

                        handleGradeSaveError(result)
                    }
                }

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                if (generation == requestGeneration) {

                    _uiState.value = _uiState.value.copy(
                        isSavingGrade = false,
                        gradeSaveError =
                            "Не удалось подтвердить сохранение. " +
                                    "Обновите журнал",
                        gradeRequiresRefresh = true
                    )
                }
            }
        }
    }


    // Обработка ошибок сохранения оценки

    private fun handleGradeSaveError(
        result: JournalResult.Error
    ) {

        val retryAfter =
            (result.retryAfterSeconds ?: 0)
                .coerceAtLeast(0)

        // Повторное редактирование без обновления
        // разрешается только при ошибках валидации.
        //
        // При сетевых ошибках результат записи
        // может быть неизвестен.

        val requiresRefresh = when (result.statusCode) {

            400, 422 -> retryAfter > 0

            else -> true
        }

        _uiState.value = _uiState.value.copy(
            isSavingGrade = false,
            gradeSaveError = result.message,
            gradeRequiresRefresh = requiresRefresh,
            retryAfterSeconds = retryAfter
        )

        startCooldown(result.retryAfterSeconds)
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
            state.isSavingStudent ||
            state.gradeDetails != null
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
            state.isSavingGrade ||
            state.gradeDetails != null ||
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
            state.isSavingGrade ||
            state.gradeDetails != null ||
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

        requestJob?.cancel()
        cooldownJob?.cancel()
        personalizationJob?.cancel()
        studentSelectionJob?.cancel()
        gradeSaveJob?.cancel()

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
        gradeSaveJob?.cancel()

        requestJob = null
        cooldownJob = null
        personalizationJob = null
        studentSelectionJob = null
        gradeSaveJob = null

        _uiState.value = GradesUiState()
    }
}