package ru.xrfoxyxr.journal_mobile.update

import android.content.Context
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

class UpdateDownloader(context: Context) {

    private val appContext = context.applicationContext

    companion object {

        private const val BUFFER_SIZE = 64 * 1024

        private const val MAX_APK_SIZE_BYTES = 512L * 1024 * 1024

        private val APK_PATH_PATTERN = Regex(
            "^/journal/android/releases/journal-[a-zA-Z0-9._-]+\\.apk$"
        )
    }

    // HTTP-клиент для скачивания обновлений
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // Скачивание APK
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Long) -> Unit
    ): File = suspendCancellableCoroutine { continuation ->

        val url = info.downloadUrl.toHttpUrlOrNull()

        // Повторная проверка адреса скачивания
        if (
            url == null ||
            url.scheme != "https" ||
            url.host != "files.xrfoxyxr.ru" ||
            url.port != 443 ||
            url.username.isNotEmpty() ||
            url.password.isNotEmpty() ||
            url.query != null ||
            url.fragment != null ||
            !APK_PATH_PATTERN.matches(url.encodedPath)
        ) {
            continuation.resumeWithException(
                IOException("Недопустимый адрес обновления")
            )

            return@suspendCancellableCoroutine
        }

        // Проверка допустимого размера
        if (info.sizeBytes <= 0 ||
            info.sizeBytes > MAX_APK_SIZE_BYTES
        ) {
            continuation.resumeWithException(
                IOException("Недопустимый размер обновления")
            )

            return@suspendCancellableCoroutine
        }

        // Формирование запроса
        val request = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .get()
            .build()

        val call = httpClient.newCall(request)

        // Отмена сетевого запроса при отмене корутины
        continuation.invokeOnCancellation {
            call.cancel()
        }

        call.enqueue(object : Callback {

            override fun onFailure(
                call: Call,
                e: IOException
            ) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(
                call: Call,
                response: Response
            ) {

                var partialFile: File? = null
                var completedFile: File? = null

                try {

                    response.use { result ->

                        if (!continuation.isActive) {
                            return
                        }

                        if (!result.isSuccessful) {
                            throw IOException(
                                "Ошибка скачивания: ${result.code}"
                            )
                        }

                        val body = result.body
                            ?: throw IOException(
                                "Сервер вернул пустой файл"
                            )

                        // Проверка заявленного сервером размера
                        val contentLength = body.contentLength()

                        if (contentLength >= 0 &&
                            contentLength != info.sizeBytes
                        ) {
                            throw IOException(
                                "Размер файла не совпадает с ожидаемым"
                            )
                        }

                        // Внутренний каталог обновлений
                        val directory = File(
                            appContext.cacheDir,
                            "updates"
                        )

                        if (!directory.exists() &&
                            !directory.mkdirs()
                        ) {
                            throw IOException(
                                "Не удалось создать каталог обновлений"
                            )
                        }

                        // Проверка свободного пространства
                        if (directory.usableSpace < info.sizeBytes) {
                            throw IOException(
                                "Недостаточно свободного места"
                            )
                        }

                        // Временный файл
                        val tempFile = File.createTempFile(
                            "journal-",
                            ".apk.part",
                            directory
                        )

                        partialFile = tempFile

                        var downloadedBytes = 0L

                        onProgress(downloadedBytes)

                        // Потоковое скачивание APK
                        body.byteStream().use { input ->

                            tempFile.outputStream().buffered().use { output ->

                                val buffer = ByteArray(BUFFER_SIZE)

                                while (true) {

                                    if (!continuation.isActive) {
                                        throw IOException(
                                            "Скачивание отменено"
                                        )
                                    }

                                    val bytesRead = input.read(buffer)

                                    if (bytesRead == -1) {
                                        break
                                    }

                                    // Не позволяем скачать больше
                                    // ожидаемого размера
                                    if (
                                        bytesRead.toLong() >
                                        info.sizeBytes - downloadedBytes
                                    ) {
                                        throw IOException(
                                            "Превышен ожидаемый размер файла"
                                        )
                                    }

                                    output.write(
                                        buffer,
                                        0,
                                        bytesRead
                                    )

                                    downloadedBytes += bytesRead

                                    onProgress(downloadedBytes)
                                }

                                output.flush()
                            }
                        }

                        // Проверка фактически скачанного размера
                        if (downloadedBytes != info.sizeBytes ||
                            tempFile.length() != info.sizeBytes
                        ) {
                            throw IOException(
                                "Обновление скачано не полностью"
                            )
                        }

                        // Переименование завершённого файла
                        val apkFile = File(
                            directory,
                            tempFile.name.removeSuffix(".part")
                        )

                        if (!tempFile.renameTo(apkFile)) {
                            throw IOException(
                                "Не удалось сохранить обновление"
                            )
                        }

                        completedFile = apkFile
                    }

                    val apk = completedFile
                        ?: throw IOException(
                            "Файл обновления не найден"
                        )

                    // Передача скачанного файла
                    // с очисткой при отмене корутины
                    continuation.resume(apk) { _, file, _ ->
                        file.delete()
                    }

                    completedFile = null

                } catch (e: Exception) {

                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }

                } finally {

                    // Удаление недокачанных файлов
                    partialFile?.delete()

                    // Удаление файла при ошибке
                    completedFile?.delete()
                }
            }
        })
    }
}