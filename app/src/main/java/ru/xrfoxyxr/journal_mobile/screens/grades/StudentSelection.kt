package ru.xrfoxyxr.journal_mobile.screens.grades

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.xrfoxyxr.journal_mobile.models.GradeStudent


// Интерфейс выбора собственного профиля студента

@Composable
fun StudentSelectionDialog(
    students: List<GradeStudent>,
    selectedStudentId: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
    isSaving: Boolean = false,
    errorMessage: String? = null
) {

    var searchQuery by remember {
        mutableStateOf("")
    }

    var pendingStudentId by remember(selectedStudentId) {
        mutableStateOf(selectedStudentId)
    }

    val visibleStudents = remember(students, searchQuery) {

        val searchTerms = searchQuery
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        students.filter { student ->
            searchTerms.all {
                student.fullName.contains(
                    it,
                    ignoreCase = true
                )
            }
        }
    }

    val canConfirm = !isSaving &&
            pendingStudentId != null &&
            students.any { it.id == pendingStudentId }

    AlertDialog(
        onDismissRequest = {
            if (!isSaving) {
                onDismiss()
            }
        },

        title = {
            Text("Выберите себя")
        },

        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                Text(
                    text = "Выберите своё имя для быстрого " +
                            "доступа к собственным оценкам.",
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = searchQuery,

                    onValueChange = {
                        searchQuery = it.take(255)
                    },

                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("Поиск по ФИО")
                    },

                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp)
                )

                if (visibleStudents.isEmpty()) {

                    Text(
                        text = "Студенты не найдены",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )

                } else {

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(
                            items = visibleStudents,
                            key = { it.id }
                        ) { student ->

                            StudentSelectionItem(
                                student = student,
                                selected =
                                    student.id == pendingStudentId,
                                enabled = !isSaving,

                                onClick = {
                                    pendingStudentId = student.id
                                }
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (isSaving) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },

        confirmButton = {

            Button(
                enabled = canConfirm,

                onClick = {
                    pendingStudentId?.let(onSelect)
                }
            ) {
                Text("Сохранить")
            }
        },

        dismissButton = {

            TextButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("Отмена")
            }
        }
    )
}


// Элемент списка выбора студента

@Composable
private fun StudentSelectionItem(
    student: GradeStudent,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),

        shape = RoundedCornerShape(10.dp),

        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },

        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = enabled,
                    onClick = onClick
                )
                .padding(
                    horizontal = 8.dp,
                    vertical = 4.dp
                )
                .heightIn(min = 48.dp),

            verticalAlignment = Alignment.CenterVertically
        ) {

            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled
            )

            Spacer(Modifier.width(12.dp))

            Text(
                text = student.fullName,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}