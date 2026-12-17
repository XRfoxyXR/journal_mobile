package ru.xrfoxyxr.journal_mobile.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive


// Полномочия пользователя в рамках учебного журнала

@Serializable
data class GradePermissions(

    @SerialName("can_edit")
    val canEdit: Boolean,

    @SerialName("can_delete")
    val canDelete: Boolean,

    @SerialName("can_transfer")
    val canTransfer: Boolean,

    @SerialName("allowed_topic_ids")
    val allowedTopicIds: List<Long>
)


// Статистика успеваемости студента по дисциплине

@Serializable
data class StudentGradeStatistics(

    @SerialName("topics_count")
    val topicsCount: Int,

    @SerialName("graded_count")
    val gradedCount: Int,

    @SerialName("passed_count")
    val passedCount: Int,

    @SerialName("failed_count")
    val failedCount: Int,

    @SerialName("missing_count")
    val missingCount: Int,

    @SerialName("debt_count")
    val debtCount: Int,

    @SerialName("transferred_count")
    val transferredCount: Int,

    @SerialName("not_transferred_count")
    val notTransferredCount: Int,

    @SerialName("changed_count")
    val changedCount: Int,

    @SerialName("pending_transfer_count")
    val pendingTransferCount: Int,

    @SerialName("average_grade")
    val averageGrade: Double?
)


// Информация о студенте и его успеваемости

@Serializable
data class GradeStudent(

    val id: Long,

    val surname: String,

    val firstname: String,

    val middlename: String?,

    @SerialName("is_active")
    val isActive: Boolean,

    val statistics: StudentGradeStatistics
) {

    val fullName: String
        get() = listOfNotNull(
            surname,
            firstname,
            middlename
        ).filter {
            it.isNotBlank()
        }.joinToString(" ")
}


// Информация о теме учебной дисциплины

@Serializable
data class GradeTopic(

    val id: Long,

    val name: String,

    val position: Int,

    val description: String?
)


// Состояние переноса оценки в основной журнал

@Serializable
enum class GradeTransferStatus {

    @SerialName("not_graded")
    NOT_GRADED,

    @SerialName("not_transferred")
    NOT_TRANSFERRED,

    @SerialName("transferred")
    TRANSFERRED,

    @SerialName("changed")
    CHANGED
}


// Состояние оценки для отображения в интерфейсе

@Serializable
enum class GradeStatus {

    @SerialName("missing")
    MISSING,

    @SerialName("debt")
    DEBT,

    @SerialName("not_transferred")
    NOT_TRANSFERRED,

    @SerialName("transferred")
    TRANSFERRED,

    @SerialName("changed")
    CHANGED
}


// Оценка студента по отдельной теме дисциплины

@Serializable
data class Grade(

    val id: Long,

    @SerialName("student_id")
    val studentId: Long,

    @SerialName("topic_id")
    val topicId: Long,

    val grade: Int,

    @SerialName("transferred_grade")
    val transferredGrade: Int?,

    @SerialName("user_id")
    val userId: Long? = null,

    @SerialName("author_name")
    val authorName: String? = null,

    @SerialName("created_at")
    val createdAt: String,

    val comment: String? = null,

    @SerialName("transfer_status")
    val transferStatus: GradeTransferStatus,

    val status: GradeStatus,

    @SerialName("is_debt")
    val isDebt: Boolean
)


// Полное представление журнала успеваемости

@Serializable
data class GradesResponse(

    val journal: Journal,

    val permissions: GradePermissions,

    val students: List<GradeStudent>,

    val topics: List<GradeTopic>,

    val grades: List<Grade>
)

// Запись для выставления или изменения оценки

@Serializable
data class SaveGradeRecord(

    @SerialName("student_id")
    val studentId: Long,

    @SerialName("topic_id")
    val topicId: Long,

    val grade: Int,

    @SerialName("expected_grade")
    val expectedGrade: Int?,

    val comment: JsonPrimitive? = null
)


// Запрос на сохранение одной или нескольких оценок

@Serializable
data class SaveGradesRequest(
    val records: List<SaveGradeRecord>
)


// Результат сохранения оценок на сервере

@Serializable
data class SaveGradesResponse(

    val message: String,

    @SerialName("journal_id")
    val journalId: Long,

    @SerialName("created_count")
    val createdCount: Int,

    @SerialName("updated_count")
    val updatedCount: Int,

    @SerialName("unchanged_count")
    val unchangedCount: Int
)