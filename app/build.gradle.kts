import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Tanda tangan rilis: keystore.properties (tidak masuk git) berisi storeFile, storePassword, keyAlias, keyPassword.
val tanda = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "id.my.sandymind.stikremap"
    compileSdk = 36
    ndkVersion = "30.0.16248370"
    defaultConfig {
        applicationId = "id.my.sandymind.stikremap"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = (findProperty("versi") as String?) ?: "0.2.0"
        // Hanya untuk pengujian: -PrilisApi=http://127.0.0.1:... memakai server rilis tiruan.
        val api = findProperty("rilisApi") as String?
        buildConfigField("String", "RILIS_API", "\"${api ?: "https://api.github.com/repos/sandymind/stikremap-android/releases/latest"}\"")
        buildConfigField("String", "RILIS_ASAL", "\"${api?.substringBeforeLast('/')?.plus("/") ?: "https://github.com/sandymind/stikremap-android/"}\"")
        manifestPlaceholders["cleartext"] = (api != null).toString()
        ndk { abiFilters += "arm64-v8a" }
    }
    if (!tanda.isEmpty) {
        signingConfigs.create("release") {
            storeFile = file(tanda.getProperty("storeFile")); storePassword = tanda.getProperty("storePassword")
            keyAlias = tanda.getProperty("keyAlias"); keyPassword = tanda.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    // -Puji membuat salinan berdampingan untuk menguji build rilis tanpa mencopot aplikasi yang terpasang.
    if (project.hasProperty("uji")) defaultConfig.applicationIdSuffix = ".uji"
    // Inti Rust dijalankan langsung sebagai program, jadi harus diekstrak saat pemasangan.
    packaging { jniLibs { useLegacyPackaging = true } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

val inti = rootProject.file("inti")
val bangunInti = tasks.register<Exec>("bangunInti") {
    workingDir = inti
    val windows = System.getProperty("os.name").startsWith("Windows")
    val alat = android.ndkDirectory.resolve("toolchains/llvm/prebuilt").resolve(if (windows) "windows-x86_64" else if (System.getProperty("os.name").startsWith("Mac")) "darwin-x86_64" else "linux-x86_64")
    environment("CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER", alat.resolve("bin/aarch64-linux-android29-clang" + if (windows) ".cmd" else "").path)
    commandLine("cargo", "build", "--release")
}
val salinInti = tasks.register<Copy>("salinInti") {
    dependsOn(bangunInti)
    from(inti.resolve("target/aarch64-linux-android/release/stikremap-inti")) { rename { "libstikremap.so" } }
    into("src/main/jniLibs/arm64-v8a")
}
tasks.named("preBuild") { dependsOn(salinInti) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // Penyandingan dan sambungan Wireless debugging (Apache-2.0).
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
