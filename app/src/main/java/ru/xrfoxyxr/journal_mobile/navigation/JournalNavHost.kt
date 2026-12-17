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
    onLogout: () -> Unit,
    onSessionIssue: (JournalSessionIssue) -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()

    val sessionIssueHandler by rememberUpdatedState(onSessionIssue)

    val journalsFactory = remember(repository) {
        viewModelFactory {
            initializer {
                JournalsViewModel(repository)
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

                PlaceholderScreen(
                    title = "Ошибка",
                    message = "Некорректный идентификатор журнала",
                    onBack = {
                        navController.popBackStack()
                    }
                )

            } else {

                val gradesFactory = remember(
                    journalId,
                    gradeRepository
                ) {
                    viewModelFactory {
                        initializer {
                            GradesViewModel(
                                journalId = journalId,
                                repository = gradeRepository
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
                    onClearSelectedStudent = vm::clearSelectedStudent
                )
            }
        }


        // Настройки приложения и управление аккаунтом

        composable(JournalRoutes.SETTINGS) {

            PlaceholderScreen(
                title = "Настройки",
                message = user.name,

                onBack = {
                    navController.popBackStack()
                },

                onLogout = {
                    closeNavigation()
                    onLogout()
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


// Временный интерфейс нереализованных разделов
// и обработки некорректных маршрутов

@Composable
private fun PlaceholderScreen(
    title: String,
    message: String,
    onBack: () -> Unit,
    onLogout: (() -> Unit)? = null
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
                text = title,
                style = MaterialTheme.typography.headlineMedium
            )

            Text(
                text = message,
                textAlign = TextAlign.Center
            )

            if (onLogout != null) {

                Button(
                    onClick = onLogout,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Выйти из аккаунта")
                }
            }

            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Назад")
            }
        }
    }
}