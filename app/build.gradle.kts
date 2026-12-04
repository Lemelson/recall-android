import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Optional gitignored local developer keys (never committed; Release builds always ship empty).
val localSecrets = Properties().apply {
    val file = file("secrets.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}
fun secretField(key: String): String {
    val raw = localSecrets.getProperty(key, "").trim()
    val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$escaped\""
}

android {
    namespace = "com.recall.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.recall.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "LOCAL_ANTHROPIC_API_KEY", secretField("ANTHROPIC_API_KEY"))
            buildConfigField("String", "LOCAL_DEEPGRAM_API_KEY", secretField("DEEPGRAM_API_KEY"))
            buildConfigField("String", "LOCAL_OPENROUTER_API_KEY", secretField("OPENROUTER_API_KEY"))
        }
        release {
            buildConfigField("String", "LOCAL_ANTHROPIC_API_KEY", "\"\"")
            buildConfigField("String", "LOCAL_DEEPGRAM_API_KEY", "\"\"")
            buildConfigField("String", "LOCAL_OPENROUTER_API_KEY", "\"\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions { jvmTarget = "21" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core-domain"))
    implementation(project(":core-data"))
    implementation(project(":core-designsystem"))
    implementation(project(":feature-decks"))
    implementation(project(":feature-study"))
    implementation(project(":feature-editor"))
    implementation(project(":feature-community"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
