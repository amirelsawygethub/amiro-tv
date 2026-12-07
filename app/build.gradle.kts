import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}

val releaseVersion: String = (System.getenv("AMIRO_VERSION") ?: "1.0.0").removePrefix("v")
// 1.2.3 -> 10203: always increases with the version, wherever the APK is built (the TV refuses lower numbers).
val buildNumber: Int = releaseVersion.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    .let { p -> (p.getOrElse(0) { 0 } * 10000) + (p.getOrElse(1) { 0 } * 100) + p.getOrElse(2) { 0 } }

val filterAssetsDir = layout.buildDirectory.dir("generated/filterAssets")

// Bundles current ad-blocking lists into the APK so blocking works from the first launch, offline.
val downloadFilterLists by tasks.registering {
    val out = filterAssetsDir
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile.resolve("filters").apply { mkdirs() }
        mapOf(
            "easylist.txt" to "https://raw.githubusercontent.com/easylist/easylist/gh-pages/easylist.txt",
            "easyprivacy.txt" to "https://raw.githubusercontent.com/easylist/easylist/gh-pages/easyprivacy.txt",
            "ublock-filters.txt" to "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
            "fanboy-annoyance.txt" to "https://raw.githubusercontent.com/easylist/easylist/gh-pages/fanboy-annoyance.txt",
        ).forEach { (name, url) ->
            val text = URI(url).toURL().readText()
            val lines = text.lineSequence().count { it.isNotBlank() && !it.startsWith("!") }
            check(lines >= 1000) { "Filter list $name looks wrong ($lines rules)" }
            dir.resolve(name).writeText(text)
        }
    }
}

android {
    sourceSets["main"].assets.srcDir(filterAssetsDir)
    namespace = "tv.amiro.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "tv.amiro.app"
        minSdk = 28
        targetSdk = 34
        versionCode = buildNumber
        versionName = releaseVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "RELEASES_API", "\"https://api.github.com/repos/amirelsawygethub/amiro-tv/releases/latest\"")
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("AMIRO_KEYSTORE_PATH")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("AMIRO_KEYSTORE_PATH") != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // Optional mirror for Robolectric's Android runtime jars (Maven Central rate-limits large downloads in some networks).
            System.getenv("ROBOLECTRIC_REPO_URL")?.let { test.systemProperty("robolectric.dependency.repo.url", it) }
            test.maxHeapSize = "3g"
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.tv.material)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.webkit)
    implementation(libs.work.runtime)
    implementation(libs.coil.compose)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric) {
        // Native runtime is only needed for NATIVE graphics/SQLite modes; tests use LEGACY (see robolectric.properties).
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.espresso.core)
}

tasks.named("preBuild") { dependsOn(downloadFilterLists) }
