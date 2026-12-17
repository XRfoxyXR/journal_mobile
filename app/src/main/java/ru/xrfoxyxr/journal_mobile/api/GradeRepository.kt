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


    // Преобразование HTTP-ошибок в результаты,
    // используемые интерфейсом успеваемости

    private fun handleHttpError(
        response: Response<*>
    ): JournalResult<Nothing> {

        val statusCode = response.code()

        if (statusCode == 401) {
            return JournalResult.Unauthorized
        }

        val message = when (statusCode) {

            400 -> "Некорректный запрос"

            403 -> "Недостаточно прав доступа"

            404 -> "Учебный журнал не найден или недоступен"

            409 -> "Данные журнала находятся в некорректном состоянии"

            422 -> "Некорректные параметры запроса"

            429 -> "Слишком много запросов"

            in 500..599 -> "Сервер временно недоступен"

            else -> "Не удалось получить успеваемость"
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