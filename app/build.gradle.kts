import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Der Signaturschlüssel liegt außerhalb des Repositorys. Ohne ihn entsteht eine unsignierte Release-APK.
val signing = Properties().apply {
    val file = File(System.getProperty("user.home"), ".halauncher-signing/signing.properties")
    if (file.isFile) file.inputStream().use(::load)
}

android {
    namespace = "de.halauncher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "io.github.jan1678.halauncher"
        minSdk = 35
        targetSdk = 37
        versionCode = 15
        versionName = "0.14.1"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }
    buildFeatures { compose = true }
    // Ungenutzten Code und ungenutzte Ressourcen aus der Release-Fassung entfernen.
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
    if (!signing.isEmpty) {
        signingConfigs.create("release") {
            storeFile = File(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    // Nur zum Ausprobieren neben der installierten App: -PidSuffix=.test
    providers.gradleProperty("idSuffix").orNull?.let { suffix ->
        buildTypes.configureEach { applicationIdSuffix = suffix }
        defaultConfig.manifestPlaceholders["appLabel"] = "HA Launcher Test"
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation("org.snakeyaml:snakeyaml-engine:3.2")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    testImplementation("junit:junit:4.13.2")
    // Auf dem Gerät gehört org.json zu Android, in Unit-Tests nicht.
    testImplementation("org.json:json:20261213")
}

// Die Tests prüfen die deutschen Texte, unabhängig von der Sprache des Rechners.
tasks.withType<Test>().configureEach {
    systemProperty("user.language", "de")
    systemProperty("user.country", "DE")
}
