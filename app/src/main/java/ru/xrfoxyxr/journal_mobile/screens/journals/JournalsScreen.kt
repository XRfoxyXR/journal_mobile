package ru.xrfoxyxr.journal_mobile.screens.journals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.xrfoxyxr.journal_mobile.models.Journal


// Основной интерфейс списка доступных учебных журналов

@Composable
fun JournalsScreen(
    state: JournalsUiState,
    onSearch: (String) -> Unit,
    onApplyFilters: (JournalFilters) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onJournalClick: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember(state.filters.query) {
        mutableStateOf(state.filters.query)
    }

    var showFilters by remember {
        mutableStateOf(false)
    }

    val configuration = LocalConfiguration.current
    val compact = configuration.screenHeightDp < 480

    val focusManager = LocalFocusManager.current

    val canRequest = state.retryAfterSeconds == 0L &&
            state.sessionIssue == null

    val canRefresh = canRequest &&
            !state.isLoading &&
            !state.isLoadingMore

    val submitSearch: () -> Unit = {
        if (canRequest) {
            focusManager.clearFocus()
            onSearch(searchQuery.trim())
        }
    }

    val resetSearch: () -> Unit = {
        if (canRequest) {
            searchQuery = ""
            focusManager.clearFocus()
            onSearch("")
        }
    }

    val openFilters: () -> Unit = {
        if (canRequest) {
            focusManager.clearFocus()
            showFilters = true
        }
    }

    if (state.sessionIssue != null) {

        Box(
            modifier = modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }

        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {

        // Адаптивная панель управления списком журналов

        if (compact) {

            CompactJournalsToolbar(
                state = state,
                searchQuery = searchQuery,
                onSearchQueryChange = {
                    searchQuery = it.take(255)
                },
                onSearch = submitSearch,
                onResetSearch = resetSearch,
                onOpenFilters = openFilters,
                onRefresh = onRefresh,
                onOpenSettings = onOpenSettings,
                canRequest = canRequest,
                canRefresh = canRefresh
            )

        } else {

            JournalsToolbar(
                state = state,
                searchQuery = searchQuery,
                onSearchQueryChange = {
                    searchQuery = it.take(255)
                },
                onSearch = submitSearch,
                onResetSearch = resetSearch,
                onOpenFilters = openFilters,
                onRefresh = onRefresh,
                onOpenSettings = onOpenSettings,
                canRequest = canRequest,
                canRefresh = canRefresh
            )
        }

        HorizontalDivider()


        // Отображение журналов и состояний загрузки

        when {

            state.isLoading -> {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            else -> {

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),

                    contentPadding = if (compact) {
                        PaddingValues(
                            horizontal = 12.dp,
                            vertical = 8.dp
                        )
                    } else {
                        PaddingValues(16.dp)
                    },

                    verticalArrangement = Arrangement.spacedBy(
                        if (compact) 8.dp else 12.dp
                    )
                ) {

                    if (
                        state.journals.isEmpty() &&
                        state.errorMessage == null
                    ) {
                        item {
                            Text(
                                text = "Доступные журналы не найдены",
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                    }

                    items(
                        items = state.journals,
                        key = { it.id }
                    ) { journal ->

                        if (compact) {

                            CompactJournalCard(
                                journal = journal,
                                onClick = {
                                    onJournalClick(journal.id)
                                }
                            )

                        } else {

                            JournalCard(
                                journal = journal,
                                onClick = {
                                    onJournalClick(journal.id)
                                }
                            )
                        }
                    }

                    if (state.errorMessage != null) {
                        item {
                            JournalsErrorCard(
                                message = state.errorMessage,
                                retryAfterSeconds =
                                    state.retryAfterSeconds,
                                onRetry = onRetry
                            )
                        }
                    }

                    if (state.isLoadingMore) {

                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        if (compact) 8.dp else 16.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                    } else if (
                        state.hasMore &&
                        state.errorMessage == null
                    ) {

                        item {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = canRequest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Загрузить ещё")
                            }
                        }
                    }
                }
            }
        }
    }


    // Диалог настройки фильтрации журналов

    if (showFilters) {

        JournalFiltersDialog(
            filters = state.filters,

            onDismiss = {
                showFilters = false
            },

            onApply = {
                showFilters = false
                onApplyFilters(it)
            }
        )
    }
}


// Панель управления в стандартном режиме

@Composable
private fun JournalsToolbar(
    state: JournalsUiState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onResetSearch: () -> Unit,
    onOpenFilters: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    canRequest: Boolean,
    canRefresh: Boolean
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),

        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = "Журналы",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f)
        )

        TextButton(onClick = onOpenSettings) {
            Text("Настройки")
        }
    }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        JournalSearchField(
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            onSearch = onSearch,
            onResetSearch = onResetSearch,
            canRequest = canRequest,
            compact = false,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Button(
                onClick = onSearch,
                enabled = canRequest,
                modifier = Modifier.weight(1f)
            ) {
                Text("Найти")
            }

            OutlinedButton(
                onClick = onOpenFilters,
                enabled = canRequest,
                modifier = Modifier.weight(1f)
            ) {
                Text("Фильтры")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = "Найдено: ${state.total}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = onRefresh,
                enabled = canRefresh
            ) {
                Text("Обновить")
            }
        }
    }
}


// Компактная панель управления для экранов
// с ограниченной доступной высотой

@Composable
private fun CompactJournalsToolbar(
    state: JournalsUiState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onResetSearch: () -> Unit,
    onOpenFilters: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    canRequest: Boolean,
    canRefresh: Boolean
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 12.dp,
                vertical = 4.dp
            ),

        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {

            Column(
                modifier = Modifier.padding(end = 4.dp)
            ) {

                Text(
                    text = "Журналы",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Найдено: ${state.total}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            JournalSearchField(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onSearch = onSearch,
                onResetSearch = onResetSearch,
                canRequest = canRequest,
                compact = true,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = onSearch,
                enabled = canRequest,
                contentPadding = PaddingValues(
                    horizontal = 8.dp
                )
            ) {
                Text("Найти")
            }

            TextButton(
                onClick = onOpenFilters,
                enabled = canRequest,
                contentPadding = PaddingValues(
                    horizontal = 8.dp
                )
            ) {
                Text("Фильтры")
            }

            TextButton(
                onClick = onRefresh,
                enabled = canRefresh,
                contentPadding = PaddingValues(
                    horizontal = 8.dp
                )
            ) {
                Text("Обновить")
            }

            TextButton(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(
                    horizontal = 8.dp
                )
            ) {
                Text("Настройки")
            }
        }
    }
}


// Общее поле поиска для стандартного
// и компактного режимов отображения

@Composable
private fun JournalSearchField(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onResetSearch: () -> Unit,
    canRequest: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {

    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,

        modifier = modifier,

        label = if (compact) {
            null
        } else {
            { Text("Поиск журналов") }
        },

        placeholder = {
            Text(
                text = if (compact) {
                    "Поиск журналов"
                } else {
                    "Группа или дисциплина"
                },

                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },

        singleLine = true,

        shape = RoundedCornerShape(12.dp),

        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Search
        ),

        keyboardActions = KeyboardActions(
            onSearch = { onSearch() }
        ),

        trailingIcon = if (
            !compact || searchQuery.isNotEmpty()
        ) {
            {
                TextButton(
                    onClick = onResetSearch,

                    enabled = canRequest &&
                            searchQuery.isNotEmpty(),

                    contentPadding = PaddingValues(
                        horizontal = 8.dp
                    )
                ) {
                    Text("Сброс")
                }
            }
        } else {
            null
        }
    )
}


// Карточка учебного журнала в стандартном режиме

@Composable
private fun JournalCard(
    journal: Journal,
    onClick: () -> Unit
) {

    val isActive =
        journal.isActive && journal.groupIsActive

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(16.dp),

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = journal.groupName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )

                JournalActivityLabel(isActive)
            }

            if (!journal.subjectCode.isNullOrBlank()) {

                Text(
                    text = journal.subjectCode,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = journal.subjectName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${journal.courseNumber} курс · " +
                        "${journal.semester} семестр",

                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "${journal.yearName} учебный год",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                Column {

                    Text(
                        text = "Студенты",
                        style = MaterialTheme.typography.labelSmall
                    )

                    Text(
                        text = journal.studentsCount.toString(),
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Column {

                    Text(
                        text = "Темы",
                        style = MaterialTheme.typography.labelSmall
                    )

                    Text(
                        text = journal.topicsCount.toString(),
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Text(
                    text = "Открыть →",
                    modifier = Modifier.align(
                        Alignment.CenterVertically
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}


// Компактная карточка учебного журнала
// с сокращёнными отступами и общей строкой статистики

@Composable
private fun CompactJournalCard(
    journal: Journal,
    onClick: () -> Unit
) {

    val isActive =
        journal.isActive && journal.groupIsActive

    val groupTitle = if (
        journal.subjectCode.isNullOrBlank()
    ) {
        journal.groupName
    } else {
        "${journal.groupName} · ${journal.subjectCode}"
    }

    Card(
        onClick = onClick,

        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(12.dp),

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {

        Column(
            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = 8.dp
            ),

            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = groupTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                JournalActivityLabel(isActive)
            }

            Text(
                text = journal.subjectName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${journal.courseNumber} курс · " +
                        "${journal.semester} семестр · " +
                        "${journal.yearName} учебный год",

                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                Text(
                    text = "Студенты: ${journal.studentsCount}",
                    style = MaterialTheme.typography.labelMedium
                )

                Text(
                    text = "Темы: ${journal.topicsCount}",
                    style = MaterialTheme.typography.labelMedium
                )

                Spacer(Modifier.weight(1f))

                Text(
                    text = "Открыть →",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}


// Общее цветовое обозначение активности журнала

@Composable
private fun JournalActivityLabel(
    isActive: Boolean
) {

    Surface(
        shape = RoundedCornerShape(8.dp),

        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },

        contentColor = if (isActive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    ) {

        Text(
            text = if (isActive) {
                "Активный"
            } else {
                "Неактивный"
            },

            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = 4.dp
            ),

            style = MaterialTheme.typography.labelSmall
        )
    }
}


// Отображение ошибок и ограничений повторных запросов

@Composable
private fun JournalsErrorCard(
    message: String,
    retryAfterSeconds: Long,
    onRetry: () -> Unit
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(12.dp),

        color = MaterialTheme.colorScheme.errorContainer,

        contentColor =
            MaterialTheme.colorScheme.onErrorContainer
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium
            )

            Button(
                onClick = onRetry,
                enabled = retryAfterSeconds == 0L,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    text = if (retryAfterSeconds > 0) {
                        "Повторить через $retryAfterSeconds сек."
                    } else {
                        "Повторить попытку"
                    }
                )
            }
        }
    }
}


// Настройка фильтрации по учебному периоду
// и активности журналов

@Composable
private fun JournalFiltersDialog(
    filters: JournalFilters,
    onDismiss: () -> Unit,
    onApply: (JournalFilters) -> Unit
) {

    var courseNumber by remember {
        mutableStateOf(filters.courseNumber.orEmpty())
    }

    var semester by remember {
        mutableStateOf(filters.semester.orEmpty())
    }

    var isActive by remember {
        mutableStateOf(filters.isActive)
    }

    AlertDialog(
        onDismissRequest = onDismiss,

        title = {
            Text("Фильтры журналов")
        },

        text = {

            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()
                ),

                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                OutlinedTextField(
                    value = courseNumber,

                    onValueChange = {
                        courseNumber = it.take(64)
                    },

                    label = { Text("Курс") },

                    placeholder = {
                        Text("Например, 1 или 1-2")
                    },

                    singleLine = true,

                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = semester,

                    onValueChange = {
                        semester = it.take(64)
                    },

                    label = { Text("Семестр") },

                    placeholder = {
                        Text("Например, 1-2")
                    },

                    singleLine = true,

                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Активность",
                    style = MaterialTheme.typography.titleSmall
                )

                listOf(
                    null to "Все журналы",
                    true to "Активные",
                    false to "Неактивные"
                ).forEach { (value, label) ->

                    FilterChip(
                        selected = isActive == value,
                        onClick = { isActive = value },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                TextButton(
                    onClick = {
                        courseNumber = ""
                        semester = ""
                        isActive = null
                    }
                ) {
                    Text("Сбросить фильтры")
                }
            }
        },

        confirmButton = {

            Button(
                onClick = {

                    onApply(
                        filters.copy(
                            courseNumber = courseNumber
                                .trim()
                                .takeIf { it.isNotEmpty() },

                            semester = semester
                                .trim()
                                .takeIf { it.isNotEmpty() },

                            isActive = isActive
                        )
                    )
                }
            ) {
                Text("Применить")
            }
        },

        dismissButton = {

            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}