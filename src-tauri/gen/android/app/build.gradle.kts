import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("rust")
}

// An env var that CI sets from a secret that does not exist arrives as an
// empty string, not as null, so `?:` alone would hand Gradle a blank alias or
// password and fail the signing step. Treat blank as absent.
fun envOrNull(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

val tauriProperties = Properties().apply {
    val propFile = file("tauri.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

android {
    compileSdk = 36
    ndkVersion = "27.2.12479018"
    val ndkHome = System.getenv("NDK_HOME")
    if (!ndkHome.isNullOrBlank()) {
        ndkPath = ndkHome
    }
    namespace = "com.rfidresearchgroup.proxmarkstudio"
    defaultConfig {
        manifestPlaceholders["usesCleartextTraffic"] = "false"
        // Fork id, so this build installs alongside an official one. `namespace`
        // stays upstream: it names the Kotlin package and the JNI symbols.
        applicationId = "com.rfidresearchgroup.proxmarkstudio.hckcrk"
        minSdk = 26
        // Google Play requires new apps and app updates to target Android 16
        // (API 36) or higher since 2026-08-31; a lower target is rejected on
        // upload ("Target SDK of artifact is too low").
        targetSdk = 36
        versionCode = tauriProperties.getProperty("tauri.android.versionCode", "1").toInt()
        versionName = tauriProperties.getProperty("tauri.android.versionName", "1.0")
    }
    // Fork release key. Obtainium can only update an installed app in place
    // when every build carries the same certificate, and the upstream default
    // (the auto-generated debug key) differs on every CI runner. Absent env
    // vars leave this unconfigured so local builds still fall back to debug.
    val pm3KeystorePath = envOrNull("PM3X_KEYSTORE")
    val pm3KeystoreConfigured = pm3KeystorePath != null && file(pm3KeystorePath).exists()

    signingConfigs {
        if (pm3KeystoreConfigured) {
            create("pm3release") {
                storeFile = file(pm3KeystorePath)
                storePassword = envOrNull("PM3X_KEYSTORE_PASSWORD")
                keyAlias = envOrNull("PM3X_KEY_ALIAS") ?: "pm3studio"
                // PKCS12 keystores use the store password for the key as well.
                keyPassword = envOrNull("PM3X_KEY_PASSWORD")
                    ?: envOrNull("PM3X_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
            isDebuggable = true
            isJniDebuggable = true
            isMinifyEnabled = false
        }
        getByName("release") {
            // The CI release artifacts are optimized release builds. Until a
            // production keystore is configured, sign them with the standard
            // Android debug key so they remain installable.
            //
            // The Play upload bundle is the exception: it is signed with the
            // upload key by the private release pipeline, and a bundle that
            // already carries the debug certificate cannot be re-signed by
            // simply signing it again (Play rejects multiple certificates).
            // `bundleUniversal*` runs with -Ppm3UnsignedBundle, which leaves
            // the bundle unsigned; the APKs are unaffected because that
            // invocation does not build them.
            signingConfig =
                if (project.hasProperty("pm3UnsignedBundle")) null
                else if (pm3KeystoreConfigured) signingConfigs.getByName("pm3release")
                else signingConfigs.getByName("debug")
            optimization {
               enable = true
            }
            proguardFiles(
                *fileTree(".") {
                  include("**/*.pro")
                  exclude("build/**")
                }.files.toTypedArray()
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
    }
}

rust {
    rootDirRel = "../../../"
}

dependencies {
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.0")
}

apply(from = file("tauri.build.gradle.kts"))



