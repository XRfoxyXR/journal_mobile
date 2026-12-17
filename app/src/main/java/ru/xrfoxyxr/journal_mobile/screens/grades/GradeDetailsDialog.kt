package ru.xrfoxyxr.journal_mobile.screens.grades

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import ru.xrfoxyxr.journal_mobile.models.Grade
import ru.xrfoxyxr.journal_mobile.models.GradePermissions
import ru.xrfoxyxr.journal_mobile.models.GradeStudent
import ru.xrfoxyxr.journal_mobile.models.GradeTopic
import ru.xrfoxyxr.journal_mobile.models.SaveGradeRecord


private const val MAX_COMMENT_LENGTH = 2000


// Диалог просмотра, выставления и редактирования оценки

@Composable
fun GradeDetailsDialog(
    student: GradeStudent,
    topic: GradeTopic,
    grade: Grade?,
    permissions: GradePermissions,
    isSaving: Boolean,
    errorMessage: String?,
    requiresRefresh: Boolean,
    onDismiss: () -> Unit,
    onSave: (SaveGradeRecord) -> Unit,
    onReload: () -> Unit,
    retryAfterSeconds: Long = 0L
) {

    // Проверка прав редактирования оценки

    val canEdit =
        permissions.canEdit &&
                topic.id in permissions.allowedTopicIds


    // Исходные данные на момент открытия диалога.
    // Не изменяются при обновлении данных журнала.

    val initialGrade by rememberSaveable(
        student.id,
        topic.id
    ) {
        mutableStateOf<Int?>(grade?.grade)
    }

    val initialComment = rememberSaveable(
        student.id,
        topic.id
    ) {
        grade?.comment.orEmpty()
    }


    // Редактируемые данные

    var selectedGrade by rememberSaveable(
        student.id,
        topic.id
    ) {
        mutableStateOf<Int?>(initialGrade)
    }

    var comment by rememberSaveable(
        student.id,
        topic.id
    ) {
        mutableStateOf(initialComment)
    }


    // Проверка изменений

    val gradeChanged =
        selectedGrade != initialGrade

    val commentChanged =
        comment != initialComment

    val hasChanges =
        gradeChanged || commentChanged


    // Проверка длины комментария.
    // Используются Unicode code points, а не UTF-16 units.

    val commentLength =
        comment.codePointCount(0, comment.length)

    val isCommentValid =
        commentLength <= MAX_COMMENT_LENGTH


    // Проверка ограничения частоты запросов

    val isRateLimited =
        retryAfterSeconds > 0L


    // Возможность редактирования полей

    val isEditingEnabled =
        canEdit &&
                !isSaving &&
                !requiresRefresh &&
                !isRateLimited


    // Возможность сохранения изменений

    val canSave =
        isEditingEnabled &&
                (selectedGrade?.let { it in 2..5 } == true) &&
                isCommentValid &&
                hasChanges


    // Возможность обновления журнала

    val canReload =
        requiresRefresh &&
                !isSaving &&
                !isRateLimited


    // Возможность закрытия диалогового окна

    val canDismiss =
        !isSaving &&
                !(requiresRefresh && isRateLimited)


    AlertDialog(

        onDismissRequest = {
            if (canDismiss) {
                onDismiss()
            }
        },

        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        ),

        title = {

            Text(
                text = when {
                    !canEdit -> "Информация об оценке"
                    initialGrade == null -> "Выставление оценки"
                    else -> "Редактирование оценки"
                }
            )
        },

        text = {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                // Информация о студенте

                GradeDetailsField(
                    title = "Студент",
                    value = student.fullName
                )


                // Информация о теме

                GradeDetailsField(
                    title = "Тема",
                    value = topic.name
                )


                // Текущая оценка

                GradeDetailsField(
                    title = "Текущая оценка",
                    value = initialGrade?.toString()
                        ?: "Не выставлена"
                )


                // Дополнительная информация
                // о существующей оценке

                if (grade != null) {

                    grade.authorName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { authorName ->

                            GradeDetailsField(
                                title = "Выставил",
                                value = authorName
                            )
                        }

                    grade.transferredGrade?.let { transferred ->

                        GradeDetailsField(
                            title = "Перенесённая оценка",
                            value = transferred.toString()
                        )
                    }
                }


                HorizontalDivider()


                if (canEdit) {

                    // Выбор новой оценки

                    Text(
                        text = "Оценка",
                        style = MaterialTheme.typography.titleSmall
                    )

                    GradeSelectionRow(
                        selectedGrade = selectedGrade,
                        enabled = isEditingEnabled,
                        onGradeSelected = {
                            selectedGrade = it
                        }
                    )


                    // Редактирование комментария

                    OutlinedTextField(
                        value = comment,

                        onValueChange = { value ->

                            if (isEditingEnabled) {
                                comment = value
                            }
                        },

                        modifier = Modifier.fillMaxWidth(),

                        label = {
                            Text("Комментарий")
                        },

                        placeholder = {
                            Text("Необязательно")
                        },

                        supportingText = {

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {

                                if (!isCommentValid) {

                                    Text(
                                        text = "Превышен лимит",
                                        color =
                                            MaterialTheme.colorScheme.error
                                    )

                                } else {

                                    Spacer(Modifier.weight(1f))
                                }

                                Text(
                                    text =
                                        "$commentLength / $MAX_COMMENT_LENGTH"
                                )
                            }
                        },

                        enabled = isEditingEnabled,

                        isError = !isCommentValid,

                        minLines = 3,

                        maxLines = 6
                    )

                } else {

                    // Просмотр комментария без права изменения

                    GradeDetailsField(
                        title = "Комментарий",
                        value = initialComment.ifBlank {
                            "Отсутствует"
                        }
                    )

                    Text(
                        text = "У вас нет права редактировать эту оценку.",
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }


                // Предупреждение о несохранённых изменениях

                if (
                    canEdit &&
                    hasChanges &&
                    !isSaving &&
                    !requiresRefresh
                ) {

                    Text(
                        text = "Есть несохранённые изменения",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }


                // Ошибка сохранения

                if (!errorMessage.isNullOrBlank()) {

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor =
                            MaterialTheme.colorScheme.onErrorContainer
                    ) {

                        Text(
                            text = errorMessage,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }


                // Конфликт изменений
                // или неподтверждённое сохранение

                if (requiresRefresh) {

                    Text(
                        text = "Необходимо обновить журнал перед " +
                                "повторным редактированием оценки.",

                        style = MaterialTheme.typography.bodyMedium,

                        color = MaterialTheme.colorScheme.error
                    )
                }


                // Ограничение частоты запросов

                if (isRateLimited) {

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color =
                            MaterialTheme.colorScheme.secondaryContainer,
                        contentColor =
                            MaterialTheme.colorScheme.onSecondaryContainer
                    ) {

                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {

                            Text(
                                text = "Ограничение частоты запросов",
                                style =
                                    MaterialTheme.typography.titleSmall
                            )

                            Text(
                                text = "Повторный запрос будет доступен " +
                                        "через $retryAfterSeconds сек.",
                                style =
                                    MaterialTheme.typography.bodyMedium
                            )

                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }


                // Индикатор сохранения

                if (isSaving) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )

                        Text(
                            text = "Сохранение изменений...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },

        confirmButton = {

            when {

                requiresRefresh -> {

                    Button(
                        onClick = {
                            if (canReload) {
                                onReload()
                            }
                        },

                        enabled = canReload
                    ) {

                        Text(
                            text = if (isRateLimited) {
                                "Через $retryAfterSeconds сек."
                            } else {
                                "Обновить журнал"
                            }
                        )
                    }
                }

                canEdit -> {

                    Button(
                        enabled = canSave,

                        onClick = {

                            if (!canSave) {
                                return@Button
                            }

                            val newGrade =
                                selectedGrade ?: return@Button


                            // Формирование комментария:
                            //
                            // null          — не изменять
                            // JsonNull      — очистить
                            // JsonPrimitive — установить

                            val newComment = when {

                                !commentChanged -> null

                                comment.isBlank() -> JsonNull

                                else -> JsonPrimitive(comment)
                            }


                            // Формирование записи для сохранения

                            val record = SaveGradeRecord(
                                studentId = student.id,
                                topicId = topic.id,
                                grade = newGrade,
                                expectedGrade = initialGrade,
                                comment = newComment
                            )

                            onSave(record)
                        }
                    ) {

                        Text(
                            text = when {
                                isSaving -> "Сохранение..."
                                isRateLimited ->
                                    "Через $retryAfterSeconds сек."
                                else -> "Сохранить"
                            }
                        )
                    }
                }

                else -> {

                    TextButton(
                        onClick = onDismiss,
                        enabled = canDismiss
                    ) {

                        Text("Закрыть")
                    }
                }
            }
        },

        dismissButton = {

            if (canEdit || requiresRefresh) {

                TextButton(
                    onClick = {
                        if (canDismiss) {
                            onDismiss()
                        }
                    },

                    enabled = canDismiss
                ) {

                    Text("Отмена")
                }
            }
        }
    )
}


// Отображение информационного поля диалога

@Composable
private fun GradeDetailsField(
    title: String,
    value: String
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {

        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}


// Компонент выбора оценки

@Composable
private fun GradeSelectionRow(
    selectedGrade: Int?,
    enabled: Boolean,
    onGradeSelected: (Int) -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        for (value in 2..5) {

            val isSelected =
                selectedGrade == value

            if (isSelected) {

                Button(
                    onClick = {
                        onGradeSelected(value)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),

                    enabled = enabled,

                    contentPadding = PaddingValues(
                        horizontal = 0.dp,
                        vertical = 8.dp
                    ),

                    shape = MaterialTheme.shapes.medium
                ) {

                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.titleLarge
                    )
                }

            } else {

                OutlinedButton(
                    onClick = {
                        onGradeSelected(value)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),

                    enabled = enabled,

                    contentPadding = PaddingValues(
                        horizontal = 0.dp,
                        vertical = 8.dp
                    ),

                    shape = MaterialTheme.shapes.medium
                ) {

                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }
    }
}