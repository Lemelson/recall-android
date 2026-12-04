plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.recall.android.designsystem"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions { jvmTarget = "21" }
    buildFeatures { compose = true }
}

dependencies {
    api(project(":core-domain"))
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.ui.tooling.preview)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.material.icons.extended)
    // Note: io.github.fletchmckee.liquid:1.1.1 ships Kotlin 2.3.0 metadata (incompatible with Kotlin 2.1.21).
    // Liquid Glass live backdrop refraction is implemented natively via Compose GraphicsLayer + AGSL RuntimeShader
    // + RenderEffect.createChainEffect in com.recall.android.designsystem.glass.LiquidGlassShader.kt.
    debugImplementation(libs.androidx.compose.ui.tooling)
}
