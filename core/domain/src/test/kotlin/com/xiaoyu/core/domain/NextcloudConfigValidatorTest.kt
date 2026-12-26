package com.xiaoyu.core.domain

import com.xiaoyu.core.model.NextcloudConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextcloudConfigValidatorTest {

    @Test
    fun `normalizes server url and remote directory`() {
        assertEquals("https://cloud.example.com", NextcloudConfigValidator.normalizeServerUrl(" cloud.example.com/ "))
        assertEquals("https://example.com/nextcloud", NextcloudConfigValidator.normalizeServerUrl("https://example.com/nextcloud/"))
        assertEquals("http://192.168.1.10:8080", NextcloudConfigValidator.normalizeServerUrl("http://192.168.1.10:8080/"))
        assertEquals("Xiaoyu", NextcloudConfigValidator.normalizeRemoteDir("  "))
        assertEquals("Xiaoyu/Backup/2026", NextcloudConfigValidator.normalizeRemoteDir("/Xiaoyu//Backup/2026/"))
    }

    @Test
    fun `validates server url`() {
        assertNull(NextcloudConfigValidator.validateServerUrl("https://cloud.example.com"))
        assertNull(NextcloudConfigValidator.validateServerUrl("http://192.168.1.10:8080/nextcloud"))
        assertNull(NextcloudConfigValidator.validateServerUrl("https://[2001:db8::1]:443"))

        assertEquals("请输入 Nextcloud 服务器地址", NextcloudConfigValidator.validateServerUrl("  "))
        assertNotNull(NextcloudConfigValidator.validateServerUrl("ftp://cloud.example.com"))
        assertNotNull(NextcloudConfigValidator.validateServerUrl("https://"))
        assertNotNull(NextcloudConfigValidator.validateServerUrl("https://cloud.example.com:99999"))
        assertNotNull(NextcloudConfigValidator.validateServerUrl("https://cloud.example.com?a=1"))
        assertNotNull(NextcloudConfigValidator.validateServerUrl("https://bad host"))
    }

    @Test
    fun `validates username and app password`() {
        assertNull(NextcloudConfigValidator.validateUsername("alice"))
        assertEquals("请输入 Nextcloud 用户名", NextcloudConfigValidator.validateUsername("  "))
        assertNotNull(NextcloudConfigValidator.validateUsername("bad\nname"))

        assertNull(NextcloudConfigValidator.validateAppPassword("app-password"))
        assertEquals("请输入 Nextcloud 应用密码", NextcloudConfigValidator.validateAppPassword(""))
    }

    @Test
    fun `validates backup password`() {
        assertNull(NextcloudConfigValidator.validateBackupPassword("12345678"))
        assertEquals("请设置备份密码", NextcloudConfigValidator.validateBackupPassword(""))
        assertNotNull(NextcloudConfigValidator.validateBackupPassword("1234567"))
        assertNotNull(NextcloudConfigValidator.validateBackupPassword("        "))
        assertNotNull(NextcloudConfigValidator.validateBackupPassword("a".repeat(129)))
    }

    @Test
    fun `validates remote directory`() {
        assertNull(NextcloudConfigValidator.validateRemoteDir("Xiaoyu"))
        assertNull(NextcloudConfigValidator.validateRemoteDir("Xiaoyu/备份"))
        assertNotNull(NextcloudConfigValidator.validateRemoteDir("../escape"))
        assertNotNull(NextcloudConfigValidator.validateRemoteDir("Xiaoyu\\Backup"))
        assertNotNull(NextcloudConfigValidator.validateRemoteDir("a".repeat(201)))
    }

    @Test
    fun `collects validation errors for a full config`() {
        val invalid = NextcloudConfig(
            serverUrl = "",
            username = "",
            appPassword = "",
            backupPassword = "short",
            remoteDir = "..",
        )
        val errors = NextcloudConfigValidator.validate(invalid)
        assertEquals(5, errors.size)
        assertTrue(errors.any { it.contains("备份密码") })

        val valid = NextcloudConfig(
            serverUrl = "https://cloud.example.com",
            username = "alice",
            appPassword = "app-password",
            backupPassword = "backup-pass-1",
            remoteDir = "Xiaoyu",
        )
        assertTrue(NextcloudConfigValidator.validate(valid).isEmpty())
    }
}
