plugins {
    id("com.android.application") version "9.3.1" apply false
    // AGP 9+ provides built-in Kotlin for Android source sets. The Compose compiler
    // plugin remains versioned with the Kotlin compiler.
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
