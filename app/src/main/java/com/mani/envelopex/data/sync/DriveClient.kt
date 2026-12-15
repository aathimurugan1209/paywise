package com.mani.envelopex.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Fakeable boundary around the Drive REST API v3 App Data folder. */
interface DriveClient {
    suspend fun findFile(name: String): DriveFileMeta?
    suspend fun downloadFile(fileId: String): String
    suspend fun uploadFile(name: String, content: String, existing: DriveFileMeta?): DriveFileMeta
}

fun interface AccessTokenProvider {
    suspend fun getAccessToken(): String?
}

class DriveApiException(
    val statusCode: Int,
    message: String,
) : IOException(message)

/**
 * Minimal Google Drive REST v3 client for one JSON file in appDataFolder. Uses the
 * caller's short-lived OAuth access token; there is no custom server and no Firebase.
 *
 * Uploads to an existing file send If-Match with the etag we read, so Drive rejects the
 * write with HTTP 412 if another device uploaded a newer revision in the meantime.
 */
class GoogleDriveClient(
    private val tokenProvider: AccessTokenProvider,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
) : DriveClient {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun findFile(name: String): DriveFileMeta? = withContext(Dispatchers.IO) {
        val url = "$baseUrl/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "name = '${name.replace("'", "\\'")}' and trashed = false")
            .addQueryParameter("fields", "files(id,name,modifiedTime,version,etag)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "10")
            .build()
        val request = authorizedRequest(url)
            .get()
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive list failed: $body")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val files = root["files"]?.jsonArray ?: return@withContext null
            files.firstOrNull()?.jsonObject?.let { file -> parseFile(file) }
        }
    }

    override suspend fun downloadFile(fileId: String): String = withContext(Dispatchers.IO) {
        val url = "$baseUrl/drive/v3/files/${fileId.encodePathSegment()}".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()
        val request = authorizedRequest(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive download failed: $body")
            }
            body
        }
    }

    override suspend fun uploadFile(
        name: String,
        content: String,
        existing: DriveFileMeta?,
    ): DriveFileMeta = withContext(Dispatchers.IO) {
        val escapedName = name.replace("\\", "\\\\").replace("\"", "\\\"")
        val metadata = if (existing == null) {
            """{"name":"$escapedName","parents":["appDataFolder"]}"""
        } else {
            """{"name":"$escapedName"}"""
        }
        val multipart = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody(JSON_MEDIA_TYPE))
            .addPart(content.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val url = if (existing == null) {
            "$baseUrl/upload/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,version,etag")
                .build()
        } else {
            "$baseUrl/upload/drive/v3/files/${existing.id.encodePathSegment()}".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,version,etag")
                .build()
        }
        val requestBuilder = authorizedRequest(url)
        if (existing == null) {
            requestBuilder.post(multipart)
        } else {
            existing.etag?.takeIf { it.isNotBlank() }?.let { etag ->
                requestBuilder.header("If-Match", etag)
            }
            requestBuilder.patch(multipart)
        }
        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveApiException(response.code, "Drive upload failed: $body")
            }
            parseFile(json.parseToJsonElement(body).jsonObject)
        }
    }

    private suspend fun authorizedRequest(url: okhttp3.HttpUrl): Request.Builder {
        val token = tokenProvider.getAccessToken()
            ?: throw DriveApiException(401, "Not signed in to Google Drive")
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
    }

    private fun parseFile(obj: JsonObject): DriveFileMeta = DriveFileMeta(
        id = obj["id"]?.jsonPrimitive?.content.orEmpty(),
        name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
        modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.content,
        version = obj["version"]?.jsonPrimitive?.content,
        etag = obj["etag"]?.jsonPrimitive?.content,
    )

    private fun String.encodePathSegment(): String =
        java.net.URLEncoder.encode(this, "UTF-8").replace("+", "%20")

    companion object {
        const val DEFAULT_BASE_URL = "https://www.googleapis.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    }
}
