plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
fun gitOutput(vararg args: String): String? = runCatching {
    providers.exec { commandLine("git", *args) }.standardOutput.asText.get().trim()
}.getOrNull()

// versionCode follows the commit count; versionName follows the latest git tag (or short hash).
val gitCommitCount = gitOutput("rev-list", "--count", "HEAD")?.toIntOrNull() ?: 1
val gitVersionName = gitOutput("describe", "--tags", "--always", "--abbrev=0")?.ifEmpty { null } ?: "dev"

android {
    namespace = "com.dre698.yuki.banner"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.dre698.yuki.banner"
        minSdk = 34
        targetSdk = 35
        versionCode = gitCommitCount
        versionName = gitVersionName
    }
    // Release key is never committed: provided by CI secrets or your own environment.
    val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
    signingConfigs {
        if (!keystorePassword.isNullOrEmpty()) create("release") {
            storeFile = file("release.jks")
            storePassword = keystorePassword
            keyAlias = "yuki"
            keyPassword = keystorePassword
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    compileOnly("de.robv.android.xposed:api:82")
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.material3:material3:1.5.0-alpha04")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("com.materialkolor:material-kolor:3.0.1")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
}
