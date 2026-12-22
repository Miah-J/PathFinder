plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// Microbenchmarks of the on-device engine (model load, encode, match, effects, gains, plan, the Skills live re-score),
// run on a phone with `./gradlew :microbenchmark:connectedReleaseAndroidTest`. The engine lives in :app, an
// application module a library cannot depend on, so its source files are compiled here as they are (copied by
// engineSources below), with the play flavour's model assets. CI only compiles this module.
android {
    namespace = "ke.ac.strathmore.pathfinder.microbenchmark"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.benchmark.junit4.AndroidBenchmarkRunner"
    }

    // A test APK targets minSdk unless told otherwise, and Play Protect blocks one that targets an old Android.
    testOptions.targetSdk = 35
    lint.targetSdk = 35

    // Measured without the debugger: the test APK is built non-debuggable from the release build type.
    testBuildType = "release"
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    sourceSets {
        getByName("main").java.srcDir(layout.buildDirectory.dir("generated/engine"))
        getByName("androidTest").assets.srcDir(layout.buildDirectory.dir("generated/engineAssets"))
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// The app's engine and what it reads, unchanged. A new file the engine starts to use is added to this list.
val engineSources = tasks.register<Sync>("engineSources") {
    from(rootProject.file("app/src/main/java")) {
        include(
            "ke/ac/strathmore/pathfinder/data/engine/**",
            "ke/ac/strathmore/pathfinder/data/Api.kt",
            "ke/ac/strathmore/pathfinder/data/Calibration.kt",
            "ke/ac/strathmore/pathfinder/data/FamilyFacts.kt",
            "ke/ac/strathmore/pathfinder/data/Matcher.kt",
            "ke/ac/strathmore/pathfinder/data/Models.kt",
            "ke/ac/strathmore/pathfinder/data/ScoreReading.kt",
            "ke/ac/strathmore/pathfinder/data/SkillCatalog.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/engine"))
}
// The play build's assets as the app merges them: the catalog from main, the models and their files from play.
val engineAssets = tasks.register<Sync>("engineAssets") {
    from(rootProject.file("app/src/main/assets")) { include("skill_catalog.json") }
    from(rootProject.file("app/src/play/assets"))
    into(layout.buildDirectory.dir("generated/engineAssets"))
}
tasks.named("preBuild") { dependsOn(engineSources, engineAssets) }

dependencies {
    implementation(libs.gson)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.benchmark.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
}
