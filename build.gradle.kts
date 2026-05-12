import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
    id("org.jetbrains.changelog")
}

dependencies {
    testImplementation("junit:junit:4.13.2")

    // commonmark-java for rendering markdown (PRD viewer)
    implementation("org.commonmark:commonmark:0.22.0")

    // IntelliJ Platform Gradle Plugin Dependencies Extension
    // https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
    intellijPlatform {
        // Target: PyCharm Community 2025.2 — covers Pro as well via inheritance
        pycharmCommunity("2025.2.6.2")
        testFramework(TestFrameworkType.Platform)
    }
}
