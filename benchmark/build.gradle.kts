plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.mohabfawzy.agentdroid.benchmark"

    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Package under test: the app's measured variants carry the ".benchmark" suffix (see app build file).
        testInstrumentationRunnerArguments["targetAppId"] = "com.mohabfawzy.agentdroid.benchmark"
        // Upstream Kvaesitso release is not profileable; only that error is suppressed. Agentdroid is profileable.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "NOT-PROFILEABLE"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app:app"

    flavorDimensions += "variant"
    productFlavors {
        create("personal") { dimension = "variant" }
        create("play") { dimension = "variant" }
    }

}

baselineProfile {
    // Generate on the connected phone, not a Gradle managed device.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}

