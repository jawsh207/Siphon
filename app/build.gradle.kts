plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// version.txt: line 1 is the version code, line 2 the version name.
val versionLines = rootProject.file("version.txt").readLines().map { it.trim() }

// Which NewPipe Extractor to build with. Normally the release named in libs.versions.toml.
// When YouTube breaks and the fix is only on the extractor's dev branch, a commit can be used
// instead: -PextractorCommit=<hash> for a one-off try (the nightly check does this), or the
// hash in extractor-hotfix.txt for a shipped hotfix. JitPack builds any commit on request.
val extractorCommit: String? = (findProperty("extractorCommit") as String?)?.trim()?.ifEmpty { null }
    ?: rootProject.file("extractor-hotfix.txt").takeIf { it.exists() }
        ?.readLines()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }

android {
    namespace = "app.tube.siphon"
    // Material 3 Expressive (1.5) needs compileSdk 37 and AGP 9.1+; Compose 1.13 needs Android
    // 37's first minor update (37.1) to compile against.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.tube.siphon"
        minSdk = 36 // Android 16 and up
        targetSdk = 36
        versionCode = versionLines[0].toInt()
        versionName = versionLines[1]
        ndk {
            abiFilters += "arm64-v8a"
            // CI's launch check runs on an x86_64 emulator.
            if (project.hasProperty("emulatorAbi")) abiFilters += "x86_64"
        }
        // Shown in Settings → About, so a bug report says exactly which extractor it ran.
        buildConfigField("String", "EXTRACTOR_VERSION", "\"${extractorCommit ?: libs.versions.newpipeExtractor.get()}\"")
    }

    // Unit tests run on the computer, not a phone. Android calls the tested code happens to make
    // return empty defaults instead of failing.
    testOptions { unitTests.isReturnDefaultValues = true }

    // CI supplies the key through ORG_GRADLE_PROJECT_RELEASE_* (the dev key for test builds,
    // the release key for releases). Without it, builds are signed with the debug key.
    val storeFilePath = findProperty("RELEASE_STORE_FILE") as String?
    signingConfigs {
        if (storeFilePath != null) {
            create("ci") {
                storeFile = file(storeFilePath)
                storePassword = findProperty("RELEASE_STORE_PASSWORD") as String?
                keyAlias = findProperty("RELEASE_KEY_ALIAS") as String?
                keyPassword = findProperty("RELEASE_KEY_PASSWORD") as String?
            }
        }
    }

    buildTypes {
        release {
            // R8: shrink, optimize and obfuscate; drop unused resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("ci") ?: signingConfigs.getByName("debug")
        }
        // Test builds: quick to build and inspectable, with their own app id so they install
        // beside the release.
        create("dev") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = true
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            matchingFallbacks += "release"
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
}

// Room writes each database version's layout to app/schemas, so later versions can be checked
// against it and migrations tested. Room's own plugin does this (rather than a plain KSP
// setting) because it keeps each build type's copy apart; with one shared folder, two build
// types compiled at once read each other's half-written files.
room {
    schemaDirectory("$projectDir/schemas")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Subscriptions, feed, history and playlists, kept on the phone.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Refreshing the subscription feed in the background.
    implementation(libs.androidx.work.runtime)

    // Playing videos: ExoPlayer, HLS for live streams, DASH for YouTube's separate video and audio, a media session for the notification,
    // lock screen and background play, the player view, and fetching over the app's OkHttp.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.datasource.okhttp)

    // Reading YouTube's pages: the extractor parses them, OkHttp fetches them.
    if (extractorCommit != null) {
        implementation("com.github.teamnewpipe:NewPipeExtractor:$extractorCommit")
    } else {
        implementation(libs.newpipe.extractor)
    }
    implementation(libs.okhttp)
    // Reading and writing subscription files (NewPipe's JSON format).
    implementation(libs.kotlinx.serialization.json)
    // Loading and caching thumbnails and avatars, over the same OkHttp.
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
}

// APKs are named siphon-dev.apk, siphon-release.apk and so on.
base.archivesName.set("siphon")

tasks.withType<Test>().configureEach {
    // A failing unit test prints what was expected and what came out, so CI can show it.
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.SHORT
    }
    // The live YouTube tests (LiveYouTubeTest) only run with -Plive; otherwise they're skipped,
    // so ordinary builds don't depend on YouTube being reachable.
    systemProperty("siphon.live", (findProperty("live") != null).toString())
    if (findProperty("live") != null) outputs.upToDateWhen { false }
}
