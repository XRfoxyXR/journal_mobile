package ru.xrfoxyxr.journal_mobile.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


// Информация об учебном журнале, связанной группе,
// дисциплине и учебном периоде

@Serializable
data class Journal(

    val id: Long,

    @SerialName("group_id")
    val groupId: Long,

    @SerialName("group_name")
    val groupName: String,

    @SerialName("group_is_active")
    val groupIsActive: Boolean,

    @SerialName("subject_id")
    val subjectId: Long,

    @SerialName("subject_name")
    val subjectName: String,

    @SerialName("subject_code")
    val subjectCode: String?,

    @SerialName("years_id")
    val yearsId: Long,

    @SerialName("year_name")
    val yearName: String,

    @SerialName("course_number")
    val courseNumber: String,

    val semester: String,

    @SerialName("is_active")
    val isActive: Boolean,

    @SerialName("students_count")
    val studentsCount: Int,

    @SerialName("active_students_count")
    val activeStudentsCount: Int,

    @SerialName("topics_count")
    val topicsCount: Int
)


// Постраничное представление списка доступных журналов

@Serializable
data class JournalsResponse(

    val journals: List<Journal>,

    val total: Int,

    val limit: Int,

    val offset: Int
)