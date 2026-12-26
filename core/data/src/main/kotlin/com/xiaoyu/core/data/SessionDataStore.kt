package com.xiaoyu.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "xiaoyu_session")

internal object SessionKeys {
    val currentAccount = stringPreferencesKey("current_account")

    fun wsUrl(accountId: String) = stringPreferencesKey("snowluma.ws_url.$accountId")
    fun token(accountId: String) = stringPreferencesKey("snowluma.token.$accountId")

    fun nextcloudServer(accountId: String) = stringPreferencesKey("nextcloud.server.$accountId")
    fun nextcloudUser(accountId: String) = stringPreferencesKey("nextcloud.user.$accountId")
    fun nextcloudAppPassword(accountId: String) = stringPreferencesKey("nextcloud.app_password.$accountId")
    fun nextcloudBackupPassword(accountId: String) = stringPreferencesKey("nextcloud.backup_password.$accountId")
    fun nextcloudRemoteDir(accountId: String) = stringPreferencesKey("nextcloud.remote_dir.$accountId")
    fun nextcloudAutoBackup(accountId: String) = booleanPreferencesKey("nextcloud.auto_backup.$accountId")
}
