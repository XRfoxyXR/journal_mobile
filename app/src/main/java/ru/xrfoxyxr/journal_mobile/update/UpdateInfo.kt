package ru.xrfoxyxr.journal_mobile.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UpdateInfo(

    @SerialName("version_code")
    val versionCode: Long,

    @SerialName("version_name")
    val versionName: String,

    @SerialName("download_url")
    val downloadUrl: String,

    @SerialName("sha256")
    val sha256: String,

    @SerialName("size_bytes")
    val sizeBytes: Long

)