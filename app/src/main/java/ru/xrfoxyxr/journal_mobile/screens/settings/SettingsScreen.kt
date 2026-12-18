package ru.xrfoxyxr.journal_mobile.screens.settings

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.xrfoxyxr.journal_mobile.models.AuthUser
import ru.xrfoxyxr.journal_mobile.ui.theme.ThemeSettingsCard


// Основной интерфейс настроек приложения

@Composable
fun SettingsScreen(
    user: AuthUser,
    state: SettingsUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onResetPersonalization: () -> Unit,
    onRetry: () -> Unit,
    onClearResetError: () -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {

    var showResetConfirmation by remember {
        mutableStateOf(false)
    }

    var showLogoutConfirmation by remember {
        mutableStateOf(false)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {

        // Верхняя панель

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            TextButton(
                onClick = onBack,
                enabled = !state.isResetting
            ) {
                Text("Назад")
            }

            Text(
                text = "Настройки",
                style = MaterialTheme.typography.titleLarge
            )
        }

        HorizontalDivider()


        // Содержимое экрана настроек

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            // Информация об аккаунте

            SettingsSection(title = "Аккаунт") {

                AccountSettings(
                    user = user
                )
            }


            // Управление темой приложения

            SettingsSection(title = "Оформление") {

                ThemeSettingsCard()
            }


            // Персонализация студента

            SettingsSection(title = "Персонализация") {

                PersonalizationSettings(
                    state = state,

                    onReset = {
                        onClearResetError()
                        showResetConfirmation = true
                    },

                    onRetry = onRetry
                )
            }


            // Информация о приложении и обновления

            SettingsSection(title = "Приложение") {

                ApplicationSettings(
                    onCheckUpdates = onCheckUpdates,
                    enabled = !state.isResetting
                )
            }


            // Управление пользовательским аккаунтом

            SettingsSection(
                title = "Управление аккаунтом"
            ) {

                OutlinedButton(
                    onClick = {
                        showLogoutConfirmation = true
                    },
                    enabled = !state.isResetting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Выйти из аккаунта")
                }
            }
        }
    }


    // Подтверждение сброса персонализации

    if (showResetConfirmation) {

        AlertDialog(
            onDismissRequest = {
                showResetConfirmation = false
            },

            title = {
                Text("Сбросить профиль?")
            },

            text = {
                Text(
                    "Выбранный профиль студента будет сброшен. " +
                            "Вы сможете выбрать себя заново в журнале. " +
                            "Оценки и права доступа не изменятся."
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        showResetConfirmation = false
                        onResetPersonalization()
                    }
                ) {
                    Text("Сбросить")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showResetConfirmation = false
                    }
                ) {
                    Text("Отмена")
                }
            }
        )
    }


    // Подтверждение выхода из аккаунта

    if (showLogoutConfirmation) {

        AlertDialog(
            onDismissRequest = {
                showLogoutConfirmation = false
            },

            title = {
                Text("Выйти из аккаунта?")
            },

            text = {
                Text(
                    "Для повторного входа потребуется " +
                            "код доступа к журналу."
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        showLogoutConfirmation = false
                        onLogout()
                    }
                ) {
                    Text(
                        text = "Выйти",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showLogoutConfirmation = false
                    }
                ) {
                    Text("Отмена")
                }
            }
        )
    }
}


// ==================================================
// Информация о текущем аккаунте
// ==================================================

@Composable
private fun AccountSettings(
    user: AuthUser
) {

    val roleName = when {

        "assistant" in user.roles -> "Ассистент"

        "group" in user.roles -> "Групповой аккаунт"

        else -> "Пользователь"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {

            Text(
                text = user.name,
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = roleName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


// ==================================================
// Управление выбранным профилем студента
// ==================================================

@Composable
private fun PersonalizationSettings(
    state: SettingsUiState,
    onReset: () -> Unit,
    onRetry: () -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = "Профиль студента",
                style = MaterialTheme.typography.titleMedium
            )

            when {

                // Загрузка настроек персонализации

                state.isLoading -> {

                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Загрузка настроек...",
                        style = MaterialTheme.typography.bodySmall
                    )
                }


                // Ошибка загрузки настроек

                state.loadError != null -> {

                    Text(
                        text = state.loadError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Повторить попытку")
                    }
                }


                // Профиль студента выбран

                state.hasSelectedStudent -> {

                    Text(
                        text = "Профиль выбран",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = "В доступных журналах вашей группы " +
                                "можно быстро открыть собственные оценки.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()

                    if (state.isResetting) {

                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedButton(
                        onClick = onReset,
                        enabled = !state.isResetting,
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text(
                            if (state.isResetting) {
                                "Сброс профиля..."
                            } else {
                                "Сбросить выбранный профиль"
                            }
                        )
                    }
                }


                // Профиль студента не выбран

                else -> {

                    Text(
                        text = "Профиль не выбран",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Text(
                        text = "Откройте журнал успеваемости и нажмите " +
                                "«Выбрать себя», чтобы настроить быстрый " +
                                "доступ к собственным оценкам.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }


            // Ошибка изменения персонализации

            state.resetError?.let { message ->

                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}


// ==================================================
// Информация о приложении и обновления
// ==================================================

@Composable
private fun ApplicationSettings(
    onCheckUpdates: () -> Unit,
    enabled: Boolean
) {

    val context = LocalContext.current

    val versionName = remember(context) {
        getInstalledVersionName(context)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceContainer
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = "Journal",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = "Версия $versionName",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            OutlinedButton(
                onClick = onCheckUpdates,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text("Проверить обновления")
            }
        }
    }
}


// Получение фактической версии установленного приложения

@Suppress("DEPRECATION")
private fun getInstalledVersionName(
    context: Context
): String {

    return context.packageManager.getPackageInfo(
        context.packageName,
        0
    ).versionName ?: "Неизвестна"
}


// ==================================================
// Общий контейнер разделов настроек
// ==================================================

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        content()
    }
}