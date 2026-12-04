plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android.gradle.plugin)
}

// DEV-015: the composition root (Hilt DI graph, Navigation, MainActivity) - the first
// Android application module, same compileSdk/minSdk/JVM floor every other Android
// module in this project already uses.
android {
    namespace = "com.stepwise.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.stepwise.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-dev"
    }

    // :core:network's own build.gradle.kts states the requirement explicitly ("`:app`
    // (DEV-015+) must declare these same three flavor names"): Gradle requires a
    // consuming app's flavors to match a library's dimension, or variant resolution
    // fails. Unlike :data, :app genuinely cares which one is active - it's what
    // determines which real Supabase backend an install talks to.
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".local"
        }
        create("staging") { dimension = "environment" }
        create("prod") { dimension = "environment" }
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
    sourceSets.named("staging") { kotlin.srcDir("src/cloud/kotlin") }
    sourceSets.named("prod") { kotlin.srcDir("src/cloud/kotlin") }
}

// DEV-030 review fix: app/src/test's first-ever test file (AppSettingsViewModelTest, JUnit5)
// discovered that this module never configured the JUnit Platform runner every other module
// already does - Gradle's default JUnit4 runner silently found zero tests to run rather than
// failing to compile, since the test sources themselves compiled fine against junit-jupiter.
tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:today"))
    implementation(project(":feature:onboarding-auth"))
    implementation(project(":feature:goals"))
    implementation(project(":feature:plan"))
    implementation(project(":feature:activities"))
    implementation(project(":feature:vision"))
    implementation(project(":feature:progress"))
    implementation(project(":feature:tasks-inbox"))
    implementation(project(":feature:search"))
    implementation(project(":feature:quickadd"))
    implementation(project(":feature:widget"))
    implementation(project(":feature:settings"))
    implementation(project(":core:notifications"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    // StepwiseApplication implements Configuration.Provider + injects HiltWorkerFactory
    // (DEV-027) - :core:notifications depends on these too, but only as `implementation`,
    // so :app needs its own direct declaration to see WorkManager/HiltWorkerFactory itself.
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.hilt.work)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)

    // DEV-030: FileProvider (androidx.core.content.FileProvider), the secure-export mechanism
    // ARCHITECTURE.md §21 names - declared explicitly rather than relying on another AndroidX
    // library's transitive copy.
    implementation(libs.androidx.core)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(testFixtures(project(":domain")))
}
