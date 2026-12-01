plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// DEV-025's :feature:* module (ARCHITECTURE.md §5 already names `:feature:quickadd`) - the
// global "+" entry point (PRODUCT_CANON.md §36), reachable from `StepwiseNavHost`'s own
// top-level Scaffold. Deliberately no Hilt/ksp/:domain dependency, unlike every other
// :feature:* module: this module is a stateless entity-type picker only (a plain Composable
// taking nav callbacks, the same shape every other Route composable's own params already use)
// that routes into each type's EXISTING, already-validated Create form rather than duplicating
// any of them - there is no ViewModel, Use Case, or domain logic here to inject.
android {
    namespace = "com.stepwise.feature.quickadd"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core:designsystem"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
}
