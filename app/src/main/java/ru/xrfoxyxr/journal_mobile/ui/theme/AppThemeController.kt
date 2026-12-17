package ru.xrfoxyxr.journal_mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import ru.xrfoxyxr.journal_mobile.storage.AppThemeMode
import ru.xrfoxyxr.journal_mobile.storage.PreferencesStorage


// ==================================================
// Состояние управления оформлением
// ==================================================

private data class AppThemeSettings(

    val mode: AppThemeMode,

    val isLoading: Boolean,

    val isSaving: Boolean,

    val loadError: String?,

    val saveError: String?,

    val onSelect: (AppThemeMode) -> Unit,

    val onRetry: () -> Unit
)


// ==================================================
// Предоставление настроек оформления компонентам
// ==================================================

private val LocalAppThemeSettings =
    compositionLocalOf<AppThemeSettings?> {
        null
    }


// ==================================================
// Глобальное управление темой приложения
// ==================================================

@Composable
fun AppThemeHost(
    preferencesStorage: PreferencesStorage,
    content: @Composable (Boolean) -> Unit
) {

    // Выбранный режим оформления

    var mode by remember(preferencesStorage) {

        mutableStateOf(AppThemeMode.SYSTEM)
    }


    // Состояния загрузки и сохранения

    var isLoading by remember(preferencesStorage) {

        mutableStateOf(true)
    }

    var isSaving by remember(preferencesStorage) {

        mutableStateOf(false)
    }


    // Сообщения об ошибках

    var loadError by remember(preferencesStorage) {

        mutableStateOf<String?>(null)
    }

    var saveError by remember(preferencesStorage) {

        mutableStateOf<String?>(null)
    }


    // Идентификатор попытки загрузки настроек

    var readAttempt by remember(preferencesStorage) {

        mutableIntStateOf(0)
    }


    // Область выполнения операций сохранения.
    // Существует независимо от экрана настроек.

    val scope = rememberCoroutineScope()


    // ==================================================
    // Загрузка и наблюдение за настройкой темы
    // ==================================================

    LaunchedEffect(
        preferencesStorage,
        readAttempt
    ) {

        isLoading = true
        loadError = null

        try {

            preferencesStorage
                .observeThemeMode()
                .collect { savedMode ->

                    mode = savedMode

                    isLoading = false

                    loadError = null
                }

        } catch (error: CancellationException) {

            throw error

        } catch (error: Exception) {

            isLoading = false

            loadError =
                "Не удалось загрузить настройку темы"
        }
    }


    // ==================================================
    // Определение фактической темы приложения
    // ==================================================

    val systemDarkTheme = isSystemInDarkTheme()

    val darkTheme = when (mode) {

        AppThemeMode.SYSTEM -> systemDarkTheme

        AppThemeMode.LIGHT -> false

        AppThemeMode.DARK -> true
    }


    // ==================================================
    // Изменение выбранной темы
    // ==================================================

    val selectTheme: (AppThemeMode) -> Unit = { newMode ->

        if (
            !isLoading &&
            !isSaving &&
            loadError == null &&
            newMode != mode
        ) {

            isSaving = true

            saveError = null

            scope.launch {

                try {

                    // Сначала сохраняем настройку.
                    // После успешного сохранения
                    // применяем выбранный режим.

                    preferencesStorage.setThemeMode(
                        mode = newMode
                    )

                    mode = newMode

                } catch (error: CancellationException) {

                    throw error

                } catch (error: Exception) {

                    saveError =
                        "Не удалось сохранить выбранную тему"

                } finally {

                    isSaving = false
                }
            }
        }
    }


    // ==================================================
    // Повторная загрузка настроек после ошибки
    // ==================================================

    val retryLoad: () -> Unit = {

        if (!isLoading && !isSaving) {

            isLoading = true

            loadError = null

            readAttempt++
        }
    }


    // ==================================================
    // Формирование состояния настроек
    // ==================================================

    val settings = AppThemeSettings(

        mode = mode,

        isLoading = isLoading,

        isSaving = isSaving,

        loadError = loadError,

        saveError = saveError,

        onSelect = selectTheme,

        onRetry = retryLoad
    )


    // ==================================================
    // Применение темы ко всему приложению
    // ==================================================

    CompositionLocalProvider(

        LocalAppThemeSettings provides settings

    ) {

        Journal_mobileTheme(
            darkTheme = darkTheme
        ) {

            content(darkTheme)
        }
    }
}


// ==================================================
// Карточка настройки оформления
// ==================================================

@Composable
fun ThemeSettingsCard(
    modifier: Modifier = Modifier
) {

    val settings =
        LocalAppThemeSettings.current ?: return

    val canSelect =
        !settings.isLoading &&
                !settings.isSaving &&
                settings.loadError == null


    Card(

        modifier = modifier.fillMaxWidth(),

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

                text = "Тема приложения",

                style = MaterialTheme.typography.titleMedium
            )


            // Описание настройки

            Text(

                text = "Выберите предпочтительное оформление Journal.",

                style = MaterialTheme.typography.bodySmall,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )


            // Индикатор загрузки или сохранения

            if (
                settings.isLoading ||
                settings.isSaving
            ) {

                LinearProgressIndicator(

                    modifier = Modifier.fillMaxWidth()
                )
            }


            // Ошибка загрузки настройки

            settings.loadError?.let { message ->

                Text(

                    text = message,

                    style = MaterialTheme.typography.bodyMedium,

                    color = MaterialTheme.colorScheme.error
                )

                OutlinedButton(

                    onClick = settings.onRetry,

                    enabled = !settings.isLoading &&
                            !settings.isSaving,

                    modifier = Modifier.fillMaxWidth()

                ) {

                    Text("Повторить попытку")
                }
            }


            // ==================================================
            // Выбор режима оформления
            // ==================================================

            Column(

                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()

            ) {

                ThemeModeItem(

                    title = "Системная",

                    description = "Как в настройках Android",

                    selected =
                        settings.mode == AppThemeMode.SYSTEM,

                    enabled = canSelect,

                    onSelect = {

                        settings.onSelect(
                            AppThemeMode.SYSTEM
                        )
                    }
                )


                HorizontalDivider(

                    color =
                        MaterialTheme.colorScheme.outlineVariant
                )


                ThemeModeItem(

                    title = "Светлая",

                    description = "Всегда светлое оформление",

                    selected =
                        settings.mode == AppThemeMode.LIGHT,

                    enabled = canSelect,

                    onSelect = {

                        settings.onSelect(
                            AppThemeMode.LIGHT
                        )
                    }
                )


                HorizontalDivider(

                    color =
                        MaterialTheme.colorScheme.outlineVariant
                )


                ThemeModeItem(

                    title = "Тёмная",

                    description = "Всегда тёмное оформление",

                    selected =
                        settings.mode == AppThemeMode.DARK,

                    enabled = canSelect,

                    onSelect = {

                        settings.onSelect(
                            AppThemeMode.DARK
                        )
                    }
                )
            }


            // Ошибка сохранения настройки

            settings.saveError?.let { message ->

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
// Отдельный вариант оформления
// ==================================================

@Composable
private fun ThemeModeItem(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit
) {

    Row(

        modifier = Modifier

            .fillMaxWidth()

            .selectable(

                selected = selected,

                enabled = enabled,

                role = Role.RadioButton,

                onClick = onSelect
            )

            .heightIn(min = 64.dp)

            .padding(vertical = 10.dp),

        verticalAlignment = Alignment.CenterVertically,

        horizontalArrangement = Arrangement.spacedBy(12.dp)

    ) {

        Column(

            modifier = Modifier.weight(1f),

            verticalArrangement = Arrangement.spacedBy(4.dp)

        ) {

            Text(

                text = title,

                style = MaterialTheme.typography.bodyLarge
            )

            Text(

                text = description,

                style = MaterialTheme.typography.bodySmall,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }


        RadioButton(

            selected = selected,

            enabled = enabled,

            onClick = null
        )
    }
}