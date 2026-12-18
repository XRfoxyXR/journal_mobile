package ru.xrfoxyxr.journal_mobile.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.xrfoxyxr.journal_mobile.api.JournalRepository
import ru.xrfoxyxr.journal_mobile.api.GradeRepository
import ru.xrfoxyxr.journal_mobile.models.AuthUser
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalSessionIssue
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalsScreen
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalsViewModel
import ru.xrfoxyxr.journal_mobile.screens.grades.GradesScreen
import ru.xrfoxyxr.journal_mobile.screens.grades.GradesViewModel
import ru.xrfoxyxr.journal_mobile.screens.settings.SettingsScreen
import ru.xrfoxyxr.journal_mobile.screens.settings.SettingsViewModel
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage


// Маршруты авторизованной части приложения

object JournalRoutes {

    const val JOURNALS = "journals"
    const val GRADES = "grades/{journalId}"
    const val SETTINGS = "settings"

    fun grades(journalId: Long): String = "grades/$journalId"
}


// Управление навигацией, жизненным циклом экранов
// и состоянием пользовательского сеанса

@Composable
fun JournalNavHost(
    user: AuthUser,
    repository: JournalRepository,
    gradeRepository: GradeRepository,
    preferencesStorage: PreferencesStorage,
    onLogout: () -> Unit,
    onSessionIssue: (JournalSessionIssue) -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {

    val navController = rememberNavController()

    val currentEntry by navController.currentBackStackEntryAsState()

    val sessionIssueHandler by rememberUpdatedState(onSessionIssue)

    val checkUpdatesHandler by rememberUpdatedState(onCheckUpdates)

    val journalsFactory = remember(repository) {

        viewModelFactory {

            initializer {
                JournalsViewModel(repository)
            }
        }
    }

    val settingsFactory = remember(
        user.id,
        preferencesStorage
    ) {

        viewModelFactory {

            initializer {

                SettingsViewModel(
                    userId = user.id,
                    preferencesStorage = preferencesStorage
                )
            }
        }
    }

    val journalsEntry = remember(currentEntry) {

        if (currentEntry == null) {

            null

        } else {

            try {

                navController.getBackStackEntry(
                    JournalRoutes.JOURNALS
                )

            } catch (_: IllegalArgumentException) {

                null
            }
        }
    }

    val closeNavigation: () -> Unit = {

        navController.popBackStack(
            JournalRoutes.JOURNALS,
            inclusive = true
        )
    }

    NavHost(
        navController = navController,
        startDestination = JournalRoutes.JOURNALS,
        modifier = modifier.fillMaxSize()
    ) {

        // Список доступных учебных журналов

        composable(JournalRoutes.JOURNALS) { entry ->

            val vm: JournalsViewModel = viewModel(
                viewModelStoreOwner = entry,
                factory = journalsFactory
            )

            val state by vm.uiState
                .collectAsStateWithLifecycle()

            JournalsScreen(
                state = state,
                onSearch = vm::search,
                onApplyFilters = vm::applyFilters,
                onRefresh = vm::refresh,
                onLoadMore = vm::loadMore,
                onRetry = vm::retry,

                onJournalClick = { id ->

                    if (id > 0) {

                        navController.navigate(
                            JournalRoutes.grades(id)
                        ) {
                            launchSingleTop = true
                        }
                    }
                },

                onOpenSettings = {

                    navController.navigate(
                        JournalRoutes.SETTINGS
                    ) {
                        launchSingleTop = true
                    }
                }
            )
        }


        // Просмотр групповой и индивидуальной успеваемости

        composable(
            route = JournalRoutes.GRADES,
            arguments = listOf(
                navArgument("journalId") {
                    type = NavType.LongType
                }
            )
        ) { entry ->

            val journalId = entry.arguments
                ?.getLong("journalId") ?: 0L

            if (journalId <= 0) {

                InvalidRouteScreen(
                    message = "Некорректный идентификатор журнала",
                    onBack = {
                        navController.popBackStack()
                    }
                )

            } else {

                val gradesFactory = remember(
                    journalId,
                    gradeRepository,
                    user.id,
                    preferencesStorage
                ) {

                    viewModelFactory {

                        initializer {

                            GradesViewModel(
                                journalId = journalId,
                                repository = gradeRepository,
                                userId = user.id,
                                preferencesStorage = preferencesStorage
                            )
                        }
                    }
                }

                val vm: GradesViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = gradesFactory
                )

                val state by vm.uiState
                    .collectAsStateWithLifecycle()

                LaunchedEffect(vm, state.sessionIssue) {

                    state.sessionIssue?.let { issue ->

                        closeNavigation()

                        sessionIssueHandler(issue)
                    }
                }

                GradesScreen(
                    state = state,

                    onBack = {
                        navController.popBackStack()
                    },

                    onRefresh = vm::refresh,
                    onSearch = vm::search,

                    onSelectStudent = vm::selectStudent,
                    onClearSelectedStudent = vm::clearSelectedStudent,

                    onOpenMyGrades = vm::openMyGrades,
                    onOpenStudentSelection = vm::openStudentSelection,
                    onDismissStudentSelection = vm::dismissStudentSelection,
                    onSaveOwnStudent = vm::saveOwnStudent,
                    onRetryPersonalization = vm::retryPersonalization,

                    // Управление просмотром и редактированием оценок

                    onOpenGradeDetails = vm::openGradeDetails,
                    onDismissGradeDetails = vm::dismissGradeDetails,
                    onSaveGrade = vm::saveGrade,
                    onReloadGradeDetails = vm::reloadGradeDetails
                )
            }
        }


        // Настройки приложения, персонализация
        // и управление пользовательским аккаунтом

        composable(JournalRoutes.SETTINGS) { entry ->

            val vm: SettingsViewModel = viewModel(
                viewModelStoreOwner = entry,
                factory = settingsFactory
            )

            val state by vm.uiState
                .collectAsStateWithLifecycle()

            SettingsScreen(
                user = user,
                state = state,

                onBack = {
                    navController.popBackStack()
                },

                onLogout = {
                    closeNavigation()
                    onLogout()
                },

                onResetPersonalization = vm::resetPersonalization,
                onRetry = vm::retry,
                onClearResetError = vm::clearResetError,

                // Ручная проверка обновлений

                onCheckUpdates = {
                    checkUpdatesHandler()
                }
            )
        }
    }


    // Наблюдение за состоянием сеанса независимо
    // от открытого раздела приложения

    if (journalsEntry != null) {

        val vm: JournalsViewModel = viewModel(
            viewModelStoreOwner = journalsEntry,
            factory = journalsFactory
        )

        val state by vm.uiState
            .collectAsStateWithLifecycle()

        LaunchedEffect(vm, state.sessionIssue) {

            state.sessionIssue?.let { issue ->

                closeNavigation()

                sessionIssueHandler(issue)
            }
        }
    }
}


// Интерфейс обработки некорректных маршрутов

@Composable
private fun InvalidRouteScreen(
    message: String,
    onBack: () -> Unit
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Text(
                text = "Ошибка",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.error
            )

            Text(
                text = message,
                textAlign = TextAlign.Center
            )

            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Назад")
            }
        }
    }
}