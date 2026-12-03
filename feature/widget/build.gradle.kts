plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android.gradle.plugin)
}

// DEV-028's :feature:* module (`ARCHITECTURE.md` §5/§19 already names `:feature:widget`) — the
// Android Home Screen Widget. `kotlin-compose` is applied for the Compose *compiler* Glance's
// own `@Composable` functions need, not for regular Jetpack Compose UI: this module deliberately
// takes NO dependency on `libs.compose.*` (ui/foundation/material3) — Glance cannot render full
// Compose Material3 components (`ARCHITECTURE.md` §19.1), so pulling those in would invite
// exactly the mistake that restriction exists to prevent. `buildFeatures.compose = true` is still
// set because Glance's composables are compiled through the same AGP/Compose-plugin integration
// point as ordinary Compose UI, even though no `androidx.compose.ui` type is ever used here.
//
// **The module-boundary rule that makes "the Widget cannot create a second execution path" a
// compile-time fact, not a code-review convention (`ARCHITECTURE.md` §19.2/§27, AC10)**: this
// module depends on `:domain`/`:core:model`/`:core:common`/`:core:designsystem` and nothing
// else — no `:core:database`, no `:core:network`, no `:data`. A future accidental
// `implementation(project(":data"))` here would still compile (Gradle doesn't forbid it by
// itself) and AC10 has no automated architecture test enforcing this today — the dependency
// list above is the only thing holding the line, exactly like every other `:feature:*` module's
// boundary in this codebase, none of which has one either (disclosed as VERIFICATION DEBT at
// DEV-028 closeout, not invented here as if it already existed).
android {
    namespace = "com.stepwise.feature.widget"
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

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))

    implementation(libs.glance.appwidget)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(testFixtures(project(":domain")))
}
