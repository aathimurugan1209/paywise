package com.mani.envelopex.data.sync

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises the real OkHttp Drive REST client against MockWebServer: auth header,
 * appDataFolder listing, media download, multipart create/patch, If-Match and 412.
 */
class GoogleDriveClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(token: String? = "test-token") = GoogleDriveClient(
        tokenProvider = { token },
        httpClient = OkHttpClient(),
        baseUrl = server.url("/").toString().trimEnd('/'),
    )

    @Test
    fun findFileListsAppDataFolderAndParsesMetadata() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"file-1","name":"envelopex-sync.json","modifiedTime":"2026-12-01T10:00:00Z","version":"7","etag":"\"etag-7\""}]}"""
            )
        )

        val file = client().findFile("envelopex-sync.json")

        assertNotNull(file)
        assertEquals("file-1", file!!.id)
        assertEquals("2026-12-01T10:00:00Z", file.modifiedTime)
        assertEquals("7", file.version)
        assertEquals("\"etag-7\"", file.etag)
        assertTrue(file.revision.contains("etag-7"))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
        val url = request.requestUrl!!
        assertEquals("/drive/v3/files", url.encodedPath)
        assertEquals("appDataFolder", url.queryParameter("spaces"))
        assertTrue(url.queryParameter("q")!!.contains("name = 'envelopex-sync.json'"))
        assertTrue(url.queryParameter("fields")!!.contains("etag"))
    }

    @Test
    fun findFileReturnsNullWhenNoBackupExistsYet() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        assertNull(client().findFile("envelopex-sync.json"))
    }

    @Test
    fun downloadFileRequestsMediaWithAuthorization() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"schemaVersion":1}"""))

        val content = client().downloadFile("file 1")

        assertEquals("""{"schemaVersion":1}""", content)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("media", request.requestUrl!!.queryParameter("alt"))
        assertEquals("/drive/v3/files/file%201", request.requestUrl!!.encodedPath)
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
    }

    @Test
    fun createNewFilePostsMultipartToAppDataFolder() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"new-file","name":"envelopex-sync.json","modifiedTime":"2026-12-01T10:00:00Z","version":"1","etag":"\"e1\""}"""
            )
        )

        val meta = client().uploadFile("envelopex-sync.json", """{"schemaVersion":1}""", existing = null)

        assertEquals("new-file", meta.id)
        assertEquals("1", meta.version)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/upload/drive/v3/files", request.requestUrl!!.encodedPath)
        assertEquals("multipart", request.requestUrl!!.queryParameter("uploadType"))
        assertNull(request.getHeader("If-Match"))
        val body = request.body.readUtf8()
        assertTrue(request.getHeader("Content-Type").orEmpty().startsWith("multipart/related"))
        assertTrue(body.contains("appDataFolder"))
        assertTrue(body.contains("\"parents\":[\"appDataFolder\"]"))
        assertTrue(body.contains("envelopex-sync.json"))
        assertTrue(body.contains("""{"schemaVersion":1}"""))
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
    }

    @Test
    fun updateExistingFilePatchesMultipartWithIfMatch() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"file-1","name":"envelopex-sync.json","modifiedTime":"2026-12-02T10:00:00Z","version":"8","etag":"\"etag-8\""}"""
            )
        )
        val existing = DriveFileMeta(
            id = "file-1",
            name = "envelopex-sync.json",
            modifiedTime = "2026-12-01T10:00:00Z",
            version = "7",
            etag = "\"etag-7\"",
        )

        val meta = client().uploadFile("envelopex-sync.json", """{"schemaVersion":1,"generatedAt":2}""", existing)

        assertEquals("8", meta.version)
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/upload/drive/v3/files/file-1", request.requestUrl!!.encodedPath)
        assertEquals("\"etag-7\"", request.getHeader("If-Match"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("envelopex-sync.json"))
        // Update metadata must not try to move the file into appDataFolder again.
        assertTrue(!body.contains("appDataFolder"))
        assertTrue(body.contains("""{"schemaVersion":1,"generatedAt":2}"""))
    }

    @Test
    fun preconditionFailureSurfacesAs412DriveApiException() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(412).setBody("""{"error":{"code":412}}"""))
        val existing = DriveFileMeta("file-1", "envelopex-sync.json", null, "7", "\"stale\"")

        val error = runCatching {
            client().uploadFile("envelopex-sync.json", "{}", existing)
        }.exceptionOrNull()

        assertTrue(error is DriveApiException)
        assertEquals(412, (error as DriveApiException).statusCode)
    }

    @Test
    fun missingAccessTokenFailsBeforeMakingARequest() = runBlocking {
        val error = runCatching { client(token = null).findFile("envelopex-sync.json") }.exceptionOrNull()
        assertTrue(error is DriveApiException)
        assertEquals(401, (error as DriveApiException).statusCode)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun serverErrorsSurfaceWithStatusCode() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
        val error = runCatching { client().downloadFile("file-1") }.exceptionOrNull()
        assertTrue(error is DriveApiException)
        assertEquals(500, (error as DriveApiException).statusCode)
    }
}
