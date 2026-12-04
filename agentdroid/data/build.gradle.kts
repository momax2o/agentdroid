import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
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
    namespace = "com.mohabfawzy.agentdroid.data"

    testOptions {
        unitTests {
            // The corruption handler logs through android.util.Log; plain JVM tests get no-ops.
            isReturnDefaultValues = true
        }
    }
}

// The home data model and its DataStore: no Koin and no de.mm20 modules, so it
// can be used by safe mode and by any screen without pulling in the graph.
dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.datastore)
    implementation(project(":agentdroid:core"))

    testImplementation(libs.junit)
}
