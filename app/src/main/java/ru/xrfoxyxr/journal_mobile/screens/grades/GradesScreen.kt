package ru.xrfoxyxr.journal_mobile.screens.grades

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.xrfoxyxr.journal_mobile.models.Grade
import ru.xrfoxyxr.journal_mobile.models.GradeStatus
import ru.xrfoxyxr.journal_mobile.models.GradeStudent
import ru.xrfoxyxr.journal_mobile.models.GradeTopic
import ru.xrfoxyxr.journal_mobile.models.SaveGradeRecord
import ru.xrfoxyxr.journal_mobile.ui.theme.JournalTheme
import java.util.Locale


// Основной интерфейс просмотра успеваемости

@Composable
fun GradesScreen(
    state: GradesUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearch: (String) -> Unit,
    onSelectStudent: (Long) -> Unit,
    onClearSelectedStudent: () -> Unit,
    onOpenMyGrades: () -> Unit,
    onOpenStudentSelection: () -> Unit,
    onDismissStudentSelection: () -> Unit,
    onSaveOwnStudent: (Long) -> Unit,
    onRetryPersonalization: () -> Unit,
    onOpenGradeDetails: (Long, Long) -> Unit,
    onDismissGradeDetails: () -> Unit,
    onSaveGrade: (SaveGradeRecord) -> Unit,
    onReloadGradeDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersonal = state.selectedStudentId != null
    val compact = LocalConfiguration.current.screenHeightDp < 480

    val hasModal = state.gradeDetails != null || state.showStudentSelection

    BackHandler(enabled = isPersonal && !hasModal) {
        onClearSelectedStudent()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = !hasModal && !state.isSavingGrade && !state.isSavingStudent,
                onClick = {
                    if (isPersonal) {
                        onClearSelectedStudent()
                    } else {
                        onBack()
                    }
                }
            ) {
                Text("Назад")
            }

            if (compact) {

                Text(
                    text = state.data?.journal?.subjectName
                        ?: "Успеваемость",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!isPersonal && state.data != null) {

                    Spacer(Modifier.width(8.dp))

                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearch,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text("Поиск студента")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }

            } else {

                Spacer(Modifier.weight(1f))
            }

            if (!isPersonal) {
                PersonalizationAction(
                    state = state,
                    onOpenMyGrades = onOpenMyGrades,
                    onOpenStudentSelection = onOpenStudentSelection,
                    onRetryPersonalization = onRetryPersonalization
                )
            }

            TextButton(
                onClick = onRefresh,
                enabled = !state.isLoading &&
                        !state.isSavingStudent &&
                        !state.showStudentSelection &&
                        !state.isSavingGrade &&
                        state.gradeDetails == null &&
                        state.retryAfterSeconds == 0L &&
                        state.sessionIssue == null
            ) {
                Text("Обновить")
            }
        }

        if (state.sessionIssue != null) {
            GradesLoading(Modifier.weight(1f))
            return
        }

        if (!compact) {

            Column(
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isPersonal) {
                        if (
                            state.selectedStudentId ==
                            state.ownStudentId
                        ) {
                            "Мои оценки"
                        } else {
                            "Оценки студента"
                        }
                    } else {
                        "Успеваемость"
                    },
                    style = MaterialTheme.typography.headlineMedium
                )

                state.data?.journal?.let { journal ->

                    Text(
                        text = journal.subjectName,
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "${journal.groupName} · ${journal.yearName}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        when {

            state.isLoading -> {
                GradesLoading(Modifier.weight(1f))
            }

            state.errorMessage != null -> {
                GradesError(
                    message = state.errorMessage,
                    retryAfterSeconds = state.retryAfterSeconds,
                    onRetry = onRefresh,
                    modifier = Modifier.weight(1f)
                )
            }

            state.data != null -> {

                val student = state.selectedStudent

                if (student != null) {

                    StudentGrades(
                        state = state,
                        student = student,
                        onOpenGradeDetails = onOpenGradeDetails,
                        modifier = Modifier.weight(1f)
                    )

                } else {

                    if (!compact) {
                        GradesFilters(
                            state = state,
                            onSearch = onSearch
                        )
                    }

                    HorizontalDivider()

                    GradesTable(
                        state = state,
                        onSelectStudent = onSelectStudent,
                        onOpenGradeDetails = onOpenGradeDetails,
                        compact = compact,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }


    // Отображение диалога выбора собственного профиля

    if (
        state.showStudentSelection &&
        state.data != null &&
        state.sessionIssue == null
    ) {

        StudentSelectionDialog(
            students = state.data.students,
            selectedStudentId = state.ownStudentId,
            onSelect = onSaveOwnStudent,
            onDismiss = onDismissStudentSelection,
            isSaving = state.isSavingStudent,
            errorMessage = state.studentSelectionError
        )
    }


    // Отображение диалога просмотра и редактирования оценки

    val detailsData = state.data
    val detailsStudent = state.gradeDetailsStudent
    val detailsTopic = state.gradeDetailsTopic

    if (
        state.gradeDetails != null &&
        detailsData != null &&
        detailsStudent != null &&
        detailsTopic != null &&
        state.sessionIssue == null &&
        !state.showStudentSelection
    ) {

        val dialogError = if (state.retryAfterSeconds > 0) {
            listOfNotNull(
                state.gradeSaveError,
                "Повторный запрос через ${state.retryAfterSeconds} сек."
            ).joinToString("\n")
        } else {
            state.gradeSaveError
        }

        key(detailsStudent.id, detailsTopic.id) {
            GradeDetailsDialog(
                student = detailsStudent,
                topic = detailsTopic,
                grade = state.gradeDetailsGrade,
                permissions = detailsData.permissions,
                isSaving = state.isSavingGrade,
                errorMessage = dialogError,
                requiresRefresh = state.gradeRequiresRefresh,
                onDismiss = onDismissGradeDetails,
                onSave = onSaveGrade,
                onReload = onReloadGradeDetails
            )
        }
    }
}


// Управление быстрым доступом к собственным оценкам

@Composable
private fun PersonalizationAction(
    state: GradesUiState,
    onOpenMyGrades: () -> Unit,
    onOpenStudentSelection: () -> Unit,
    onRetryPersonalization: () -> Unit
) {

    if (
        state.sessionIssue != null ||
        state.isLoading ||
        state.data == null ||
        state.isPersonalizationLoading ||
        state.isSavingStudent ||
        state.isSavingGrade ||
        state.gradeDetails != null
    ) {
        return
    }

    when {

        state.personalizationError != null -> {

            TextButton(
                onClick = onRetryPersonalization
            ) {
                Text(
                    text = "Ошибка профиля",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        state.ownStudent != null -> {

            TextButton(
                onClick = onOpenMyGrades
            ) {
                Text("Мои оценки")
            }
        }

        state.ownStudentId == null &&
                state.data.students.isNotEmpty() -> {

            TextButton(
                onClick = onOpenStudentSelection
            ) {
                Text("Выбрать себя")
            }
        }
    }
}


// Поиск студентов по ФИО

@Composable
private fun GradesFilters(
    state: GradesUiState,
    onSearch: (String) -> Unit
) {
    Column(
        modifier = Modifier.padding(
            horizontal = 16.dp,
            vertical = 4.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Поиск студента") },
            placeholder = { Text("Фамилия или имя") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Text(
            text = "Студентов: ${state.visibleStudents.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


// Табличное представление успеваемости с общей
// горизонтальной прокруткой заголовков и оценок

@Composable
private fun GradesTable(
    state: GradesUiState,
    onSelectStudent: (Long) -> Unit,
    onOpenGradeDetails: (Long, Long) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier
) {

    val topics = state.data?.topics.orEmpty()
    val students = state.visibleStudents

    val nameWidth = 184.dp
    val averageWidth = 76.dp
    val topicWidth = 120.dp
    val rowHeight = if (compact) 44.dp else 64.dp

    val tableWidth = nameWidth +
            averageWidth +
            topicWidth * topics.size

    val horizontalScroll = rememberScrollState()

    var selectedTopic by remember(state.data) {
        mutableStateOf<GradeTopic?>(null)
    }

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(horizontalScroll)
        ) {
            Column(
                modifier = Modifier
                    .width(tableWidth)
                    .fillMaxHeight()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row {

                        TableCell("Студент", nameWidth)
                        TableCell("Ср. балл", averageWidth)

                        topics.forEach { topic ->

                            TableCell(
                                text = topic.name,
                                width = topicWidth,
                                modifier = Modifier.clickable {
                                    selectedTopic = topic
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(
                        items = students,
                        key = { it.id }
                    ) { student ->

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableCell(
                                text = student.fullName,
                                width = nameWidth,
                                height = rowHeight,
                                modifier = Modifier.clickable {
                                    onSelectStudent(student.id)
                                }
                            )

                            TableCell(
                                text = formatAverage(
                                    student.statistics.averageGrade
                                ),
                                width = averageWidth,
                                height = rowHeight
                            )

                            topics.forEach { topic ->

                                GradeCell(
                                    grade = state.getGrade(
                                        student.id,
                                        topic.id
                                    ),
                                    modifier = Modifier
                                        .width(topicWidth)
                                        .height(rowHeight)
                                        .clickable(
                                            enabled = state.canOpenGradeDetails()
                                        ) {
                                            onOpenGradeDetails(student.id, topic.id)
                                        }
                                        .padding(
                                            if (compact) 3.dp else 6.dp
                                        )
                                )
                            }
                        }

                        HorizontalDivider()
                    }
                }
            }
        }

        if (students.isEmpty()) {

            Text(
                text = "Студенты не найдены",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    selectedTopic?.let { topic ->

        AlertDialog(
            onDismissRequest = {
                selectedTopic = null
            },

            title = {
                Text("Информация о теме")
            },

            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(topic.name)

                    if (!topic.description.isNullOrBlank()) {
                        Text(topic.description)
                    }
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        selectedTopic = null
                    }
                ) {
                    Text("Закрыть")
                }
            }
        )
    }
}


// Ячейки таблицы и цветовое представление оценок

@Composable
private fun TableCell(
    text: String,
    width: Dp,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .then(modifier)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GradeCell(
    grade: Grade?,
    modifier: Modifier = Modifier
) {

    val palette = JournalTheme.gradeColors

    val colors = when (grade?.status) {

        null,
        GradeStatus.MISSING,
        GradeStatus.DEBT -> palette.debt

        GradeStatus.NOT_TRANSFERRED -> palette.pending

        GradeStatus.TRANSFERRED -> palette.transferred

        GradeStatus.CHANGED -> palette.changed
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = colors.background,
        contentColor = colors.content
    ) {
        Box(
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = grade?.grade?.toString() ?: "—",
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}


// Индивидуальная успеваемость студента по всем темам

@Composable
private fun StudentGrades(
    state: GradesUiState,
    student: GradeStudent,
    onOpenGradeDetails: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {

    val statistics = student.statistics
    val topics = state.data?.topics.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {

            Text(
                text = student.fullName,
                style = MaterialTheme.typography.headlineSmall
            )
        }

        item {

            StatisticCard(
                label = "Средний балл",
                value = formatAverage(statistics.averageGrade),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatisticCard(
                    label = "Сдано",
                    value = "${statistics.passedCount}/${statistics.topicsCount}",
                    modifier = Modifier.weight(1f)
                )

                StatisticCard(
                    label = "Без оценки",
                    value = statistics.missingCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {

            Text(
                text = "Оценки по темам",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        items(
            items = topics,
            key = { it.id }
        ) { topic ->

            val grade = state.getGrade(student.id, topic.id)

            Card(
                onClick = {
                    onOpenGradeDetails(student.id, topic.id)
                },
                enabled = state.canOpenGradeDetails(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = topic.name,
                            style = MaterialTheme.typography.bodyLarge
                        )

                        Text(
                            text = gradeStatusText(grade),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    GradeCell(
                        grade = grade,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
        }
    }
}


// Карточки статистических показателей

@Composable
private fun StatisticCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )

            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium
            )
        }
    }
}


// Состояния загрузки и восстановления после ошибок

@Composable
private fun GradesLoading(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun GradesError(
    message: String,
    retryAfterSeconds: Long,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )

            Button(
                onClick = onRetry,
                enabled = retryAfterSeconds == 0L
            ) {
                Text(
                    if (retryAfterSeconds > 0) {
                        "Повторить через $retryAfterSeconds сек."
                    } else {
                        "Повторить попытку"
                    }
                )
            }
        }
    }
}


// Проверка возможности открыть диалог оценки

private fun GradesUiState.canOpenGradeDetails(): Boolean {
    return data != null &&
            sessionIssue == null &&
            !isLoading &&
            !isSavingGrade &&
            !isSavingStudent &&
            !showStudentSelection &&
            gradeDetails == null &&
            !gradeRequiresRefresh &&
            retryAfterSeconds == 0L
}


// Форматирование статистики и состояний оценок

private fun formatAverage(value: Double?): String {

    return value?.let {
        String.format(Locale.getDefault(), "%.2f", it)
    } ?: "—"
}

private fun gradeStatusText(grade: Grade?): String {

    return when (grade?.status) {

        null,
        GradeStatus.MISSING -> "Оценка отсутствует"

        GradeStatus.DEBT -> "Неудовлетворительная оценка"

        GradeStatus.NOT_TRANSFERRED -> "Ожидает переноса"

        GradeStatus.TRANSFERRED -> "Перенесена"

        GradeStatus.CHANGED -> "Изменена после переноса"
    }
}
