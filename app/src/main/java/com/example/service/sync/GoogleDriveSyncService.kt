package com.example.service.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class DriveBackupMetadata(
    val fileId: String,
    val fileName: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

sealed class DriveSyncResult {
    data class Success(val message: String, val fileId: String? = null) : DriveSyncResult()
    data class Downloaded(val jsonContent: String, val metadata: DriveBackupMetadata) : DriveSyncResult()
    data class Error(val message: String) : DriveSyncResult()
}

class GoogleDriveSyncService(
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    companion object {
        private const val FOLDER_NAME = "Vanshavali"
        private const val FILE_NAME = "vanshavali_family_tree.json"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val JSON_MIME = "application/json"
    }

    suspend fun fetchUserInfo(accessToken: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v3/userinfo")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null to null
            val body = resp.body?.string().orEmpty()
            val json = JSONObject(body)
            json.optString("email").ifBlank { null } to json.optString("name").ifBlank { null }
        }
    }

    suspend fun uploadFamilyJson(accessToken: String, jsonContent: String): DriveSyncResult =
        withContext(Dispatchers.IO) {
            try {
                val folderId = findOrCreateFolder(accessToken)
                    ?: return@withContext DriveSyncResult.Error("Could not create or access '$FOLDER_NAME' folder in Google Drive.")

                val existingFile = findBackupFile(accessToken, folderId)
                if (existingFile != null) {
                    val patchReq = Request.Builder()
                        .url("$DRIVE_UPLOAD_URL/${existingFile.fileId}?uploadType=media")
                        .addHeader("Authorization", "Bearer $accessToken")
                        .patch(jsonContent.toRequestBody(JSON_MIME.toMediaType()))
                        .build()
                    httpClient.newCall(patchReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext DriveSyncResult.Error("Drive upload failed (${resp.code}): ${resp.message}")
                        }
                        val respJson = JSONObject(resp.body?.string() ?: "{}")
                        val id = respJson.optString("id", existingFile.fileId)
                        DriveSyncResult.Success("Synced to Google Drive ($FOLDER_NAME/$FILE_NAME)", id)
                    }
                } else {
                    val metadataJson = JSONObject().apply {
                        put("name", FILE_NAME)
                        put("mimeType", JSON_MIME)
                        put("parents", JSONArray().put(folderId))
                    }.toString()

                    val multipart = MultipartBody.Builder()
                        .setType("multipart/related".toMediaType())
                        .addPart(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .addPart(jsonContent.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .build()

                    val createReq = Request.Builder()
                        .url("$DRIVE_UPLOAD_URL?uploadType=multipart")
                        .addHeader("Authorization", "Bearer $accessToken")
                        .post(multipart)
                        .build()

                    httpClient.newCall(createReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext DriveSyncResult.Error("Drive file creation failed (${resp.code}): ${resp.message}")
                        }
                        val respJson = JSONObject(resp.body?.string() ?: "{}")
                        val id = respJson.optString("id").ifBlank { null }
                        DriveSyncResult.Success("Created & synced $FOLDER_NAME/$FILE_NAME in Google Drive", id)
                    }
                }
            } catch (e: Exception) {
                DriveSyncResult.Error(e.localizedMessage ?: "Google Drive sync error")
            }
        }

    suspend fun downloadFamilyJson(accessToken: String): DriveSyncResult =
        withContext(Dispatchers.IO) {
            try {
                val folderId = findFolderId(accessToken)
                    ?: return@withContext DriveSyncResult.Error("No '$FOLDER_NAME' folder found in Google Drive yet.")
                val backup = findBackupFile(accessToken, folderId)
                    ?: return@withContext DriveSyncResult.Error("No '$FILE_NAME' backup found in Drive/$FOLDER_NAME.")

                val getReq = Request.Builder()
                    .url("$DRIVE_FILES_URL/${backup.fileId}?alt=media")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(getReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext DriveSyncResult.Error("Drive download failed (${resp.code}): ${resp.message}")
                    }
                    val content = resp.body?.string().orEmpty()
                    if (content.isBlank()) {
                        return@withContext DriveSyncResult.Error("Downloaded Drive backup is empty.")
                    }
                    DriveSyncResult.Downloaded(content, backup)
                }
            } catch (e: Exception) {
                DriveSyncResult.Error(e.localizedMessage ?: "Google Drive download error")
            }
        }

    private fun findFolderId(accessToken: String): String? {
        val query = "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false"
        val url = "$DRIVE_FILES_URL?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=files(id,name)"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string() ?: "{}")
            val files = json.optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.getJSONObject(0).optString("id").ifBlank { null }
        }
    }

    private fun findOrCreateFolder(accessToken: String): String? {
        findFolderId(accessToken)?.let { return it }
        val payload = JSONObject().apply {
            put("name", FOLDER_NAME)
            put("mimeType", FOLDER_MIME)
        }.toString()
        val req = Request.Builder()
            .url(DRIVE_FILES_URL)
            .addHeader("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(JSON_MIME.toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string() ?: "{}")
            return json.optString("id").ifBlank { null }
        }
    }

    private fun findBackupFile(accessToken: String, folderId: String): DriveBackupMetadata? {
        val query = "'$folderId' in parents and name = '$FILE_NAME' and trashed = false"
        val url = "$DRIVE_FILES_URL?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,modifiedTime,size)"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string() ?: "{}")
            val files = json.optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            val first = files.getJSONObject(0)
            val id = first.optString("id").ifBlank { return null }
            return DriveBackupMetadata(
                fileId = id,
                fileName = first.optString("name", FILE_NAME),
                modifiedTime = first.optString("modifiedTime", ""),
                sizeBytes = first.optString("size", "0").toLongOrNull() ?: 0L
            )
        }
    }
}
