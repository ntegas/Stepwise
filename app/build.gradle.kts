plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.stepwise.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.stepwise.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 17
        versionName = "2.2.13"
    }

    // dev works fully offline and installs next to the app from before the rewrite; staging and prod wait for the account stage.
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".next"
        }
        create("staging") { dimension = "environment" }
        create("prod") { dimension = "environment" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // The language can be switched inside the app, so every language has to be on the phone.
    bundle {
        language { enableSplit = false }
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// The three environments share their code, so one of them is tested.
androidComponents {
    listOf("staging", "prod").forEach { name ->
        beforeVariants(selector().withFlavor("environment" to name)) { variant ->
            variant.hostTests.values.forEach { it.enable = false }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Screens are drawn and compared with the design in unit tests; pictures go to build/screens.
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.graphicsMode", "NATIVE")
    systemProperty(
        "stepwise.screens",
        layout.buildDirectory
            .dir("screens")
            .get()
            .asFile.absolutePath,
    )
    maxHeapSize = "3g"
    maxParallelForks = 3
}
