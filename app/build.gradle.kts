import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/*
 * Dos apps con el mismo motor: YouTube S (video) y YT Music S (musica). Usan NewPipe Extractor y el generador de
 * tokens de NewPipe (GPL-3), por eso estas dos apps son GPL-3.
 */
android {
    namespace = "com.scorpiontv.yt"
    compileSdk = 35
    defaultConfig {
        minSdk = 21
        targetSdk = 34
    }
    flavorDimensions += "app"
    productFlavors {
        create("video") {
            dimension = "app"
            applicationId = "com.scorpiontv.youtubes"
            versionCode = 2
            versionName = "1.0.1"
            resValue("string", "app_name", "YouTube S")
            buildConfigField("String", "APP", "\"youtube\"")
            buildConfigField("String", "NOMBRE", "\"YouTube S\"")
            buildConfigField("String", "AVISO", "\"versionyoutubes.json\"")
        }
        create("musica") {
            dimension = "app"
            applicationId = "com.scorpiontv.ytmusics"
            versionCode = 2
            versionName = "1.0.1"
            resValue("string", "app_name", "YT Music S")
            buildConfigField("String", "APP", "\"musica\"")
            buildConfigField("String", "NOMBRE", "\"YT Music S\"")
            buildConfigField("String", "AVISO", "\"versionytmusics.json\"")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }

    // La firma vive solo en la computadora de quien publica; sin ella, el release sale sin firmar.
    val archivo = file(System.getenv("SCORPION_KEYSTORE_PROPS") ?: "keystore.properties")
    val firma = Properties().apply { if (archivo.isFile) archivo.inputStream().use { load(it) } }
    signingConfigs {
        if (firma.getProperty("storeFile") != null) create("official") {
            storeFile = file(firma.getProperty("storeFile"))
            storePassword = firma.getProperty("storePassword")
            keyAlias = firma.getProperty("keyAlias")
            keyPassword = firma.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("official")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    lint { checkReleaseBuilds = false; abortOnError = false }
    packaging { resources { excludes += setOf("META-INF/*.md", "META-INF/LICENSE*", "META-INF/NOTICE*") } }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "3g"; it.systemProperty("roborazzi.test.record", "true"); it.testLogging.showStandardStreams = true }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    // Motor
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.reactivex.rxjava3:rxjava:3.1.10")
    implementation("io.reactivex.rxjava3:rxandroid:3.0.2")
    implementation("androidx.webkit:webkit:1.12.1")
    "musicaImplementation"("wang.harlon.quickjs:wrapper-android:3.2.3")
    // Reproductor
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.7.1")
    implementation("androidx.media3:media3-ui:1.7.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.7.1")
    "musicaImplementation"("androidx.media3:media3-session:1.7.1")
    // Pantallas
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    testImplementation(bom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
