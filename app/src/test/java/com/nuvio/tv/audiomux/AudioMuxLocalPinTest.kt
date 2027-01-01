package com.nuvio.tv.audiomux

import com.nuvio.tv.core.profile.OfflinePinVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxLocalPinTest {

    private class MemoryRecords : OfflinePinVault.Records {
        private val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun put(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    @Test
    fun `OfflinePinVault armazena verifica exporta e importa hash PBKDF2 sem texto claro`() {
        val records = MemoryRecords()
        val vault = OfflinePinVault(records = records, iterations = 1_000)

        assertFalse(vault.hasPin(1))
        vault.remember(1, "2580")
        assertTrue(vault.hasPin(1))

        assertEquals(OfflinePinVault.Answer.Unlocked, vault.check(1, "2580", 1_000L))
        val wrong = vault.check(1, "0000", 2_000L)
        assertTrue(wrong is OfflinePinVault.Answer.Refused)

        val exported = vault.exportHashRecord(1)
        assertNotNull(exported)
        assertFalse(exported!!.contains("2580"))

        val secondVault = OfflinePinVault(records = MemoryRecords(), iterations = 1_000)
        assertFalse(secondVault.importHashRecord(2, "2580"))
        assertTrue(secondVault.importHashRecord(2, exported))
        assertTrue(secondVault.hasPin(2))
        assertEquals(OfflinePinVault.Answer.Unlocked, secondVault.check(2, "2580", 3_000L))

        secondVault.forget(2)
        assertFalse(secondVault.hasPin(2))
        assertNull(secondVault.exportHashRecord(2))
    }
}
