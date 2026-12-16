package ru.xrfoxyxr.journal_mobile.api

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.Response
import ru.xrfoxyxr.journal_mobile.models.Journal
import ru.xrfoxyxr.journal_mobile.models.JournalsResponse
import ru.xrfoxyxr.journal_mobile.storage.TokenStorage
import java.io.IOException


// Результаты выполнения операций с учебными журналами

sealed interface JournalResult<out T> {

    data class Success<T>(
        val data: T
    ) : JournalResult<T>

    data object Unauthorized : JournalResult<Nothing>

    data object SessionChanged : JournalResult<Nothing>

    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val retryAfterSeconds: Long? = null
    ) : JournalResult<Nothing>
}


class JournalRepository(
    private val tokenStorage: TokenStorage,
    private val api: JournalApi =
        ApiClient.retrofit.create(JournalApi::class.java)
) {


    // Получение доступных журналов с проверкой параметров
    // поиска, фильтрации и постраничной загрузки

    suspend fun getMyJournals(
        query: String? = null,
        groupId: Long? = null,
        subjectId: Long? = null,
        yearsId: Long? = null,
        courseNumber: String? = null,
        semester: String? = null,
        isActive: Boolean? = null,
        limit: Int = 20,
        offset: Int = 0
    ): JournalResult<JournalsResponse> {

        val normalizedQuery = query
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val normalizedCourse = courseNumber
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val normalizedSemester = semester
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        if (
            normalizedQuery != null &&
            normalizedQuery.length > 255
        ) {
            return JournalResult.Error(
                "Слишком длинный поисковый запрос"
            )
        }

        if (
            listOfNotNull(
                groupId,
                subjectId,
                yearsId
            ).any { it <= 0 }
        ) {
            return JournalResult.Error(
                "Некорректные параметры фильтрации"
            )
        }

        if (
            (normalizedCourse?.length ?: 0) > 64 ||
            (normalizedSemester?.length ?: 0) > 64
        ) {
            return JournalResult.Error(
                "Некорректный учебный период"
            )
        }

        if (limit !in 1..100 || offset < 0) {
            return JournalResult.Error(
                "Некорректные параметры страницы"
            )
        }

        return executeRequest(

            request = { authorization ->

                api.getMyJournals(
                    authorization = authorization,
                    query = normalizedQuery,
                    groupId = groupId,
                    subjectId = subjectId,
                    yearsId = yearsId,
                    courseNumber = normalizedCourse,
                    semester = normalizedSemester,
                    isActive = isActive,
                    limit = limit,
                    offset = offset
                )
            },

            validate = { data ->

                data.total >= 0 &&
                        data.limit == limit &&
                        data.offset == offset &&
                        data.journals.size <= limit &&
                        data.journals.all(::isValidJournal) &&
                        data.journals.map { it.id }.toSet().size ==
                        data.journals.size
            }
        )
    }


    // Получение информации о конкретном учебном журнале

    suspend fun getJournal(
        journalId: Long
    ): JournalResult<Journal> {

        if (journalId <= 0) {
            return JournalResult.Error(
                "Некорректный идентификатор журнала"
            )
        }

        return executeRequest(

            request = { authorization ->

                api.getJournal(
                    authorization = authorization,
                    journalId = journalId
                )
            },

            validate = { journal ->

                journal.id == journalId &&
                        isValidJournal(journal)
            }
        )
    }


    // Выполнение авторизованных запросов, обработка ошибок
    // и проверка принадлежности ответа текущему сеансу

    private suspend fun <T : Any> executeRequest(
        request: suspend (String) -> Response<T>,
        validate: (T) -> Boolean
    ): JournalResult<T> {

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

            request("Bearer $token")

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
                "Не удалось выполнить запрос"
            )
        }

        response.errorBody()?.close()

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

        if (!response.isSuccessful) {
            return handleHttpError(response)
        }

        val data = response.body()
            ?: return JournalResult.Error(
                "Сервер вернул пустой ответ"
            )

        if (!validate(data)) {
            return JournalResult.Error(
                "Сервер вернул некорректные данные"
            )
        }

        return JournalResult.Success(data)
    }


    // Преобразование HTTP-ошибок в безопасные
    // сообщения для пользовательского интерфейса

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

            422 -> "Некорректные параметры запроса"

            429 -> "Слишком много запросов"

            in 500..599 -> "Сервер временно недоступен"

            else -> "Не удалось получить данные"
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


    // Проверка целостности информации об учебном журнале

    private fun isValidJournal(
        journal: Journal
    ): Boolean {

        return journal.id > 0 &&
                journal.groupId > 0 &&
                journal.subjectId > 0 &&
                journal.yearsId > 0 &&
                journal.groupName.isNotBlank() &&
                journal.subjectName.isNotBlank() &&
                journal.yearName.isNotBlank() &&
                journal.courseNumber.isNotBlank() &&
                journal.semester.isNotBlank() &&
                journal.studentsCount >= 0 &&
                journal.activeStudentsCount >= 0 &&
                journal.activeStudentsCount <= journal.studentsCount &&
                journal.topicsCount >= 0
    }
}