package ru.xrfoxyxr.journal_mobile.update

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class UpdateViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = UpdateRepository()

    private val downloader = UpdateDownloader(application)

    private val verifier = UpdateVerifier(application)

    private val installer = UpdateInstaller(application)

    // Состояние системы обновлений
    private val _state = MutableStateFlow<UpdateState>(
        UpdateState.Idle
    )

    val state = _state.asStateFlow()

    // Текущая операция
    private var operationJob: Job? = null

    // Проверенное обновление
    private var verifiedApk: File? = null

    // Управление автоматической проверкой
    private var automaticCheckDone = false

    private var checkInProgress = false

    private var showCheckResult = false


    // ==================================================
    // Проверка наличия обновлений
    // ==================================================

    fun checkForUpdate(manual: Boolean = false) {

        // Если автоматическая проверка уже выполняется,
        // ручной запрос делает её результат видимым
        if (
            manual &&
            checkInProgress &&
            operationJob?.isActive == true
        ) {
            showCheckResult = true

            _state.value = UpdateState.Checking

            return
        }

        // Не запускаем несколько операций одновременно
        if (operationJob?.isCompleted == false) {
            return
        }

        // Автоматическая проверка выполняется один раз
        if (!manual && automaticCheckDone) {
            return
        }

        automaticCheckDone = true

        showCheckResult = manual

        checkInProgress = true

        clearDownloadedFile()

        _state.value = if (manual) {
            UpdateState.Checking
        } else {
            UpdateState.Idle
        }

        operationJob = viewModelScope.launch {

            try {

                val currentVersionCode = getCurrentVersionCode()

                val update = repository.checkForUpdate(
                    currentVersionCode
                )

                currentCoroutineContext().ensureActive()

                _state.value = when {

                    update != null -> {
                        UpdateState.Available(update)
                    }

                    showCheckResult -> {
                        UpdateState.UpToDate
                    }

                    else -> {
                        UpdateState.Idle
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                _state.value = if (showCheckResult) {

                    UpdateState.Error(
                        message = getErrorMessage(e)
                    )

                } else {

                    // Ошибка автоматической проверки
                    // не мешает работе приложения
                    UpdateState.Idle
                }

            } finally {

                checkInProgress = false
            }
        }
    }


    // ==================================================
    // Скачивание и проверка обновления
    // ==================================================

    fun downloadUpdate() {

        if (operationJob?.isCompleted == false) {
            return
        }

        val currentState = _state.value

        if (currentState !is UpdateState.Available) {
            return
        }

        val info = currentState.info

        clearDownloadedFile()

        _state.value = UpdateState.Downloading(
            info = info,
            downloadedBytes = 0L
        )

        operationJob = viewModelScope.launch {

            var pendingFile: File? = null

            val downloadJob = currentCoroutineContext().job

            try {

                // Скачивание APK
                val downloadedFile = downloader.download(
                    info = info,

                    onProgress = { downloadedBytes ->

                        _state.update { current ->

                            if (
                                downloadJob.isActive &&
                                current is UpdateState.Downloading &&
                                current.info == info
                            ) {

                                current.copy(
                                    downloadedBytes = downloadedBytes
                                )

                            } else {

                                current
                            }
                        }
                    }
                )

                pendingFile = downloadedFile

                currentCoroutineContext().ensureActive()

                // Проверка скачанного файла
                _state.value = UpdateState.Verifying(info)

                verifier.verify(
                    file = downloadedFile,
                    info = info
                )

                currentCoroutineContext().ensureActive()

                // Сохраняем только проверенный APK
                verifiedApk = downloadedFile

                pendingFile = null

                _state.value = UpdateState.ReadyToInstall(info)

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                clearDownloadedFile()

                _state.value = UpdateState.Error(
                    message = getErrorMessage(e),
                    info = info
                )

            } finally {

                // Удаление файла при ошибке проверки
                // или отмене операции
                pendingFile?.delete()
            }
        }
    }


    // ==================================================
    // Отмена скачивания
    // ==================================================

    fun cancelDownload() {

        val info = when (val current = _state.value) {

            is UpdateState.Downloading -> current.info

            is UpdateState.Verifying -> current.info

            else -> return
        }

        operationJob?.cancel()

        clearDownloadedFile()

        _state.value = UpdateState.Available(info)
    }


    // ==================================================
    // Подготовка установки
    // ==================================================

    fun prepareInstallation(): Intent? {

        val currentState = _state.value

        if (currentState !is UpdateState.ReadyToInstall) {
            return null
        }

        val info = currentState.info

        val apkFile = verifiedApk

        if (apkFile == null || !apkFile.isFile) {

            clearDownloadedFile()

            _state.value = UpdateState.Error(
                message = "Файл обновления не найден",
                info = info
            )

            return null
        }

        return try {

            if (!installer.canInstallPackages()) {

                _state.value =
                    UpdateState.InstallPermissionRequired(info)

                null

            } else {

                installer.createInstallIntent(apkFile)
            }

        } catch (e: Exception) {

            _state.value = UpdateState.Error(
                message = getErrorMessage(e),
                info = info
            )

            null
        }
    }


    // ==================================================
    // Открытие настроек разрешения
    // ==================================================

    fun getPermissionIntent(): Intent {

        return installer.createPermissionIntent()
    }


    // ==================================================
    // Проверка разрешения после возврата из настроек
    // ==================================================

    fun onPermissionResult() {

        val currentState = _state.value

        if (
            currentState !is UpdateState.InstallPermissionRequired
        ) {
            return
        }

        try {

            if (installer.canInstallPackages()) {

                _state.value = UpdateState.ReadyToInstall(
                    currentState.info
                )
            }

        } catch (e: Exception) {

            _state.value = UpdateState.Error(
                message = getErrorMessage(e),
                info = currentState.info
            )
        }
    }


    // ==================================================
    // Ошибка запуска системного установщика или настроек
    // ==================================================

    fun onLaunchError(message: String) {

        val info = when (val current = _state.value) {

            is UpdateState.ReadyToInstall -> current.info

            is UpdateState.InstallPermissionRequired -> current.info

            else -> null
        }

        _state.value = UpdateState.Error(
            message = message,
            info = info
        )
    }


    // ==================================================
    // Повторная попытка
    // ==================================================

    fun retry() {

        if (operationJob?.isCompleted == false) {
            return
        }

        val currentState = _state.value

        if (currentState !is UpdateState.Error) {
            return
        }

        val info = currentState.info

        if (info == null) {

            checkForUpdate(manual = true)

            return
        }

        _state.value = if (verifiedApk?.isFile == true) {

            UpdateState.ReadyToInstall(info)

        } else {

            UpdateState.Available(info)
        }
    }


    // ==================================================
    // Закрытие окна обновления
    // ==================================================

    fun dismiss() {

        when (_state.value) {

            is UpdateState.Downloading,
            is UpdateState.Verifying -> return

            UpdateState.Checking -> {
                operationJob?.cancel()
            }

            else -> Unit
        }

        clearDownloadedFile()

        _state.value = UpdateState.Idle
    }


    // ==================================================
    // Получение версии установленного приложения
    // ==================================================

    @Suppress("DEPRECATION")
    private suspend fun getCurrentVersionCode(): Long =
        withContext(Dispatchers.IO) {

            val context = getApplication<Application>()

            context.packageManager.getPackageInfo(
                context.packageName,
                0
            ).longVersionCode
        }


    // ==================================================
    // Удаление скачанного файла
    // ==================================================

    private fun clearDownloadedFile() {

        verifiedApk?.delete()

        verifiedApk = null
    }


    // ==================================================
    // Формирование сообщений об ошибках
    // ==================================================

    private fun getErrorMessage(e: Exception): String {

        return when (e) {

            is UnknownHostException,
            is ConnectException -> {
                "Сервер обновлений недоступен"
            }

            is SocketTimeoutException -> {
                "Превышено время ожидания ответа"
            }

            is SSLException -> {
                "Не удалось установить защищённое соединение"
            }

            is SerializationException -> {
                "Сервер вернул некорректную информацию об обновлении"
            }

            is IOException -> {

                e.message ?: "Ошибка обновления"
            }

            is SecurityException -> {
                "Недостаточно разрешений для установки обновления"
            }

            else -> {
                "Не удалось выполнить обновление"
            }
        }
    }
}