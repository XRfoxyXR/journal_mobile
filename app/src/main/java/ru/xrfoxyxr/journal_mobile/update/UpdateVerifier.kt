package ru.xrfoxyxr.journal_mobile.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class UpdateVerifier(context: Context) {

    private val appContext = context.applicationContext

    companion object {

        private const val BUFFER_SIZE = 64 * 1024

    }

    // Полная предварительная проверка обновления
    @Suppress("DEPRECATION")
    suspend fun verify(
        file: File,
        info: UpdateInfo
    ) = withContext(Dispatchers.IO) {

        currentCoroutineContext().ensureActive()

        // Проверка расположения файла
        val directory = File(
            appContext.cacheDir,
            "updates"
        ).canonicalFile

        val apkFile = file.canonicalFile

        if (apkFile.parentFile != directory ||
            !apkFile.name.endsWith(".apk")
        ) {
            throw IOException("Недопустимый путь к файлу обновления")
        }

        // Проверка существования файла
        if (!apkFile.exists() || !apkFile.isFile) {
            throw IOException("Файл обновления не найден")
        }

        // Проверка размера
        if (apkFile.length() != info.sizeBytes) {
            throw IOException("Размер обновления не совпадает")
        }

        // Проверка контрольной суммы
        val actualSha256 = calculateSha256(apkFile)

        if (!actualSha256.equals(
                info.sha256,
                ignoreCase = true
            )
        ) {
            throw IOException(
                "Контрольная сумма обновления не совпадает"
            )
        }

        currentCoroutineContext().ensureActive()

        val packageManager = appContext.packageManager

        // Получение информации об установленном приложении
        val installedPackage = packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )

        // Получение информации о скачанном APK
        val archivePackage = packageManager.getPackageArchiveInfo(
            apkFile.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES
        ) ?: throw IOException(
            "Не удалось прочитать APK"
        )

        // Проверка идентификатора приложения
        if (archivePackage.packageName != appContext.packageName) {
            throw IOException(
                "APK принадлежит другому приложению"
            )
        }

        // Проверка соответствия кода версии
        if (archivePackage.longVersionCode != info.versionCode) {
            throw IOException(
                "Код версии APK не совпадает с заявленным"
            )
        }

        // Проверка соответствия названия версии
        if (archivePackage.versionName != info.versionName) {
            throw IOException(
                "Название версии APK не совпадает с заявленным"
            )
        }

        // Защита от установки старой версии
        if (
            archivePackage.longVersionCode <=
            installedPackage.longVersionCode
        ) {
            throw IOException(
                "Обновление не новее установленной версии"
            )
        }

        // Получение сертификатов подписи
        val installedSigners = getCurrentSigners(
            installedPackage
        )

        val archiveSigners = getCurrentSigners(
            archivePackage
        )

        // Проверка совпадения сертификатов
        if (installedSigners != archiveSigners) {
            throw IOException(
                "Сертификат подписи обновления не совпадает"
            )
        }

        currentCoroutineContext().ensureActive()
    }

    // Получение текущих сертификатов подписи
    private fun getCurrentSigners(
        packageInfo: PackageInfo
    ): Set<Signature> {

        val signingInfo = packageInfo.signingInfo
            ?: throw IOException(
                "Не удалось получить информацию о подписи APK"
            )

        val signers = if (signingInfo.hasMultipleSigners()) {

            signingInfo.apkContentsSigners
                ?.toSet()
                .orEmpty()

        } else {

            setOfNotNull(
                signingInfo.signingCertificateHistory
                    ?.lastOrNull()
            )

        }

        if (signers.isEmpty()) {
            throw IOException(
                "Сертификаты подписи APK не найдены"
            )
        }

        return signers
    }

    // Вычисление контрольной суммы SHA-256
    private suspend fun calculateSha256(
        file: File
    ): String {

        val digest = MessageDigest.getInstance("SHA-256")

        file.inputStream().buffered().use { input ->

            val buffer = ByteArray(BUFFER_SIZE)

            while (true) {

                currentCoroutineContext().ensureActive()

                val bytesRead = input.read(buffer)

                if (bytesRead == -1) {
                    break
                }

                digest.update(
                    buffer,
                    0,
                    bytesRead
                )
            }
        }

        return digest.digest().joinToString("") {
            "%02x".format(it.toInt() and 0xff)
        }
    }
}