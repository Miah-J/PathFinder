plugins {
    alias(libs.plugins.android.test)
}

// Macrobenchmarks and the baseline profile generator. They drive the play flavour's `benchmark` build (R8 on, debug
// key, profileable, id suffix ".bench") on a real phone; the generator drives `nonMinifiedBenchmark`, whose profile
// keeps source names. Run one build type at a time:
//   ./gradlew :benchmark:connectedBenchmarkAndroidTest
//   ./gradlew :benchmark:connectedNonMinifiedBenchmarkAndroidTest \
//       -Pandroid.testInstrumentationRunnerArguments.class=ke.ac.strathmore.pathfinder.benchmark.BaselineProfileGenerator
// then run tools/trim_baseline_profile.py on the generated *-baseline-prof.txt from
// build/outputs/connected_android_test_additional_output. It writes app/src/play/baselineProfiles/baseline-prof.txt
// without the Compose rules its libraries already ship. CI only compiles this module.
android {
    namespace = "ke.ac.strathmore.pathfinder.benchmark"
    compileSdk = 37

    defaultConfig {
        minSdk = 28
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The app has two flavours; these benchmarks measure the public one.
        missingDimensionStrategy("audience", "play")
    }

    buildTypes {
        // A com.android.test module needs build types with the names of the app's build types it targets.
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        create("nonMinifiedBenchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Only the benchmark build types make sense here: a debug app would measure the debugger, not the app.
androidComponents {
    beforeVariants(selector().withBuildType("debug")) { it.enable = false }
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.espresso.core)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
