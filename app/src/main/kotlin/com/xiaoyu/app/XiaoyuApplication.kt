package com.xiaoyu.app

import android.app.Application

open class XiaoyuApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.connectionManager.start()
        container.nextcloudBackup.start()
    }

    /** 默认使用 Android Keystore；测试子类可以替换成内存实现。 */
    protected open fun createContainer(): AppContainer = AppContainer(this)
}
