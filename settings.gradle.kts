pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        // Optional regional fallback after the official repositories.
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/central")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Optional regional fallback after the official repositories.
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/central")
    }
}

rootProject.name = "BrigLinK"

// :api 是对外开放扩展契约的独立模块，第三方扩展只需 compileOnly 依赖它，
// 不把宿主实现打进去。宿主与扩展之间只认这里的 interface。
include(":api")
include(":app")

// 示例扩展。它演示第三方如何在不修改宿主的前提下提供引擎与 DLC，
// 只用于学习和验证，发布正式版时可以删掉这一行。
include(":sample-extension")
