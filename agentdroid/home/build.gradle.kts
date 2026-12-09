import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.compose)
}

android {
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    buildFeatures {
        compose = true
    }
    namespace = "com.mohabfawzy.agentdroid.home"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// The new home: layout logic, pages, undo queue, seams and strings. No Koin and
// no de.mm20 modules, so the logic stays testable on the plain JVM.
dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activitycompose)

    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundationlayout)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)

    implementation(project(":agentdroid:core"))
    // DuetSession and ReplyResult appear in the seam's public API, so :app:ui sees them through here.
    api(project(":agentdroid:duet"))
    // data and glass types (HomeSettings, OrbMode) appear in this module's public API.
    api(project(":agentdroid:data"))
    api(project(":agentdroid:glass"))

    testImplementation(libs.bundles.compose.tests)
    // PrefsArtifactSourceTest builds AgentdroidPrefs over an in-memory DataStore.
    testImplementation(libs.androidx.datastore)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
