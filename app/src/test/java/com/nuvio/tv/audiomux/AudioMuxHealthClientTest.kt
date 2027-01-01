package com.nuvio.tv.audiomux

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxHealthClientTest {

    @Test
    fun `parseHealthResponse trata HTTP 200 valido e sanitiza campos ausentes ou NaN`() {
        val status = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 200,
            rawBody = """
                {
                  "ok": true,
                  "status": "ok",
                  "uptimeSeconds": 123,
                  "ffmpegAvailable": true,
                  "ffprobeAvailable": true,
                  "activeHlsJobs": 2,
                  "completedCaches": 5,
                  "cacheDiskMb": 450.5,
                  "cacheRamMb": 32.0,
                  "diskFreeMb": 10240.0,
                  "diskTotalMb": 51200.0
                }
            """.trimIndent(),
            normalizedUrl = "http://192.168.1.50:7000"
        )

        assertTrue(status.online)
        assertTrue(status.ok)
        assertFalse(status.isDegraded)
        assertEquals("ok", status.status)
        assertEquals(123L, status.uptimeSeconds)
        assertTrue(status.ffmpegAvailable)
        assertTrue(status.ffprobeAvailable)
        assertEquals(2, status.activeHlsJobs)
        assertEquals(5, status.completedCaches)
        assertEquals(450.5, status.cacheDiskMb, 0.001)
        assertEquals(10240.0, status.diskFreeMb, 0.001)
        assertEquals("http://192.168.1.50:7000", status.checkedUrl)
    }

    @Test
    fun `parseHealthResponse trata campos nulos ou invalidos em HTTP 200 com seguranca`() {
        val status = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 200,
            rawBody = """{"ok": true, "status": null, "cacheDiskMb": "invalido"}""",
            normalizedUrl = "http://192.168.1.50:7000"
        )

        assertTrue(status.online)
        assertTrue(status.ok)
        assertEquals("ok", status.status)
        assertEquals(0.0, status.cacheDiskMb, 0.001)
    }

    @Test
    fun `parseHealthResponse trata HTTP 503 com JSON de saude valido como online degradado`() {
        val status = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 503,
            rawBody = """
                {
                  "ok": false,
                  "status": "degraded",
                  "ffmpegAvailable": false,
                  "ffprobeAvailable": true,
                  "activeHlsJobs": 1
                }
            """.trimIndent(),
            normalizedUrl = "http://192.168.1.50:7000"
        )

        assertTrue(status.online)
        assertFalse(status.ok)
        assertTrue(status.isDegraded)
        assertEquals("degraded", status.status)
        assertFalse(status.ffmpegAvailable)
        assertTrue(status.ffprobeAvailable)
        assertEquals(1, status.activeHlsJobs)
        assertEquals("http://192.168.1.50:7000", status.checkedUrl)
    }

    @Test
    fun `parseHealthResponse trata HTTP 503 com ffmpegAvailable sem campo status como degradado`() {
        val status = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 503,
            rawBody = """{"ffmpegAvailable": true, "ffprobeAvailable": false}""",
            normalizedUrl = "http://192.168.1.50:7000"
        )

        assertTrue(status.online)
        assertFalse(status.ok)
        assertTrue(status.isDegraded)
        assertEquals("degraded", status.status)
        assertTrue(status.ffmpegAvailable)
        assertFalse(status.ffprobeAvailable)
    }

    @Test
    fun `parseHealthResponse trata HTTP 503 sem JSON valido e outros erros como offline`() {
        val html503 = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 503,
            rawBody = "<html>503 Service Unavailable</html>",
            normalizedUrl = "http://192.168.1.50:7000"
        )
        assertFalse(html503.online)
        assertEquals("Servidor respondeu com HTTP 503.", html503.errorMessage)

        val json503SemCampos = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 503,
            rawBody = """{"error": "proxy unavailable"}""",
            normalizedUrl = "http://192.168.1.50:7000"
        )
        assertFalse(json503SemCampos.online)
        assertEquals("Servidor respondeu com HTTP 503.", json503SemCampos.errorMessage)

        val err500 = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 500,
            rawBody = """{"status": "error"}""",
            normalizedUrl = "http://192.168.1.50:7000"
        )
        assertFalse(err500.online)
        assertEquals("Servidor respondeu com HTTP 500.", err500.errorMessage)

        val bad200 = AudioMuxHealthClient.parseHealthResponse(
            httpCode = 200,
            rawBody = "not json",
            normalizedUrl = "http://192.168.1.50:7000"
        )
        assertFalse(bad200.online)
    }

    @Test
    fun `check faz um retry rapido apos excecao de IO e recupera quando servidor responde`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"ok": true, "status": "ok", "ffmpegAvailable": true, "ffprobeAvailable": true}""")
            )

            val client = AudioMuxHealthClient()
            val status = client.check(server.url("/").toString())

            assertTrue(status.online)
            assertTrue(status.ok)
            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `check retorna offline apos duas falhas de IO consecutivas`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))

            val client = AudioMuxHealthClient()
            val status = client.check(server.url("/").toString())

            assertFalse(status.online)
            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
