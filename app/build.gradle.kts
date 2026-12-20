import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.naaledu.app"
    // API 37, minor level 1: Compose 1.13.1 (BOM 2026.12.00) requires compiling against 37.1+.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.naaledu.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // R8 + resource shrinking (release-readiness audit). Firestore models are mapped by hand
            // (no toObject reflection); Hilt, Compose, Firebase and Credential Manager ship consumer rules.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // Signed with the debug keystore whose SHA-1/SHA-256 is registered in Firebase,
            // so the release APK installs directly and Google Sign-In works.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "ta")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric Compose UI tests (360dp / fontScale 1.3 / ta) need merged resources.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // README screenshots: ./gradlew testDebugUnitTest -PreadmeShots --tests "*ReadmeScreenshotTest*"
            if (project.hasProperty("readmeShots")) {
                test.systemProperty("naaledu.readmeShots", rootProject.file("docs/screenshots").absolutePath)
                test.outputs.upToDateWhen { false }
            }
            // Robolectric 4.18 URL-encodes a space in user.home ("C:\Users\A B" -> "A%20B") and then
            // cannot open its own android-all runtime jar. Give the test JVM a space-free home when needed;
            // Robolectric downloads/caches its runtime under <that home>/.m2. See BUILD_NOTES.md (Run 3).
            val realHome = System.getProperty("user.home")
            if (realHome.contains(' ')) {
                val testHome = rootProject.layout.projectDirectory.dir(".gradle/test-home").asFile
                testHome.mkdirs()
                test.systemProperty("user.home", testHome.absolutePath)
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.datastore.preferences)

    // Firebase — Spark plan, main modules only (no firebase-storage, no -ktx).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    implementation(libs.coil.compose)
    implementation(libs.zxing.core)
    implementation(libs.play.services.code.scanner)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
