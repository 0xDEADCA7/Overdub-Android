import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.jvm)
    alias(libs.plugins.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget = JvmTarget.JVM_17
}

kotlin.compilerOptions.optIn.add("kotlinx.serialization.ExperimentalSerializationApi")

dependencies {
    implementation(project(":words"))
    api(libs.okhttp)
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    implementation(libs.serialization.protobuf)
    testImplementation(libs.junit)
}
