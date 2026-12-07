import java.io.File
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "tv.amiro.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "tv.amiro.app"
        minSdk = 28
        targetSdk = 34
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0"
        buildConfigField("String", "RELEASES_REPO", "\"" + (providers.gradleProperty("releasesRepo").orNull ?: "amirelsawygethub/amiro-tv") + "\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val keystore = System.getenv("KEYSTORE_FILE")
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
}

// Ad-block lists are downloaded at build time into generated assets; the build fails if any list looks wrong.
val filterLists = mapOf(
    "easylist.txt" to "https://easylist.to/easylist/easylist.txt",
    "easyprivacy.txt" to "https://easylist.to/easylist/easyprivacy.txt",
    "ublock-filters.txt" to "https://ublockorigin.github.io/uAssets/filters/filters.txt",
    "fanboy-annoyance.txt" to "https://secure.fanboy.co.nz/fanboy-annoyance.txt",
)
val filterAssetsDir = layout.buildDirectory.dir("generated/filterAssets")
val downloadFilterLists by tasks.registering {
    description = "Downloads the bundled ad-block filter lists."
    val outDir = filterAssetsDir
    val skip = providers.gradleProperty("skipFilterDownload").isPresent
    inputs.property("lists", filterLists)
    inputs.property("skip", skip)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().dir("filters").asFile
        dir.mkdirs()
        if (skip) return@doLast
        filterLists.forEach { (name, url) ->
            val text = URI(url).toURL().openStream().use { it.readBytes().toString(Charsets.UTF_8) }
            val lines = text.lineSequence().count { it.isNotBlank() && !it.startsWith("!") }
            if (lines < 1000 || text.trimStart().startsWith("<")) throw GradleException("Filter list $name from $url looks wrong ($lines rules)")
            File(dir, name).writeText(text)
        }
    }
}
android.sourceSets["main"].assets.srcDir(filterAssetsDir)
tasks.named("preBuild") { dependsOn(downloadFilterLists) }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.tv.material)
    implementation(libs.activity.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    implementation(libs.coil.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.work.runtime)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.espresso.core)
    debugImplementation(libs.compose.ui.test.manifest)
}
