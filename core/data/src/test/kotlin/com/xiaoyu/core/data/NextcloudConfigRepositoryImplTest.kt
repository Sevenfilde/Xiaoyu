package com.xiaoyu.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.xiaoyu.core.model.NextcloudConfig
import com.xiaoyu.core.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextcloudConfigRepositoryImplTest {

    private class InMemoryDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private class PrefixVault : SecretVault {
        override fun encrypt(plainText: String): String =
            "b64:" + java.util.Base64.getEncoder().encodeToString(plainText.toByteArray())

        override fun decrypt(cipherText: String): String =
            String(java.util.Base64.getDecoder().decode(cipherText.removePrefix("b64:")))
    }

    @Test
    fun `save encrypts secrets and load decrypts them`() = runBlocking {
        val store = InMemoryDataStore()
        val repository = NextcloudConfigRepositoryImpl(store, PrefixVault())
        val accountId = "demo@xiaoyu.app"
        val config = NextcloudConfig(
            serverUrl = " https://cloud.example.com/ ",
            username = " alice ",
            appPassword = "app-secret",
            backupPassword = "backup-secret",
            remoteDir = "/Xiaoyu//Backup/",
            autoBackup = false,
        )

        repository.save(accountId, config)

        val loaded = repository.load(accountId)!!
        assertEquals("https://cloud.example.com", loaded.serverUrl)
        assertEquals("alice", loaded.username)
        assertEquals("app-secret", loaded.appPassword)
        assertEquals("backup-secret", loaded.backupPassword)
        assertEquals("Xiaoyu/Backup", loaded.remoteDir)
        assertFalse(loaded.autoBackup)

        val rawValues = store.data.first().asMap().values.map { it.toString() }
        assertTrue(rawValues.none { it.contains("app-secret") || it.contains("backup-secret") })
        val encoder = java.util.Base64.getEncoder()
        assertTrue(rawValues.any { it == "b64:" + encoder.encodeToString("app-secret".toByteArray()) })
        assertTrue(rawValues.any { it == "b64:" + encoder.encodeToString("backup-secret".toByteArray()) })

        assertEquals(loaded, repository.observe(accountId).first())
    }

    @Test
    fun `clear removes all nextcloud fields for that account only`() = runBlocking {
        val store = InMemoryDataStore()
        val repository = NextcloudConfigRepositoryImpl(store, PrefixVault())
        val first = "first@xiaoyu.app"
        val second = "second@xiaoyu.app"
        val config = NextcloudConfig(
            serverUrl = "https://cloud.example.com",
            username = "alice",
            appPassword = "app-secret",
            backupPassword = "backup-secret",
        )
        repository.save(first, config)
        repository.save(second, config)

        repository.clear(first)

        assertNull(repository.load(first))
        assertNull(repository.observe(first).first())
        assertEquals("alice", repository.load(second)?.username)
    }
}
