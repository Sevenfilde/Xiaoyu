package com.xiaoyu.app

import android.content.Context
import com.xiaoyu.core.data.AndroidChatMediaStore
import com.xiaoyu.core.data.AuthRepositoryImpl
import com.xiaoyu.core.data.ChatBackupRepositoryImpl
import com.xiaoyu.core.data.ChatRepositoryImpl
import com.xiaoyu.core.data.ConfigRepositoryImpl
import com.xiaoyu.core.data.ConnectionManager
import com.xiaoyu.core.data.NextcloudBackupCodec
import com.xiaoyu.core.data.NextcloudBackupManager
import com.xiaoyu.core.data.NextcloudConfigRepositoryImpl
import com.xiaoyu.core.data.sessionDataStore
import com.xiaoyu.core.database.XiaoyuDatabase
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ChatBackupRepository
import com.xiaoyu.core.domain.ChatMediaStore
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.domain.ConfigRepository
import com.xiaoyu.core.domain.NextcloudBackup
import com.xiaoyu.core.domain.NextcloudConfigRepository
import com.xiaoyu.core.domain.NextcloudGateway
import com.xiaoyu.core.domain.SnowLumaGateway
import com.xiaoyu.core.network.NextcloudWebDavClient
import com.xiaoyu.core.network.OneBotClient
import com.xiaoyu.core.security.AesGcmBackupCipher
import com.xiaoyu.core.security.BackupCipher
import com.xiaoyu.core.security.KeystoreSecretVault
import com.xiaoyu.core.security.PasswordHasher
import com.xiaoyu.core.security.Pbkdf2PasswordHasher
import com.xiaoyu.core.security.SecretVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 唯一的依赖装配点：接口在 core:domain，实现在 core:data / core:network / core:security。
 * 没有注解框架和反射，读这个文件就能看清整个 App 是怎么拼起来的。
 */
class AppContainer(
    context: Context,
    secretVault: SecretVault = KeystoreSecretVault(),
) {

    private val applicationContext = context.applicationContext
    private val database = XiaoyuDatabase.create(applicationContext)
    private val dataStore = applicationContext.sessionDataStore
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val passwordHasher: PasswordHasher = Pbkdf2PasswordHasher()
    private val secretVault: SecretVault = secretVault
    private val gateway: SnowLumaGateway = OneBotClient()
    private val backupCipher: BackupCipher = AesGcmBackupCipher()
    private val nextcloudGateway: NextcloudGateway = NextcloudWebDavClient()

    val configRepository: ConfigRepository = ConfigRepositoryImpl(dataStore, secretVault)
    val authRepository: AuthRepository = AuthRepositoryImpl(database.accountDao(), passwordHasher, dataStore)
    val chatRepository: ChatRepository = ChatRepositoryImpl(database)
    val chatBackupRepository: ChatBackupRepository = ChatBackupRepositoryImpl(database)
    val chatMediaStore: ChatMediaStore = AndroidChatMediaStore(applicationContext)
    val nextcloudConfigRepository: NextcloudConfigRepository =
        NextcloudConfigRepositoryImpl(dataStore, secretVault)

    val connectionManager = ConnectionManager(
        authRepository = authRepository,
        configRepository = configRepository,
        chatRepository = chatRepository,
        gateway = gateway,
        mediaStore = chatMediaStore,
        scope = applicationScope,
    )

    val nextcloudBackup: NextcloudBackup = NextcloudBackupManager(
        authRepository = authRepository,
        configRepository = nextcloudConfigRepository,
        chatRepository = chatRepository,
        chatBackupRepository = chatBackupRepository,
        gateway = nextcloudGateway,
        codec = NextcloudBackupCodec(backupCipher),
        scope = applicationScope,
    )
}
