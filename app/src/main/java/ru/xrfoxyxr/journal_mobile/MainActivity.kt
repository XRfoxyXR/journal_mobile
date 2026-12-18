package ru.xrfoxyxr.journal_mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ru.xrfoxyxr.journal_mobile.api.AuthRepository
import ru.xrfoxyxr.journal_mobile.api.JournalRepository
import ru.xrfoxyxr.journal_mobile.api.GradeRepository
import ru.xrfoxyxr.journal_mobile.navigation.JournalNavHost
import ru.xrfoxyxr.journal_mobile.screens.auth.AuthUiState
import ru.xrfoxyxr.journal_mobile.screens.auth.LoginScreen
import ru.xrfoxyxr.journal_mobile.screens.auth.LoginViewModel
import ru.xrfoxyxr.journal_mobile.storage.TokenStorage
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage
import ru.xrfoxyxr.journal_mobile.ui.theme.AppThemeHost
import ru.xrfoxyxr.journal_mobile.update.UpdateDialog
import ru.xrfoxyxr.journal_mobile.update.UpdateViewModel


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()


        // Инициализация хранилищ

        val tokenStorage =
            TokenStorage(applicationContext)

        val preferencesStorage =
            PreferencesStorage(applicationContext)


        // Инициализация сетевых репозиториев

        val journalRepository =
            JournalRepository(tokenStorage)

        val gradeRepository =
            GradeRepository(tokenStorage)


        // Создание ViewModel авторизации

        val factory = viewModelFactory {

            initializer {

                LoginViewModel(
                    authRepository = AuthRepository(tokenStorage)
                )
            }
        }

        val loginViewModel = ViewModelProvider(
            this,
            factory
        )[LoginViewModel::class.java]


        // Создание ViewModel обновлений

        val updateViewModel = ViewModelProvider(
            this
        )[UpdateViewModel::class.java]


        // Формирование корневого интерфейса

        setContent {

            // Автоматическая проверка обновлений

            LaunchedEffect(updateViewModel) {

                updateViewModel.checkForUpdate()
            }

            AppThemeHost(
                preferencesStorage = preferencesStorage
            ) { darkTheme ->


                // Настройка цвета системных иконок Android

                SideEffect {

                    val controller =
                        WindowCompat.getInsetsController(
                            window,
                            window.decorView
                        )

                    controller.isAppearanceLightStatusBars =
                        !darkTheme

                    controller.isAppearanceLightNavigationBars =
                        !darkTheme
                }


                // Основной контейнер приложения

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {

                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {

                        // Основной интерфейс журнала

                        JournalApp(

                            loginViewModel = loginViewModel,

                            journalRepository = journalRepository,

                            gradeRepository = gradeRepository,

                            preferencesStorage = preferencesStorage,

                            // Ручная проверка обновлений

                            onCheckUpdates = {

                                updateViewModel.checkForUpdate(
                                    manual = true
                                )
                            }
                        )


                        // Глобальное окно обновлений

                        UpdateDialog(
                            viewModel = updateViewModel
                        )
                    }
                }
            }
        }
    }
}


// ==================================================
// Управление корневым интерфейсом, авторизацией
// и навигацией между разделами приложения
// ==================================================

@Composable
private fun JournalApp(
    loginViewModel: LoginViewModel,
    journalRepository: JournalRepository,
    gradeRepository: GradeRepository,
    preferencesStorage: PreferencesStorage,
    onCheckUpdates: () -> Unit
) {

    val uiState by loginViewModel.uiState
        .collectAsStateWithLifecycle()

    when (val state = uiState) {


        // Восстановление сохранённого сеанса

        AuthUiState.Restoring -> {

            SessionStatusScreen(
                title = "Journal",
                message = "Проверка сохранённого сеанса...",
                isLoading = true
            )
        }


        // Пользователь не авторизован

        is AuthUiState.SignedOut -> {

            LoginScreen(
                onLogin = loginViewModel::login,
                isLoading = state.isLoading,
                errorMessage = state.message,
                retryAfterSeconds = state.retryAfterSeconds,
                onClearMessage = loginViewModel::clearMessage
            )
        }


        // Пользователь авторизован

        is AuthUiState.SignedIn -> {

            key(state.user.id) {

                JournalNavHost(

                    user = state.user,

                    repository = journalRepository,

                    gradeRepository = gradeRepository,

                    preferencesStorage = preferencesStorage,

                    onLogout = loginViewModel::logout,

                    onSessionIssue = {
                        loginViewModel.revalidateSession()
                    },

                    onCheckUpdates = onCheckUpdates
                )
            }
        }


        // Ошибка восстановления пользовательского сеанса

        is AuthUiState.RestoreError -> {

            val message = if (
                state.retryAfterSeconds > 0
            ) {

                "${state.message}\n\n" +
                        "Повторите попытку через " +
                        "${state.retryAfterSeconds} сек."

            } else {

                state.message
            }

            SessionStatusScreen(

                title = "Не удалось восстановить сеанс",

                message = message,

                isError = true,

                primaryButtonText = "Повторить попытку",

                primaryButtonEnabled =
                    state.retryAfterSeconds == 0L,

                onPrimaryAction =
                    loginViewModel::retryRestore,

                secondaryButtonText = if (
                    state.canResetSession
                ) {

                    "Сбросить сеанс"

                } else {

                    null
                },

                onSecondaryAction =
                    loginViewModel::logout
            )
        }


        // Выполняется выход из аккаунта

        AuthUiState.SigningOut -> {

            SessionStatusScreen(
                title = "Завершение сеанса",
                message = "Выполняется выход из аккаунта...",
                isLoading = true
            )
        }


        // Ошибка завершения пользовательского сеанса

        is AuthUiState.LogoutError -> {

            SessionStatusScreen(
                title = "Ошибка завершения сеанса",
                message = state.message,
                isError = true,
                primaryButtonText = "Повторить попытку",
                onPrimaryAction = loginViewModel::logout
            )
        }
    }
}


// ==================================================
// Общий интерфейс состояний загрузки, управления
// пользовательским сеансом и восстановления после ошибок
// ==================================================

@Composable
private fun SessionStatusScreen(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isError: Boolean = false,
    primaryButtonText: String? = null,
    primaryButtonEnabled: Boolean = true,
    onPrimaryAction: () -> Unit = {},
    secondaryButtonText: String? = null,
    onSecondaryAction: () -> Unit = {}
) {

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {

        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {


            // Индикатор загрузки

            if (isLoading) {

                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp
                )

                Spacer(
                    modifier = Modifier.height(24.dp)
                )
            }


            // Заголовок состояния

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,

                color = if (isError) {

                    MaterialTheme.colorScheme.error

                } else {

                    MaterialTheme.colorScheme.onBackground
                },

                textAlign = TextAlign.Center
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )


            // Описание текущего состояния

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )


            // Основное действие

            if (
                !isLoading &&
                primaryButtonText != null
            ) {

                Spacer(
                    modifier = Modifier.height(32.dp)
                )

                Button(
                    onClick = onPrimaryAction,
                    enabled = primaryButtonEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {

                    Text(primaryButtonText)
                }
            }


            // Дополнительное действие

            if (
                !isLoading &&
                secondaryButtonText != null
            ) {

                Spacer(
                    modifier = Modifier.height(12.dp)
                )

                OutlinedButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {

                    Text(secondaryButtonText)
                }
            }
        }
    }
}