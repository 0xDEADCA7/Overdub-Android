import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget = JvmTarget.JVM_17
}

dependencies {
    testImplementation(libs.junit)
}

// Тест ищет надписи во всех модулях, поэтому зависит и от их кода.
tasks.test {
    val sources = fileTree(rootDir) { include("*/src/main/kotlin/**/*.kt") }
    inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
}
