package com.lettokke.budgettracker.data.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
private data class DriveFileItem(
    val id: String,
    val name: String,
    val modifiedTime: String? = null
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileItem> = emptyList()
)

@Serializable
private data class DriveFileMetadata(
    val name: String,
    val parents: List<String> = listOf("appDataFolder"),
    @SerialName("mimeType") val mimeType: String = "application/json"
)

data class RemoteBackupFile(
    val fileId: String,
    val jsonContent: String
)

/**
 * Lightweight Google Drive REST v3 client strictly limited to appDataFolder.
 * Requires only the https://www.googleapis.com/auth/drive.appdata OAuth scope.
 */
class GoogleDriveClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun findBackupFileId(accessToken: String): String? {
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?spaces=appDataFolder" +
            "&q=name%3D%27$BACKUP_FILE_NAME%27%20and%20trashed%3Dfalse" +
            "&fields=files(id,name,modifiedTime)" +
            "&orderBy=modifiedTime%20desc" +
            "&pageSize=1"

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive list failed (${response.code}): $body")
            }
            val parsed = json.decodeFromString<DriveFileListResponse>(body)
            return parsed.files.firstOrNull()?.id
        }
    }

    fun downloadBackup(accessToken: String): RemoteBackupFile? {
        val fileId = findBackupFileId(accessToken) ?: return null
        val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 404) return null
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive download failed (${response.code}): $body")
            }
            return RemoteBackupFile(fileId = fileId, jsonContent = body)
        }
    }

    fun uploadBackup(accessToken: String, existingFileId: String?, jsonPayload: String): String {
        return if (existingFileId != null) {
            updateExistingFile(accessToken, existingFileId, jsonPayload)
        } else {
            createNewFile(accessToken, jsonPayload)
        }
    }

    private fun createNewFile(accessToken: String, jsonPayload: String): String {
        val metadata = json.encodeToString(
            DriveFileMetadata.serializer(),
            DriveFileMetadata(name = BACKUP_FILE_NAME)
        )

        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody(jsonMediaType))
            .addPart(jsonPayload.toRequestBody(jsonMediaType))
            .build()

        val request = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive upload failed (${response.code}): $body")
            }
            return json.decodeFromString<DriveFileItem>(body).id
        }
    }

    private fun updateExistingFile(accessToken: String, fileId: String, jsonPayload: String): String {
        val request = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media&fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .patch(jsonPayload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive update failed (${response.code}): $body")
            }
            return json.decodeFromString<DriveFileItem>(body).id
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val BACKUP_FILE_NAME = "budget_tracker_backup.json"
    }
}

class DriveApiException(val statusCode: Int, message: String) : IOException(message)
