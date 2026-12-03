// The Android Gradle plugin is declared in :app only, so it is resolved only where an Android SDK
// (and Google's Maven) is available. :core builds anywhere.
plugins {
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
}
