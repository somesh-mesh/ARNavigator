import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.somesh.arnav"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.somesh.arnav"
        minSdk = 24 // ARCore minimum
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Contact for the Nominatim User-Agent; set in local.properties (gitignored).
        val contact = localProps.getProperty("NOMINATIM_CONTACT", "")
        buildConfigField("String", "NOMINATIM_CONTACT", "\"$contact\"")

        // ARCore Geospatial key; set ARCORE_API_KEY in local.properties (gitignored).
        // Empty -> the app skips Geospatial and uses the 2D compass arrow.
        val arcoreKey = localProps.getProperty("ARCORE_API_KEY", "")
        manifestPlaceholders["arcoreApiKey"] = arcoreKey
        buildConfigField("boolean", "HAS_ARCORE_KEY", if (arcoreKey.isBlank()) "false" else "true")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.play.services.location)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.arcore)
    implementation(libs.arsceneview)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
