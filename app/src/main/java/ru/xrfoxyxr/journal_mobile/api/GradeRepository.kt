package ru.xrfoxyxr.journal_mobile.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.Response
import ru.xrfoxyxr.journal_mobile.models.GradesResponse
import ru.xrfoxyxr.journal_mobile.models.GradeStatus
import ru.xrfoxyxr.journal_mobile.models.GradeTransferStatus
import ru.xrfoxyxr.journal_mobile.storage.TokenStorage
import java.io.IOException
import kotlinx.serialization.json.JsonNull
import ru.xrfoxyxr.journal_mobile.models.SaveGradesRequest
import ru.xrfoxyxr.journal_mobile.models.SaveGradesResponse

class GradeRepository(
    private val tokenStorage: TokenStorage,
    private val api: JournalApi =
        ApiClient.retrofit.create(JournalApi::class.java)
) {


    // Получение успеваемости и проверка принадлежности
    // полученных данных текущему пользовательскому сеансу

    suspend fun getGrades(
        journalId: Long
    ): JournalResult<GradesResponse> {

        if (journalId <= 0) {
            return JournalResult.Error(
                "Некорректный идентификатор журнала"
            )
        }

        val token = try {
            tokenStorage.getToken()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return JournalResult.Error(
                "Не удалось получить сохранённый сеанс"
            )
        }

        if (token == null) {
            return JournalResult.Unauthorized
        }

        val response = try {

            api.getGrades(
                authorization = "Bearer $token",
                journalId = journalId
            )

        } catch (error: CancellationException) {
            throw error
        } catch (error: SerializationException) {
            return JournalResult.Error(
                "Некорректный ответ сервера"
            )
        } catch (error: IOException) {
            return JournalResult.Error(
                "Не удалось подключиться к серверу"
            )
        } catch (error: Exception) {
            return JournalResult.Error(
                "Не удалось получить успеваемость"
            )
        }

        response.errorBody()?.close()

        val result = if (!response.isSuccessful) {

            handleHttpError(response)

        } else {

            val data = response.body()

            when {

                data == null -> {
                    JournalResult.Error(
                        "Сервер вернул пустой ответ"
                    )
                }

                !withContext(Dispatchers.Default) {
                    validateResponse(data, journalId)
                } -> {
                    JournalResult.Error(
                        "Сервер вернул некорректные данные"
                    )
                }

                else -> {
                    JournalResult.Success(data)
                }
            }
        }

        val currentToken = try {
            tokenStorage.getToken()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return JournalResult.Error(
                "Не удалось проверить текущий сеанс"
            )
        }

        if (currentToken != token) {
            return JournalResult.SessionChanged
        }

        return result
    }


    // Сохранение оценок с проверкой запроса,
    // результата операции и пользовательского сеанса

    suspend fun saveGrades(
        journalId: Long,
        request: SaveGradesRequest
    ): JournalResult<SaveGradesResponse> {

        if (journalId <= 0) {
            return JournalResult.Error(
                "Некорректный идентификатор журнала"
            )
        }

        val validationError = validateSaveRequest(request)

        if (validationError != null) {
            return JournalResult.Error(validationError)
        }

        val token = try {
            tokenStorage.getToken()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return JournalResult.Error(
                "Не удалось получить сохранённый сеанс"
            )
        }

        if (token == null) {
            return JournalResult.Unauthorized
        }

        val result: JournalResult<SaveGradesResponse> = try {

            val response = api.saveGrades(
                authorization = "Bearer $token",
                journalId = journalId,
                request = request
            )

            response.errorBody()?.close()

            if (!response.isSuccessful) {

                handleHttpError(
                    response = response,
                    isWrite = true
                )

            } else {

                val data = response.body()

                when {

                    data == null -> {
                        JournalResult.Error(
                            "Сервер вернул пустой ответ. " +
                                    "Обновите журнал для проверки сохранения"
                        )
                    }

                    !validateSaveResponse(
                        data = data,
                        journalId = journalId,
                        recordsCount = request.records.size
                    ) -> {
                        JournalResult.Error(
                            "Сервер вернул некорректный результат. " +
                                    "Обновите журнал для проверки сохранения"
                        )
                    }

                    else -> {
                        JournalResult.Success(data)
                    }
                }
            }

        } catch (error: CancellationException) {
            throw error
        } catch (error: SerializationException) {

            JournalResult.Error(
                "Не удалось обработать ответ сервера. " +
                        "Обновите журнал для проверки сохранения"
            )

        } catch (error: IOException) {

            JournalResult.Error(
                "Соединение с сервером прервано. " +
                        "Результат сохранения неизвестен. " +
                        "Обновите журнал"
            )

        } catch (error: Exception) {

            JournalResult.Error(
                "Не удалось подтвердить сохранение оценок. " +
                        "Обновите журнал"
            )
        }

        val currentToken = try {
            tokenStorage.getToken()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return JournalResult.Error(
                "Не удалось проверить текущий сеанс. " +
                        "Результат сохранения не подтверждён"
            )
        }

        if (currentToken != token) {
            return JournalResult.SessionChanged
        }

        return result
    }

    // Проверка записей перед отправкой на сервер

    private fun validateSaveRequest(
        request: SaveGradesRequest
    ): String? {

        if (request.records.size !in 1..2000) {
            return "Недопустимое количество оценок"
        }

        val gradeKeys = HashSet<Pair<Long, Long>>()

        for (record in request.records) {

            if (record.studentId <= 0) {
                return "Некорректный идентификатор студента"
            }

            if (record.topicId <= 0) {
                return "Некорректный идентификатор темы"
            }

            if (record.grade !in 2..5) {
                return "Оценка должна быть от 2 до 5"
            }

            val expectedGrade = record.expectedGrade

            if (
                expectedGrade != null &&
                expectedGrade !in 2..5
            ) {
                return "Некорректное предыдущее значение оценки"
            }

            val comment = record.comment

            if (comment != null && comment != JsonNull) {

                if (!comment.isString) {
                    return "Некорректный формат комментария"
                }

                val text = comment.content

                if (text.codePointCount(0, text.length) > 2000) {
                    return "Комментарий не должен превышать 2000 символов"
                }
            }

            if (
                !gradeKeys.add(
                    record.studentId to record.topicId
                )
            ) {
                return "Запрос содержит повторяющиеся оценки"
            }
        }

        return null
    }

    // Проверка результата выполнения операции на сервере

    private fun validateSaveResponse(
        data: SaveGradesResponse,
        journalId: Long,
        recordsCount: Int
    ): Boolean {

        if (
            data.journalId != journalId ||
            data.message.isBlank()
        ) {
            return false
        }

        if (
            data.createdCount !in 0..recordsCount ||
            data.updatedCount !in 0..recordsCount ||
            data.unchangedCount !in 0..recordsCount
        ) {
            return false
        }

        val processedCount =
            data.createdCount +
                    data.updatedCount +
                    data.unchangedCount

        return processedCount == recordsCount
    }

    // Проверка структуры журнала, идентификаторов
    // и взаимосвязей между студентами, темами и оценками

    private fun validateResponse(
        data: GradesResponse,
        journalId: Long
    ): Boolean {

        if (data.journal.id != journalId) {
            return false
        }

        val studentIds = data.students
            .map { it.id }
            .toSet()

        val topicIds = data.topics
            .map { it.id }
            .toSet()

        if (
            studentIds.size != data.students.size ||
            topicIds.size != data.topics.size ||
            studentIds.any { it <= 0 } ||
            topicIds.any { it <= 0 }
        ) {
            return false
        }

        if (
            data.students.any {
                it.surname.isBlank() ||
                        it.firstname.isBlank()
            } ||
            data.topics.any {
                it.name.isBlank()
            }
        ) {
            return false
        }

        if (
            data.permissions.allowedTopicIds.any {
                it !in topicIds
            }
        ) {
            return false
        }

        val gradeIds = HashSet<Long>()

        val gradeKeys = HashSet<Pair<Long, Long>>()

        for (grade in data.grades) {

            if (
                grade.id <= 0 ||
                grade.studentId !in studentIds ||
                grade.topicId !in topicIds ||
                grade.grade !in 2..5
            ) {
                return false
            }

            val transferredGrade = grade.transferredGrade

            if (
                transferredGrade != null &&
                transferredGrade !in 2..5
            ) {
                return false
            }

            if (!gradeIds.add(grade.id)) {
                return false
            }

            if (
                !gradeKeys.add(
                    grade.studentId to grade.topicId
                )
            ) {
                return false
            }

            val expectedTransferStatus = when {

                transferredGrade == null ->
                    GradeTransferStatus.NOT_TRANSFERRED

                transferredGrade == grade.grade ->
                    GradeTransferStatus.TRANSFERRED

                else ->
                    GradeTransferStatus.CHANGED
            }

            val expectedStatus = when {

                grade.grade == 2 ->
                    GradeStatus.DEBT

                transferredGrade == null ->
                    GradeStatus.NOT_TRANSFERRED

                transferredGrade == grade.grade ->
                    GradeStatus.TRANSFERRED

                else ->
                    GradeStatus.CHANGED
            }

            if (
                grade.transferStatus != expectedTransferStatus ||
                grade.status != expectedStatus ||
                grade.isDebt != (grade.grade == 2)
            ) {
                return false
            }
        }

        return true
    }


    // Преобразование HTTP-ошибок получения
    // и сохранения успеваемости

    private fun handleHttpError(
        response: Response<*>,
        isWrite: Boolean = false
    ): JournalResult<Nothing> {

        val statusCode = response.code()

        if (statusCode == 401) {
            return JournalResult.Unauthorized
        }

        val message = when (statusCode) {

            400 -> "Некорректный запрос"

            403 -> if (isWrite) {
                "Недостаточно прав для изменения оценки " +
                        "или комментария"
            } else {
                "Недостаточно прав доступа"
            }

            404 -> "Учебный журнал не найден или недоступен"

            409 -> if (isWrite) {
                "Сохранение отклонено: оценка или состояние " +
                        "журнала изменились либо оценка содержит " +
                        "чужой комментарий. Обновите журнал"
            } else {
                "Данные журнала находятся в некорректном состоянии"
            }

            422 -> "Некорректные параметры запроса"

            429 -> "Слишком много запросов"

            in 500..599 -> if (isWrite) {
                "Ошибка сервера. Результат сохранения " +
                        "не подтверждён. Обновите журнал"
            } else {
                "Сервер временно недоступен"
            }

            else -> if (isWrite) {
                "Не удалось подтвердить сохранение оценок. " +
                        "Обновите журнал"
            } else {
                "Не удалось получить успеваемость"
            }
        }

        val retryAfter = if (statusCode == 429) {

            response.headers()["Retry-After"]
                ?.toLongOrNull()
                ?.takeIf { it > 0 }

        } else {
            null
        }

        return JournalResult.Error(
            message = message,
            statusCode = statusCode,
            retryAfterSeconds = retryAfter
        )
    }
}