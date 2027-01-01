plugins {
    id("com.android.application") version "8.2.2"
    id("org.jetbrains.kotlin.android") version "1.9.22"
}
android {
    namespace = "eu.kanade.tachiyomi.animeextension.en.archiveorg"
    compileSdk = 34
    defaultConfig {
        applicationId = namespace
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "14.1" // prefix must equal the extensions-lib version
    }
    val ks = System.getenv("KEYSTORE")
    if (ks != null) signingConfigs.create("own") {
        storeFile = file(ks)
        storePassword = System.getenv("KEYSTORE_PASS")
        keyAlias = System.getenv("KEY_ALIAS")
        keyPassword = System.getenv("KEYSTORE_PASS")
    }
    buildTypes.getByName("release") {
        isMinifyEnabled = false
        signingConfig = signingConfigs.getByName(if (ks != null) "own" else "debug")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    compileOnly("com.github.aniyomiorg:extensions-lib:14")
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:1.9.22")
    compileOnly("com.squareup.okhttp3:okhttp:5.0.0-alpha.11")
    compileOnly("io.reactivex:rxjava:1.3.8")
    compileOnly("org.jsoup:jsoup:1.15.1")
}
