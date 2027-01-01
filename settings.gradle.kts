pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
        // Здесь только NewPipeExtractor и его nanojson.
        maven("https://jitpack.io") { content { includeGroup("com.github.TeamNewPipe") } }
    }
}

rootProject.name = "overdub-android"
include(":app", ":playback", ":storage", ":translation", ":words", ":youtube")

// Компоненты интерфейса: https://github.com/0xDEADCA7/Bitrix-UI-Compose
includeBuild("../Bitrix-UI-Compose")
