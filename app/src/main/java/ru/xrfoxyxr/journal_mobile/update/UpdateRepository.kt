package ru.xrfoxyxr.journal_mobile.update

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

class UpdateRepository(
    private val api: UpdateApi = UpdateApiClient.api
) {

    companion object {

        private const val UPDATE_HOST = "files.xrfoxyxr.ru"

        // Максимальный допустимый размер APK — 512 МиБ
        private const val MAX_APK_SIZE_BYTES = 512L * 1024 * 1024

        private val SHA256_PATTERN = Regex("^[a-fA-F0-9]{64}$")

        private val APK_PATH_PATTERN = Regex(
            "^/journal/android/releases/journal-[a-zA-Z0-9._-]+\\.apk$"
        )
    }

    // Проверка наличия обновления
    suspend fun checkForUpdate(
        currentVersionCode: Long
    ): UpdateInfo? {

        val response = api.getVersion()

        if (!response.isSuccessful) {
            response.errorBody()?.close()

            throw IOException(
                "Сервер обновлений вернул ошибку: ${response.code()}"
            )
        }

        val updateInfo = response.body()
            ?: throw IOException(
                "Сервер вернул пустой ответ"
            )

        validateUpdateInfo(updateInfo)

        // Возвращаем обновление, только если версия новее установленной
        return if (updateInfo.versionCode > currentVersionCode) {
            updateInfo
        } else {
            null
        }
    }

    // Проверка корректности информации об обновлении
    private fun validateUpdateInfo(info: UpdateInfo) {

        if (info.versionCode <= 0) {
            throw IOException("Некорректный код версии")
        }

        if (info.versionName.isBlank()) {
            throw IOException("Некорректное название версии")
        }

        if (info.sizeBytes <= 0 ||
            info.sizeBytes > MAX_APK_SIZE_BYTES
        ) {
            throw IOException("Недопустимый размер обновления")
        }

        if (!SHA256_PATTERN.matches(info.sha256)) {
            throw IOException("Некорректная контрольная сумма SHA-256")
        }

        val url = info.downloadUrl.toHttpUrlOrNull()
            ?: throw IOException("Некорректный адрес обновления")

        if (url.scheme != "https") {
            throw IOException("Обновление должно скачиваться через HTTPS")
        }

        if (url.host != UPDATE_HOST || url.port != 443) {
            throw IOException("Недоверенный сервер обновлений")
        }

        if (url.username.isNotEmpty() ||
            url.password.isNotEmpty() ||
            url.query != null ||
            url.fragment != null
        ) {
            throw IOException("Недопустимый адрес обновления")
        }

        if (!APK_PATH_PATTERN.matches(url.encodedPath)) {
            throw IOException("Недопустимый путь к файлу обновления")
        }
    }
}