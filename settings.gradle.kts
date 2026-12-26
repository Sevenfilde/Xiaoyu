pluginManagement {
    repositories {
        // 国内镜像优先，官方仓库兜底；如镜像不可用会自动回退。
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "Xiaoyu"

include(":app")
include(":core:model")
include(":core:domain")
include(":core:security")
include(":core:database")
include(":core:network")
include(":core:data")
include(":core:ui")
include(":feature:auth")
include(":feature:home")
include(":feature:chat")
