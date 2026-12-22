import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
// Retrofit needs the base URL to end with "/".
val apiBaseUrl = (localProperties.getProperty("pathfinder.apiBaseUrl") ?: "https://pathfinder-api-ke.azurewebsites.net/").trim().trimEnd('/') + "/"
// The key the study server expects in X-PathFinder-Key. Only participant builds set it; it is never committed.
val studyApiKey = (localProperties.getProperty("pathfinder.studyKey") ?: "").trim()
    .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "ke.ac.strathmore.pathfinder"
    compileSdk = 35

    defaultConfig {
        applicationId = "ke.ac.strathmore.pathfinder"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "0.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Where the model API runs. Without `pathfinder.apiBaseUrl` in local.properties (not committed) the app calls
        // the API on Azure. For local development set it to http://10.0.2.2:8000/ (your computer, seen from the
        // Android emulator) or to a laptop's Wi-Fi IP for a real phone, and run `uvicorn serve:app` from ml/.
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    // Two audiences. `study` is the participant build: id, version and behaviour exactly as 0.5.0. `play` is the
    // public app in progress; its id suffix lets it install beside a study install until decision U1 sets its own id.
    flavorDimensions += "audience"
    productFlavors {
        create("study") {
            dimension = "audience"
            // Phase 2 study sync. Set `pathfinder.studyKey=...` in local.properties for participant builds; without it
            // the Profile screen has no study section and nothing is ever synced.
            buildConfigField("String", "STUDY_API_KEY", "\"$studyApiKey\"")
            // Matches come from the model API (data/Matcher.kt, RemoteMatcher).
            buildConfigField("String", "MATCHER", "\"remote\"")
        }
        create("play") {
            dimension = "audience"
            applicationIdSuffix = ".play"
            versionName = "0.6.0-dev"
            // The public app never carries the study key, whatever local.properties says (checked below).
            buildConfigField("String", "STUDY_API_KEY", "\"\"")
            // Matches are worked out on the phone from assets/model.pfm (LocalMatcher), so nothing needs a connection.
            buildConfigField("String", "MATCHER", "\"local\"")
        }
    }

    buildTypes {
        release {
            // R8 shrinks and renames the code and drops unused resources. Classes Gson reads by field name are kept
            // in proguard-rules.pro; a class missing there fails only in a minified build.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build as users get it, signed with the debug key so it installs for checks and benchmarks.
        // Its ".bench" suffix keeps it beside the study and play installs; profileable comes from src/benchmark.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".bench"
            isDebuggable = false
        }
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    sourceSets {
        // MigrationTestHelper reads the exported Room schemas from the test APK's assets.
        getByName("androidTest").assets.srcDirs(files("$projectDir/schemas"))
    }
}

// A play release must never carry the study key: its build stops if any change (a flavour, a build type, a
// default) ever gives it one. The value is the variant's final BuildConfig field, read when the build runs.
androidComponents {
    onVariants(selector().withFlavor("audience" to "play").withBuildType("release")) { variant ->
        val fields = variant.buildConfigFields
        val check = tasks.register("check${variant.name.replaceFirstChar { it.uppercase() }}HasNoStudyKey") {
            doLast {
                val key = fields?.get()?.get("STUDY_API_KEY")?.value?.toString()
                if (key != "\"\"") {
                    throw GradleException(
                        "The ${variant.name} build would carry a study key (STUDY_API_KEY = $key). The play flavour " +
                            "must set it to the empty string: participant keys belong in study builds only."
                    )
                }
            }
        }
        tasks.matching { it.name == "pre${variant.name.replaceFirstChar { c -> c.uppercase() }}Build" }
            .configureEach { dependsOn(check) }
    }
}

ksp {
    // Room writes one JSON per database version here; MigrationTest reads them.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.13.0")
    // Material brings Transition 1.5.0, which ignores animateToEnd() on a seekable transition that has not started
    // yet. A pop from the back key or button then froze half way. 1.5.1 fixes it (b/338624457).
    implementation("androidx.transition:transition:1.5.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    // The Career family pager (play). Material already brings 1.1.0-beta02; this pins the stable release.
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.8.9")
    implementation("androidx.navigation:navigation-ui-ktx:2.8.9")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Room (offline storage of runs, saved families and feedback)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // WorkManager (sends study participants' runs and feedback once the phone is online)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Retrofit (calls the FastAPI /recommend endpoint)
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // JVM tests (skill catalog, API client). mockwebserver 3.14.9 matches the OkHttp that Retrofit 2.11 uses.
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:3.14.9")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    // Instrumented tests (Room migrations)
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
