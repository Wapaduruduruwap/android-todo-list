plugins {
    kotlin("jvm") version "2.1.10"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.json:json:20240303")
}

kotlin {
    jvmToolchain(17)
    // Pure Kotlin/JVM; each code file is kept separately at the repository root.
    sourceSets.named("main") {
        kotlin.setSrcDirs(listOf("."))
        kotlin.include("Main.kt", "Color.kt", "Importance.kt", "TodoItem.kt", "TodoItemJson.kt", "FileStorage.kt")
    }
    sourceSets.named("test") {
        kotlin.setSrcDirs(listOf("."))
        kotlin.include("HomeworkChecks.kt")
    }
}

application {
    mainClass.set("todo.MainKt")
}

val verifyHomework by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("todo.HomeworkChecksKt")
}

tasks.check {
    dependsOn(verifyHomework)
}

