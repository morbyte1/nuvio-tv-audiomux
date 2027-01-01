package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxAccountSyncTest {

    @Test
    fun `mergeSnapshots aplica Last-Write-Wins por updatedAt e preserva tombstones`() {
        val local = AudioMuxAccountSnapshot(
            revision = 2,
            updatedAt = 2_000L,
            profiles = listOf(
                AudioMuxSyncProfile(id = 1, name = "Antigo", pinEnabled = false, updatedAt = 1_000L)
            ),
            libraryByProfile = mapOf(
                1 to listOf(
                    AudioMuxSyncLibraryItem(id = "tt0903747", type = "series", name = "Breaking Bad", addedAt = 500L, updatedAt = 2_000L),
                    AudioMuxSyncLibraryItem(id = "tt0111161", type = "movie", name = "Shawshank", addedAt = 500L, updatedAt = 1_000L)
                )
            ),
            watchProgressByProfile = mapOf(
                1 to listOf(
                    AudioMuxSyncWatchItem(contentId = "tt0903747", videoId = "tt0903747:1:1", contentType = "series", name = "BB", positionMs = 100_000L, durationMs = 3_000_000L, progressPercent = 3.3, updatedAt = 1_500L)
                )
            )
        )
        val remote = AudioMuxAccountSnapshot(
            revision = 3,
            updatedAt = 3_000L,
            profiles = listOf(
                AudioMuxSyncProfile(
                    id = 1,
                    name = "Sala TV",
                    pinEnabled = true,
                    pinHashRecord = "60000:00112233445566778899aabbccddeeff:0123456789abcdef0123456789abcdef01234567",
                    updatedAt = 3_000L
                )
            ),
            libraryByProfile = mapOf(
                1 to listOf(
                    AudioMuxSyncLibraryItem(id = "tt0111161", type = "movie", name = "Shawshank", addedAt = 500L, removedAt = 2_500L, updatedAt = 2_500L),
                    AudioMuxSyncLibraryItem(id = "tt0903747", type = "series", name = "OLD", addedAt = 100L, updatedAt = 100L)
                )
            ),
            watchProgressByProfile = mapOf(
                1 to listOf(
                    AudioMuxSyncWatchItem(contentId = "tt0903747", videoId = "tt0903747:1:1", contentType = "series", name = "BB", positionMs = 900_000L, durationMs = 3_000_000L, progressPercent = 30.0, updatedAt = 3_000L)
                )
            )
        )

        val merged = AudioMuxAccountSyncClient.mergeSnapshots(local, remote)
        assertEquals(3, merged.revision)
        assertEquals("Sala TV", merged.profiles.single().name)
        assertTrue(merged.profiles.single().pinEnabled)

        val lib = merged.libraryByProfile[1].orEmpty()
        assertEquals("Breaking Bad", lib.first { it.id == "tt0903747" }.name)
        assertEquals(2_500L, lib.first { it.id == "tt0111161" }.removedAt)
        assertEquals(900_000L, merged.watchProgressByProfile[1]!!.single().positionMs)
    }

    @Test
    fun `parseEnvelope rejeita pinHashRecord em texto claro e monta url conta`() {
        assertEquals("http://192.168.1.50:7000/conta", AudioMuxAccountSyncClient.buildContaUrl("http://192.168.1.50:7000/"))
        assertFalse(AudioMuxAccountSyncClient.isValidPinHashRecord("1234"))

        val parsed = AudioMuxAccountSyncClient.parseEnvelope(
            """
            {
              "ok": true,
              "snapshot": {
                "revision": 4,
                "updatedAt": 123456,
                "profiles": [
                  {"id": 1, "name": "Casa", "pinEnabled": true, "pinHashRecord": "1234", "updatedAt": 123}
                ]
              }
            }
            """.trimIndent()
        )
        assertNotNull(parsed)
        assertEquals(4, parsed!!.revision)
        assertEquals(null, parsed.profiles.single().pinHashRecord)
    }
}
