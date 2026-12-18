package ru.xrfoxyxr.journal_mobile.update

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

@Composable
fun UpdateDialog(
    viewModel: UpdateViewModel
) {

    val state by viewModel.state.collectAsStateWithLifecycle()


    // ==================================================
    // Обработка системных окон Android
    // ==================================================

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onPermissionResult()
    }

    val installLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Если пользователь вернулся из установщика,
        // оставляем возможность повторной установки.
    }


    val currentState = state

    // В состоянии ожидания окно не отображается
    if (currentState == UpdateState.Idle) {
        return
    }


    // ==================================================
    // Заголовок окна
    // ==================================================

    val title = when (currentState) {

        UpdateState.Idle -> return

        UpdateState.Checking -> "Проверка обновлений"

        UpdateState.UpToDate -> "Обновление не требуется"

        is UpdateState.Available -> "Доступно обновление"

        is UpdateState.Downloading -> "Скачивание обновления"

        is UpdateState.Verifying -> "Проверка обновления"

        is UpdateState.ReadyToInstall -> "Обновление готово"

        is UpdateState.InstallPermissionRequired ->
            "Требуется разрешение"

        is UpdateState.Error -> "Ошибка обновления"
    }

    // Запрещаем случайное закрытие во время скачивания
    // и проверки файла
    val isBusy =
        currentState is UpdateState.Downloading ||
                currentState is UpdateState.Verifying


    // ==================================================
    // Окно обновления
    // ==================================================

    AlertDialog(

        onDismissRequest = {

            if (!isBusy) {
                viewModel.dismiss()
            }
        },

        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        ),

        title = {

            Text(text = title)
        },

        text = {

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                when (currentState) {

                    // Проверка наличия обновлений
                    UpdateState.Checking -> {

                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }


                    // Установлена последняя версия
                    UpdateState.UpToDate -> {

                        Text(
                            text = "У вас установлена актуальная версия Journal."
                        )
                    }


                    // Доступна новая версия
                    is UpdateState.Available -> {

                        Text(
                            text = "Journal ${currentState.info.versionName}",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "Размер: ${
                                formatUpdateSize(currentState.info.sizeBytes)
                            }"
                        )
                    }


                    // Скачивание APK
                    is UpdateState.Downloading -> {

                        Text(
                            text = "Journal ${currentState.info.versionName}"
                        )

                        LinearProgressIndicator(
                            progress = {
                                currentState.progress
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.SpaceBetween
                        ) {

                            Text(
                                text = "${
                                    formatUpdateSize(
                                        currentState.downloadedBytes
                                    )
                                } / ${
                                    formatUpdateSize(
                                        currentState.totalBytes
                                    )
                                }",
                                style = MaterialTheme.typography.bodySmall
                            )

                            Text(
                                text = "${currentState.percent}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }


                    // Проверка целостности и подписи
                    is UpdateState.Verifying -> {

                        Text(
                            text = "Проверяем целостность и подпись обновления..."
                        )

                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }


                    // APK готов к установке
                    is UpdateState.ReadyToInstall -> {

                        Text(
                            text = "Journal ${currentState.info.versionName}"
                        )

                        Text(
                            text = "Обновление скачано и прошло проверку."
                        )
                    }


                    // Требуется разрешение Android
                    is UpdateState.InstallPermissionRequired -> {

                        Text(
                            text = "Разрешите Journal устанавливать обновления в настройках Android."
                        )
                    }


                    // Ошибка обновления
                    is UpdateState.Error -> {

                        Text(
                            text = currentState.message
                        )
                    }

                    UpdateState.Idle -> Unit
                }
            }
        },


        // ==================================================
        // Основные действия
        // ==================================================

        confirmButton = {

            when (currentState) {

                UpdateState.Checking -> {

                    TextButton(
                        onClick = viewModel::dismiss
                    ) {

                        Text("Отмена")
                    }
                }


                UpdateState.UpToDate -> {

                    Button(
                        onClick = viewModel::dismiss
                    ) {

                        Text("OK")
                    }
                }


                is UpdateState.Available -> {

                    Button(
                        onClick = viewModel::downloadUpdate
                    ) {

                        Text("Скачать")
                    }
                }


                is UpdateState.Downloading,
                is UpdateState.Verifying -> {

                    TextButton(
                        onClick = viewModel::cancelDownload
                    ) {

                        Text("Отмена")
                    }
                }


                is UpdateState.ReadyToInstall -> {

                    Button(

                        onClick = {

                            val intent =
                                viewModel.prepareInstallation()

                            if (intent != null) {

                                try {

                                    installLauncher.launch(intent)

                                } catch (_: Exception) {

                                    viewModel.onLaunchError(
                                        "Не удалось открыть установщик Android"
                                    )
                                }
                            }
                        }

                    ) {

                        Text("Установить")
                    }
                }


                is UpdateState.InstallPermissionRequired -> {

                    Button(

                        onClick = {

                            try {

                                permissionLauncher.launch(
                                    viewModel.getPermissionIntent()
                                )

                            } catch (_: Exception) {

                                viewModel.onLaunchError(
                                    "Не удалось открыть настройки Android"
                                )
                            }
                        }

                    ) {

                        Text("Настройки")
                    }
                }


                is UpdateState.Error -> {

                    Button(
                        onClick = viewModel::retry
                    ) {

                        Text("Повторить")
                    }
                }

                UpdateState.Idle -> Unit
            }
        },


        // ==================================================
        // Дополнительные действия
        // ==================================================

        dismissButton = {

            when (currentState) {

                is UpdateState.Available,
                is UpdateState.ReadyToInstall,
                is UpdateState.InstallPermissionRequired -> {

                    TextButton(
                        onClick = viewModel::dismiss
                    ) {

                        Text("Позже")
                    }
                }

                is UpdateState.Error -> {

                    TextButton(
                        onClick = viewModel::dismiss
                    ) {

                        Text("Закрыть")
                    }
                }

                else -> Unit
            }
        }
    )
}


// ==================================================
// Форматирование размера файла
// ==================================================

private fun formatUpdateSize(bytes: Long): String {

    val mebibytes = bytes / (1024.0 * 1024.0)

    return String.format(
        Locale.getDefault(),
        "%.2f МиБ",
        mebibytes
    )
}