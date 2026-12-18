package ru.xrfoxyxr.journal_mobile.update

sealed interface UpdateState {

    // Ожидание проверки
    data object Idle : UpdateState

    // Проверка наличия обновлений
    data object Checking : UpdateState

    // Установлена актуальная версия
    data object UpToDate : UpdateState

    // Доступна новая версия
    data class Available(
        val info: UpdateInfo
    ) : UpdateState

    // Скачивание обновления
    data class Downloading(
        val info: UpdateInfo,
        val downloadedBytes: Long
    ) : UpdateState {

        val totalBytes: Long
            get() = info.sizeBytes

        val progress: Float
            get() = if (totalBytes > 0) {
                (downloadedBytes.toDouble() / totalBytes)
                    .coerceIn(0.0, 1.0)
                    .toFloat()
            } else {
                0f
            }

        val percent: Int
            get() = (progress * 100).toInt()
    }

    // Проверка скачанного APK
    data class Verifying(
        val info: UpdateInfo
    ) : UpdateState

    // Обновление готово к установке
    data class ReadyToInstall(
        val info: UpdateInfo
    ) : UpdateState

    // Требуется разрешение на установку приложений
    data class InstallPermissionRequired(
        val info: UpdateInfo
    ) : UpdateState

    // Ошибка обновления
    data class Error(
        val message: String,
        val info: UpdateInfo? = null
    ) : UpdateState
}