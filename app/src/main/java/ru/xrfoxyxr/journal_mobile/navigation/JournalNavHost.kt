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
import ru.xrfoxyxr.journal_mobile.models.AuthUser
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalSessionIssue
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalsScreen
import ru.xrfoxyxr.journal_mobile.screens.journals.JournalsViewModel


// Маршруты авторизованной части приложения

object JournalRoutes {

    const val JOURNALS = "journals"
    const val GRADES = "grades/{journalId}"
    const val SETTINGS = "settings"

    fun grades(journalId: Long): String = "grades/$journalId"
}


// Навигация между экранами и управление состоянием сеанса

@Composable
fun JournalNavHost(
    user: AuthUser,
    repository: JournalRepository,
    onLogout: () -> Unit,
    onSessionIssue: (JournalSessionIssue) -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val sessionIssueHandler by rememberUpdatedState(onSessionIssue)

    val factory = remember(repository) {
        viewModelFactory {
            initializer {
                JournalsViewModel(repository)
            }
        }
    }

    val journalsEntry = remember(currentEntry) {
        if (currentEntry == null) null else {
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
        composable(JournalRoutes.JOURNALS) { entry ->

            val vm: JournalsViewModel = viewModel(
                viewModelStoreOwner = entry,
                factory = factory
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

        composable(
            route = JournalRoutes.GRADES,
            arguments = listOf(
                navArgument("journalId") {
                    type = NavType.LongType
                }
            )
        ) { entry ->

            val id = entry.arguments
                ?.getLong("journalId") ?: 0L

            PlaceholderScreen(
                title = "Успеваемость",

                message = if (id > 0) {
                    "Журнал №$id\nРаздел в разработке"
                } else {
                    "Некорректный идентификатор журнала"
                },

                onBack = {
                    navController.popBackStack()
                }
            )
        }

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


    // Наблюдение за сеансом независимо от открытого раздела

    if (journalsEntry != null) {

        val vm: JournalsViewModel = viewModel(
            viewModelStoreOwner = journalsEntry,
            factory = factory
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


// Временный интерфейс разделов до реализации их функциональности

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