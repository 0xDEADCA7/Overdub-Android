import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.jvm) apply false
    alias(libs.plugins.serialization) apply false
}

subprojects {
    tasks.withType<Test>().configureEach {
        // Ссылка для проверки на настоящих YouTube и Яндексе: ./gradlew test -Plive=https://youtu.be/...
        providers.gradleProperty("live").orNull?.let { systemProperty("live", it) }
        testLogging {
            showStandardStreams = true
            exceptionFormat = TestExceptionFormat.FULL
        }
    }
}
