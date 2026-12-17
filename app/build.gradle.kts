import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.lockedin.morning"
    compileSdk = 35

    defaultConfig {
        // Same ID as before, so new builds install over the old app.
        applicationId = "com.lockedin.morning"
        minSdk = 26
        targetSdk = 35
        // Build number from GitHub (matches the "build-N" release), so the app can tell when an update exists.
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = 100 + run
        versionName = "3.0 (build-$run)"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // A fixed signing key (from GitHub secrets) so new builds install over old ones.
    val ksFile = rootProject.file("keystore.jks")
    signingConfigs {
        if (ksFile.exists()) {
            create("fixed") {
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "lockedin"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        // CI publishes the "debug" APK (the workflow runs assembleDebug), so this type is fully
        // optimized: no debugger, R8 shrinking and the baseline profile. It starts and scrolls
        // many times faster than a real debug build.
        debug {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("fixed")
        }
        // For local debugging only: ./gradlew assembleDev
        create("dev") {
            isDebuggable = true
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (ksFile.exists()) signingConfigs.getByName("fixed") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // pdfbox-android brings BouncyCastle, with 6 MB of tables for ciphers that a PDF never uses.
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "org/bouncycastle/**")
        // The text reader for book pages is a native library. Phones are ARM; compressed, the APK is much smaller.
        jniLibs.excludes += setOf("lib/x86/**", "lib/x86_64/**")
        jniLibs.useLegacyPackaging = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    "devImplementation"("androidx.compose.ui:ui-tooling")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")

    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Barcode scanner of Google Play services ("prove you are up"). Needs no camera permission.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Reads the text of a photographed book page, on the phone. The model is in the app: no download and no waiting.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Instant notices for friends and study invites (core/Push.kt).
    implementation("com.google.firebase:firebase-messaging:26.0.3")
    // Reads the text of a PDF for lessons from your own notes.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation("junit:junit:4.13.2")
    // Android's own JSON classes are empty in unit tests.
    testImplementation("org.json:json:20240303")
}
