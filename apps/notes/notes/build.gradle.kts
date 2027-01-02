import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.moss.notes"
    compileSdk = 37
    ndkVersion = "27.1.12297006"

    defaultConfig {
        applicationId = "com.moss.notes"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.1"
        buildConfigField("String", "UPDATE_REPO", "\"lingqi0001/AirDone\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Release signing material lives outside the repo: ~/.notes-signing/signing.properties
    val signingProps = Properties().apply {
        val f = File(System.getProperty("user.home"), ".notes-signing/signing.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (signingProps.getProperty("storeFile") != null) {
            create("notesRelease") {
                storeFile = File(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("notesRelease")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

val rustDir = rootProject.file("rust")
val arm64So = file("src/main/jniLibs/arm64-v8a/libquince_mobile.so")
val x86So = file("src/main/jniLibs/x86_64/libquince_mobile.so")
val generatedBindings = file("src/main/kotlin/uniffi/quince_mobile/quince_mobile.kt")
val forceRebuildRust = providers.gradleProperty("rebuildRust").isPresent

val buildEngine by tasks.registering(Exec::class) {
    onlyIf { forceRebuildRust || !arm64So.exists() || !x86So.exists() }
    workingDir = rustDir
    environment("CARGO_TARGET_DIR", File(rustDir, "target-android").path)
    environment("CARGO_PROFILE_RELEASE_STRIP", "debuginfo")
    environment("ANDROID_HOME", "/opt/homebrew/share/android-commandlinetools")
    environment("ANDROID_NDK_HOME", "/opt/homebrew/share/android-commandlinetools/ndk/27.1.12297006")
    val pathEnv = "${System.getProperty("user.home")}/.cargo/bin:/opt/homebrew/opt/rustup/bin:${System.getenv("PATH") ?: ""}"
    environment("PATH", pathEnv)
    commandLine(
        "cargo", "ndk", "-t", "arm64-v8a", "-t", "x86_64", "-P", "29",
        "-o", file("src/main/jniLibs").path, "build", "--release", "-p", "quince-mobile",
    )
}

val engineBindings by tasks.registering(Exec::class) {
    dependsOn(buildEngine)
    onlyIf { forceRebuildRust || !generatedBindings.exists() }
    workingDir = rustDir
    environment("CARGO_TARGET_DIR", File(rustDir, "target-android/host").path)
    val pathEnv = "${System.getProperty("user.home")}/.cargo/bin:/opt/homebrew/opt/rustup/bin:${System.getenv("PATH") ?: ""}"
    environment("PATH", pathEnv)
    commandLine(
        "cargo", "run", "-q", "-p", "uniffi-bindgen", "--",
        "generate", "--library", arm64So.path,
        "--language", "kotlin", "--no-format", "--out-dir", file("src/main/kotlin").path,
    )
}

if (!providers.gradleProperty("skipRust").isPresent) {
    tasks.named("preBuild") { dependsOn(engineBindings) }
}

dependencies {
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    implementation(project(":glasmio-core"))
    implementation(project(":glasmio-glass"))
    implementation(project(":glasmio-ui"))
    implementation(project(":glasmio-scaffold"))
    implementation(project(":glasmio-preference"))
    implementation(project(":glasmio-icons"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
