package ru.xrfoxyxr.journal_mobile.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

class UpdateInstaller(context: Context) {

    private val appContext = context.applicationContext

    companion object {

        private const val APK_MIME_TYPE =
            "application/vnd.android.package-archive"

    }

    // Проверка разрешения на установку приложений
    fun canInstallPackages(): Boolean {
        return appContext.packageManager
            .canRequestPackageInstalls()
    }

    // Открытие настроек разрешения на установку
    fun createPermissionIntent(): Intent {

        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.fromParts(
                "package",
                appContext.packageName,
                null
            )
        )
    }

    // Формирование запроса к системному установщику
    fun createInstallIntent(file: File): Intent {

        if (!canInstallPackages()) {
            throw SecurityException(
                "Нет разрешения на установку обновлений"
            )
        }

        val directory = File(
            appContext.cacheDir,
            "updates"
        ).canonicalFile

        val apkFile = file.canonicalFile

        // Проверка расположения APK
        if (
            apkFile.parentFile != directory ||
            !apkFile.name.endsWith(".apk")
        ) {
            throw IOException(
                "Недопустимый путь к файлу обновления"
            )
        }

        if (!apkFile.exists() || !apkFile.isFile) {
            throw IOException(
                "Файл обновления не найден"
            )
        }

        // Создание защищённого URI
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.updateprovider",
            apkFile
        )

        // Передача APK системному установщику
        return Intent(Intent.ACTION_VIEW).apply {

            setDataAndType(uri, APK_MIME_TYPE)

            clipData = ClipData.newRawUri(
                "Journal update",
                uri
            )

            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }
}

// Провайдер файлов обновления
class UpdateFileProvider : FileProvider()