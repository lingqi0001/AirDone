import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
android {
    namespace = "com.todo.app"
    compileSdk = 37
    sourceSets["main"].kotlin.srcDir(rootProject.file("wear-protocol"))
    defaultConfig {
        applicationId = "com.chronotask.reminders"
        minSdk = 29
        targetSdk = 37
        val phoneVersionCode = 10009
        require(phoneVersionCode in 10001..19999) { "Phone versionCode must be in 10001..19999" }
        versionCode = phoneVersionCode
        versionName = "0.1.0"
        buildConfigField("String", "UPDATE_REPO", "\"lingqi0001/Reminders-on-Android\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Release signing material lives outside the project: ~/.todo-signing/signing.properties
    val signingProps = Properties().apply {
        val f = File(System.getProperty("user.home"), ".todo-signing/signing.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        val remindersKeystore = File(System.getProperty("user.home"), ".todo-signing/chrono-reminders-debug.jks")
        val remindersPassword = System.getenv("CHRONO_REMINDERS_KS_PASS")
            ?: file("local.properties").takeIf { it.isFile }?.inputStream()?.use { stream ->
                Properties().apply { load(stream) }.getProperty("CHRONO_REMINDERS_KS_PASS")
            }
        if (remindersKeystore.exists() && !remindersPassword.isNullOrBlank()) {
            create("remindersDebug") {
                storeFile = remindersKeystore
                storePassword = remindersPassword
                keyAlias = "chrono_reminders"
                keyPassword = remindersPassword
            }
        }
        if (signingProps.getProperty("storeFile") != null) {
            create("todoRelease") {
                storeFile = File(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        debug {
            signingConfigs.findByName("remindersDebug")?.let { signingConfig = it }
            buildConfigField("String", "RELEASE_CERT_SHA256", "\"\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("todoRelease")?.let { signingConfig = it }
            // Accepted signing certificates (comma-separated SHA-256): our upload/release key for
            // sideloaded APKs, plus Play's app signing key for installs from Google Play.
            // The app refuses to activate if signed by anything else.
            val ownReleaseCert = "1C4B67D63E8C171D650AFD8BAC6F9E8A3233223960B3B8CA5483647B042FC006"
            // From Play Console → Test and release → App integrity → App signing key certificate (SHA-256).
            val playAppSigningCert = ""
            val acceptedCerts = listOf(ownReleaseCert, playAppSigningCert)
                .map { it.replace(":", "").uppercase() }.filter { it.isNotEmpty() }.joinToString(",")
            buildConfigField("String", "RELEASE_CERT_SHA256", "\"$acceptedCerts\"")
        }
        create("demo") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "RELEASE_CERT_SHA256", "\"\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
val rustDir = rootProject.file("rust")
val buildEngine by tasks.registering(Exec::class) {
    workingDir = rustDir
    environment("CARGO_TARGET_DIR", File(rustDir, "target-android").path)
    environment("CARGO_PROFILE_RELEASE_STRIP", "debuginfo")
    commandLine(
        "cargo", "ndk", "-t", "arm64-v8a", "-t", "x86_64", "-P", "29",
        "-o", file("src/main/jniLibs").path, "build", "--release", "-p", "quince-mobile",
    )
}
val engineBindings by tasks.registering(Exec::class) {
    dependsOn(buildEngine)
    workingDir = rustDir
    environment("CARGO_TARGET_DIR", File(rustDir, "target-android/host").path)
    commandLine(
        "cargo", "run", "-q", "-p", "uniffi-bindgen", "--",
        "generate", "--library", file("src/main/jniLibs/arm64-v8a/libquince_mobile.so").path,
        "--language", "kotlin", "--no-format", "--out-dir", file("src/main/kotlin").path,
    )
}
tasks.named("preBuild") { dependsOn(engineBindings) }
dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    // UniFFI Kotlin bindings for Skykeep's quince-mobile Rust engine.
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    implementation(project(":glasmio-core"))
    implementation(project(":glasmio-glass"))
    implementation(project(":glasmio-ui"))
    implementation(project(":glasmio-scaffold"))
    implementation(project(":glasmio-icons"))
    implementation("androidx.compose.material:material-icons-extended")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    constraints {
        implementation("androidx.fragment:fragment:1.6.1") {
            because("Avoid the obsolete Fragment 1.1.0 from transitive dependencies")
        }
    }
    implementation("androidx.window:window:1.3.0")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is only a stub in local unit tests; the backup codec is exercised on the JVM.
    testImplementation("org.json:json:20260814")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
