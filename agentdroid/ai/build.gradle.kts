import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.compose)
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

    buildFeatures {
        compose = true
    }
    namespace = "com.mohabfawzy.agentdroid.ai"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// The AI layer: the shared chat model, the Claude stream contract and (in later
// tasks) the provider and chat store. No Koin, no de.mm20 modules, so it can be
// used from any screen without pulling in the graph.
dependencies {
    implementation(project(":agentdroid:core"))
    implementation(project(":agentdroid:data"))
    implementation(project(":agentdroid:glass"))

    implementation(libs.bundles.kotlin)
    implementation(libs.bundles.ktor)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activitycompose)

    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundationlayout)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.bundles.compose.tests)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
