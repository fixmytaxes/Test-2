import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Optionaler Google-Places-Schlüssel (bessere Händlersuche) aus local.properties (MAPS_API_KEY=...)
// oder der Umgebungsvariable MAPS_API_KEY. Ohne Schlüssel nutzt die App OpenStreetMap. Nie einchecken.
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val mapsApiKey: String =
    (localProps.getProperty("MAPS_API_KEY") ?: System.getenv("MAPS_API_KEY") ?: "").trim()

// Optionaler eigener Signaturschlüssel: keystore/release.properties mit
// storeFile, storePassword, keyAlias, keyPassword (nicht im Repository).
val releaseProps = Properties().apply {
    val file = rootProject.file("keystore/release.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "de.gutscheinwallet"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.gutscheinwallet"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.4.1"

        buildConfigField("String", "MAPS_API_KEY", "\"$mapsApiKey\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(releaseProps.getProperty("storeFile"))
                storePassword = releaseProps.getProperty("storePassword")
                keyAlias = releaseProps.getProperty("keyAlias")
                keyPassword = releaseProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.work.runtime)
    implementation(libs.datastore.preferences)
    implementation(libs.exifinterface)

    implementation(libs.osmdroid)
    implementation(libs.places)
    implementation(libs.mlkit.barcode)
    implementation(libs.code.scanner)
    implementation(libs.zxing.core)
    implementation(libs.coil.compose)
    implementation(libs.coroutines.play.services)
    implementation(libs.mlkit.text)
    implementation(libs.play.location)
    implementation(libs.biometric)
    implementation(libs.appcompat)
    implementation(libs.fragment.ktx)
    implementation(libs.lifecycle.process)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Robolectric lädt seine Android-Laufzeit (~200 MB) sonst erst während der Tests
// per einfachem HTTP-Download – in CI bricht das gelegentlich ab. Deshalb holt
// Gradle die Datei (mit Cache und Wiederholungen), und Robolectric läuft offline.
// Die Version muss zu sdk = [35] in den Tests und zur Robolectric-Version passen.
val robolectricRuntime: Configuration by configurations.creating { isTransitive = false }

dependencies {
    robolectricRuntime("org.robolectric:android-all-instrumented:15-robolectric-13954326-i7")
}

val robolectricJarsDir = layout.buildDirectory.dir("robolectric-jars")

val prepareRobolectricJars by tasks.registering(Sync::class) {
    from(robolectricRuntime)
    into(robolectricJarsDir)
}

tasks.withType<Test>().configureEach {
    dependsOn(prepareRobolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricJarsDir.get().asFile.absolutePath)
}
