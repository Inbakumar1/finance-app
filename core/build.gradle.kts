import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17); allWarningsAsErrors.set(true) }
}

dependencies {
    // api: the app reads the reward rule types, which are serializable.
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Tests read synthetic fixtures only; real exports are blocked by .gitignore.
    systemProperty("fixtures.dir", rootProject.file("test-fixtures").absolutePath)
    // Optional local check against a real export. Path comes from the environment, never from the repo.
    systemProperty("backup.csv", System.getenv("BACKUP_CSV") ?: "")
    testLogging { events("failed"); showStandardStreams = true }
}
