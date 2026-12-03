import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI signs releases with the key in the repository's secrets (see scripts/setup-signing.sh), so
// each new APK installs over the last one. Without it, release builds fall back to the debug key.
val releaseKeystore = System.getenv("UPNEXT_KEYSTORE")?.let(::file)?.takeIf { it.exists() }
val releasePassword = System.getenv("UPNEXT_KEYSTORE_PASSWORD")

android {
    namespace = "com.sidd.upnext"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sidd.upnext"
        minSdk = 26
        targetSdk = 34
        versionCode = System.getenv("UPNEXT_VERSION_CODE")?.toInt() ?: 1
        versionName = "1.0.$versionCode"
    }

    signingConfigs {
        if(releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = "upnext"
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        textReport = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.datastore:datastore-preferences-core:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
