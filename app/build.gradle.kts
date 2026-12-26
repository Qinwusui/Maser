import java.util.Properties
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Release configuration lives in a local, ignored file or in CI environment variables.
val localRelease = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.reader(Charsets.UTF_8).use { load(it) }
}
fun releaseValue(name: String, env: String): String =
    providers.environmentVariable(env).orNull ?: localRelease.getProperty(name).orEmpty()
val keystorePath = releaseValue("storeFile", "MASER_KEYSTORE_FILE")
val releaseAlias = releaseValue("keyAlias", "MASER_KEY_ALIAS")
val keyPass = releaseValue("keyPassword", "MASER_KEY_PASSWORD")
val storePass = releaseValue("storePassword", "MASER_STORE_PASSWORD")
val signingReady = listOf(keystorePath, releaseAlias, keyPass, storePass).all { it.isNotEmpty() }
val apiBase = releaseValue("apiBaseUrl", "MASER_API_BASE_URL").ifEmpty { "https://example.invalid" }
require(Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(apiBase) && URI(apiBase).host != null)
val patchPin = releaseValue("patchPublicKey", "MASER_PATCH_PUBLIC_KEY")
require(patchPin.isEmpty() || patchPin.matches(Regex("[A-Za-z0-9+/]{43}=")))
val vpnPin = providers.gradleProperty("maser.vpnPublicKey").orElse(releaseValue("vpnPublicKey", "MASER_VPN_PUBLIC_KEY")).get()
val debugVpnPin = providers.gradleProperty("maser.debugVpnPublicKey").orElse(vpnPin).get()
require(debugVpnPin.isEmpty() || debugVpnPin.matches(Regex("[A-Za-z0-9+/]{43}=")))
require(vpnPin.isEmpty() || vpnPin.matches(Regex("[A-Za-z0-9+/]{43}=")))
android {
    namespace = "xyz.liusui.maser.n2n"
    ndkVersion = "27.3.13750724"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "xyz.liusui.maser.n2n"
        minSdk = 24
        buildConfigField("String", "VPN_PUBLIC_KEY", "\"$vpnPin\"")
        buildConfigField("String", "PATCH_PUBLIC_KEY", "\"$patchPin\"")
        manifestPlaceholders["inviteHost"] = URI(apiBase).host
        buildConfigField("String", "INVITE_HOST", "\"${URI(apiBase).host}\"")
        targetSdk = 36
        versionCode = 11
        versionName = "1.4.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"$apiBase\"")
        ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        if (signingReady) create("release") {
            keyAlias = releaseAlias
            enableV2Signing = true
            enableV3Signing = true
            keyPassword = keyPass
            storeFile = rootProject.file(keystorePath)
            storePassword = storePass
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingReady) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            buildConfigField("String", "VPN_PUBLIC_KEY", "\"$debugVpnPin\"")
            if (signingReady) signingConfig = signingConfigs.getByName("release")
            providers.gradleProperty("maser.debugApiBaseUrl").orNull?.let {
                require(Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(it))
                buildConfigField("String", "API_BASE_URL", "\"$it\"")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    if (providers.gradleProperty("maser.localVpn").orNull == "true") {
        sourceSets.getByName("debug").apply {
            manifest.srcFile(rootProject.file("build/vpn-debug/AndroidManifest.xml"))
            res.srcDir(rootProject.file("build/vpn-debug/res"))
        }
        sourceSets.getByName("androidTest").assets.srcDir(rootProject.file("build/vpn-debug/test-assets"))
    } else sourceSets.getByName("androidTest").assets.srcDir(rootProject.file("build/vpn-test-assets"))
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        jniLibs.useLegacyPackaging = false
        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/INDEX.LIST", "META-INF/DEPENDENCIES")
    }
}
room3 { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(project(":vpn-api"))
    implementation(project(":vpnlib"))
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.room3:room3-runtime:3.0.3")
    ksp("androidx.room3:room3-compiler:3.0.3")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.datastore:datastore:1.3.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation(platform("io.insert-koin:koin-bom:4.2.2"))
    implementation("io.insert-koin:koin-android")
    implementation("io.insert-koin:koin-androidx-workmanager")
    implementation(platform("io.ktor:ktor-bom:3.6.3"))
    implementation("io.ktor:ktor-client-okhttp")
    implementation("io.ktor:ktor-client-content-negotiation")
    implementation("io.ktor:ktor-serialization-kotlinx-json")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.ktor:ktor-client-mock")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

val testNativeBsdiff by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks the embedded C BSDIFF40 decoder with a Go-generated fixture."
    workingDir(rootProject.projectDir)
    commandLine("sh", "tools/test-bspatch.sh")
}
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn(testNativeBsdiff) }

// Do not produce a release that cannot authenticate any engine.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        require(signingReady && apiBase != "https://example.invalid" && patchPin.isNotBlank() && vpnPin.isNotBlank()) {
            "Release requires signing credentials, HTTPS origin and distinct patch/VPN public keys (see keystore.properties.example)"
        }
        require(patchPin != vpnPin) { "APK and VPN signing keys must be different" }
    }
}
