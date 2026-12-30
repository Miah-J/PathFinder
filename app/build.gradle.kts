import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
    alias(libs.plugins.roborazzi)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
// Retrofit needs the base URL to end with "/".
val apiBaseUrl = (localProperties.getProperty("pathfinder.apiBaseUrl") ?: "https://pathfinder-xwsf.onrender.com/").trim().trimEnd('/') + "/"
// The key the study server expects in X-PathFinder-Key. Only participant builds set it; it is never committed.
val studyApiKey = (localProperties.getProperty("pathfinder.studyKey") ?: "").trim()
    .replace("\\", "\\\\").replace("\"", "\\\"")

// The upload key for Google Play (docs/store/README.md): four settings, from a properties file outside the repository or
// from environment variables. Without them a play release is built unsigned, as on GitHub. Nothing here prints a value.
val uploadKeyFile = File(
    System.getenv("PATHFINDER_UPLOAD_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.pathfinder/upload-key.properties"
)
val uploadKeyProperties = Properties().apply {
    if (uploadKeyFile.isFile) uploadKeyFile.inputStream().use { load(it) }
}
val uploadKey: Map<String, String> = mapOf(
    "storeFile" to "PATHFINDER_UPLOAD_STORE_FILE",
    "storePassword" to "PATHFINDER_UPLOAD_STORE_PASSWORD",
    "keyAlias" to "PATHFINDER_UPLOAD_KEY_ALIAS",
    "keyPassword" to "PATHFINDER_UPLOAD_KEY_PASSWORD",
).mapValues { (name, variable) -> (System.getenv(variable) ?: uploadKeyProperties.getProperty(name)).orEmpty() }
    .filterValues { it.isNotBlank() }
if (uploadKey.isNotEmpty() && uploadKey.size < 4) {
    throw GradleException(
        "The upload key is only partly set up. Missing: " +
            (setOf("storeFile", "storePassword", "keyAlias", "keyPassword") - uploadKey.keys).joinToString()
    )
}

android {
    namespace = "ke.ac.strathmore.pathfinder"
    compileSdk = 37

    defaultConfig {
        applicationId = "ke.ac.strathmore.pathfinder"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "0.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Where the model API runs. Without `pathfinder.apiBaseUrl` in local.properties (not committed) the app calls
        // the API on Render. For local development set it to http://10.0.2.2:8000/ (your computer, seen from the
        // Android emulator) or to a laptop's Wi-Fi IP for a real phone, and run `uvicorn serve:app` from ml/.
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    signingConfigs {
        if (uploadKey.isNotEmpty()) {
            create("upload") {
                storeFile = File(uploadKey.getValue("storeFile"))
                storePassword = uploadKey.getValue("storePassword")
                keyAlias = uploadKey.getValue("keyAlias")
                keyPassword = uploadKey.getValue("keyPassword")
            }
        }
    }

    // Two audiences. `study` is the participant build: id, version and behaviour exactly as 0.5.0. `play` is the
    // public app, with an id of its own that must never change once people have it. The two install side by side.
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
            applicationId = "io.github.miah_j.pathfinder"
            // Every public build needs a higher code than the last; the development builds before 1.0.0 all had 3.
            versionCode = 4
            versionName = "1.0.0"
            // The public app never carries the study key, whatever local.properties says (checked below).
            buildConfigField("String", "STUDY_API_KEY", "\"\"")
            // Matches are worked out on the phone from assets/model.pfm (LocalMatcher), so nothing needs a connection.
            buildConfigField("String", "MATCHER", "\"local\"")
            // Nothing in play calls a server, so the study one's address stays out of the public app.
            buildConfigField("String", "API_BASE_URL", "\"https://localhost/\"")
            // Signs the release only: the debug and benchmark build types bring the debug key.
            signingConfig = signingConfigs.findByName("upload")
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
        // The benchmark build without R8, for generating the baseline profile only: the profile is written with the
        // source names, and R8 renames its rules along with the code when a minified build packs it.
        create("nonMinifiedBenchmark") {
            initWith(getByName("benchmark"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
        }
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        // Any new lint warning fails the build. Issues that predate this rule are listed in lint-baseline.xml (shared
        // by both flavours); fix one and delete its entry. Severity tweaks live in lint.xml.
        warningsAsErrors = true
        abortOnError = true
        baseline = file("lint-baseline.xml")
        lintConfig = file("lint.xml")
    }
    testOptions {
        // Robolectric screenshot tests inflate the real layouts, themes and fonts.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxHeapSize = "2g" }
    }
    sourceSets {
        // MigrationTestHelper reads the exported Room schemas from the test APK's assets.
        getByName("androidTest").assets.directories.add("schemas")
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

// detekt runs over every Kotlin source set, both flavours and all tests. Findings that predate it are recorded in
// config/detekt-baseline.xml; only new ones fail `./gradlew detekt` (also part of `check`).
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
    baseline = rootProject.file("config/detekt-baseline.xml")
    source.setFrom(
        "src/main/java", "src/study/java", "src/play/java",
        "src/test/java", "src/testStudy/java", "src/testPlay/java", "src/androidTest/java",
        "src/androidTestStudy/java", "src/androidTestPlay/java",
    )
    parallel = true
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "17"
    reports {
        html.required.set(true)
        xml.required.set(true)
        sarif.required.set(true)
        txt.required.set(false)
        md.required.set(false)
    }
}
tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
    jvmTarget = "17"
}

// Screenshot goldens (app/src/test/.../screens). Every unit test run compares against them
// (roborazzi.test.verify=true in gradle.properties), so a changed colour, font or layout fails the build and leaves
// a *_compare.png diff under build/outputs/roborazzi. Re-record on purpose with
// `./gradlew recordRoborazziStudyDebug recordRoborazziPlayDebug`.
roborazzi {
    outputDir.set(file("src/test/snapshots"))
}

ksp {
    // Room writes one JSON per database version here; MigrationTest reads them.
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Not there by itself until the variants are made: the previews' tooling goes into play's debug build only.
val playDebugImplementation: Configuration by configurations.creating

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    // Pinned above Material's 1.5.0: see gradle/libs.versions.toml.
    implementation(libs.androidx.transition)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.recyclerview)
    // The Career family pager (play). Material already brings 1.1.0-beta02; this pins the stable release.
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // Room (offline storage of runs, saved families and feedback)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    constraints {
        // Navigation brings an older one, which breaks the migration tests: see gradle/libs.versions.toml.
        implementation(libs.kotlinx.serialization.core)
    }

    // WorkManager (sends study participants' runs and feedback once the phone is online)
    implementation(libs.androidx.work.runtime.ktx)

    // Installs the baseline profile (src/play/baselineProfiles) on sideloaded installs too, so startup and the first
    // screens run compiled. Play only: the study build stays as 0.5.x shipped.
    "playImplementation"(libs.androidx.profileinstaller)

    // Compose, for play's Journey screen only (src/play/java/.../ui/journey). The compiler plugin works on the whole
    // module and looks for the runtime, so study compiles against it; nothing of Compose is packed into the study app.
    "playImplementation"(platform(libs.androidx.compose.bom))
    "playImplementation"(libs.androidx.compose.material3)
    "playImplementation"(libs.androidx.compose.ui.tooling.preview)
    playDebugImplementation(libs.androidx.compose.ui.tooling)
    listOf("studyCompileOnly", "testStudyCompileOnly", "androidTestStudyCompileOnly").forEach { configuration ->
        configuration(platform(libs.androidx.compose.bom))
        configuration(libs.androidx.compose.runtime)
    }
    "testPlayImplementation"(platform(libs.androidx.compose.bom))
    "testPlayImplementation"(libs.androidx.compose.ui.test.junit4)
    "androidTestPlayImplementation"(platform(libs.androidx.compose.bom))
    "androidTestPlayImplementation"(libs.androidx.compose.ui.test.junit4)

    // Retrofit (calls the FastAPI /recommend endpoint)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.gson)

    // JVM tests (skill catalog, API client)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    // Screenshot tests (Robolectric renders the screens on the JVM, Roborazzi compares them with the goldens)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.test.ext.junit)

    // Instrumented tests (Room migrations)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.okhttp.mockwebserver)
}
