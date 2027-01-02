plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.moss.calendar"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.moss.calendar"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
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
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    testImplementation("junit:junit:4.13.2")
}

val skykeepRepo = file("/Users/moss/code/Skykeep")
val cargoBinDir = "${System.getProperty("user.home")}/.cargo/bin"
val basePath = System.getenv("PATH") ?: "/usr/local/bin:/usr/bin:/bin"
val rustPath = "$cargoBinDir:/opt/homebrew/bin:$basePath"

val buildQuinceEngine = tasks.register<Exec>("buildQuinceEngine") {
    workingDir = skykeepRepo
    environment("PATH", rustPath)
    environment("RUSTUP_TOOLCHAIN", "stable")
    environment("CARGO_TARGET_DIR", File(skykeepRepo, "target-android").path)
    environment("CARGO_PROFILE_RELEASE_STRIP", "debuginfo")
    environment("CARGO_PROFILE_RELEASE_LTO", "false")
    environment("CARGO_PROFILE_RELEASE_CODEGEN_UNITS", "16")
    val ndkDir = File("${System.getProperty("user.home")}/Library/Android/sdk/ndk/30.0.16248370")
    if (ndkDir.exists()) {
        environment("ANDROID_NDK_HOME", ndkDir.path)
    }
    val jniOut = file("src/main/jniLibs").path
    val logFile = rootProject.file("quince_build.log").path
    commandLine(
        "sh", "-c",
        "cargo ndk -t arm64-v8a -P 29 -o '$jniOut' build --release -p quince-mobile > '$logFile' 2>&1",
    )
}

tasks.register<Exec>("syncQuinceBindings") {
    workingDir = skykeepRepo
    environment("PATH", rustPath)
    environment("RUSTUP_TOOLCHAIN", "stable")
    environment("CARGO_TARGET_DIR", File(skykeepRepo, "target-android/host").path)
    val libPath = file("src/main/jniLibs/arm64-v8a/libquince_mobile.so").path
    val ktOut = file("src/main/kotlin").path
    commandLine(
        "cargo", "run", "-q", "-p", "uniffi-bindgen", "--",
        "generate", "--library", libPath,
        "--language", "kotlin", "--no-format", "--out-dir", ktOut,
    )
}
