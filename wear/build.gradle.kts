import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.serialization")
}
android {
    namespace = "com.chronotask.watch"
    compileSdk = 37
    sourceSets["main"].kotlin.srcDir(rootProject.file("wear-protocol"))
    defaultConfig {
        applicationId = "com.chronotask.reminders"
        minSdk = 30
        targetSdk = 37
        versionCode = 20004
        versionName = "1.0.6"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    // Data Layer communication requires the same application ID and signing certificate.
    val signingProps = Properties().apply {
        val f = File(System.getProperty("user.home"), ".todo-signing/signing.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        val remindersKeystore = File(System.getProperty("user.home"), ".todo-signing/chrono-reminders-debug.jks")
        val remindersPassword = System.getenv("CHRONO_REMINDERS_KS_PASS")
            ?: rootProject.file("todo/local.properties").takeIf { it.isFile }?.inputStream()?.use { stream ->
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
        debug { signingConfigs.findByName("remindersDebug")?.let { signingConfig = it } }
        release { signingConfigs.findByName("todoRelease")?.let { signingConfig = it } }
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.lifecycle:lifecycle-runtime:2.10.0")
    implementation("androidx.collection:collection:1.6.0")
    implementation("androidx.activity:activity:1.13.0")
    constraints { implementation("androidx.fragment:fragment:1.6.1") }
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
}
