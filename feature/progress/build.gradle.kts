plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android.gradle.plugin)
}

// DEV-024's :feature:* module (`/PRODUCT_CANON.md` §70/§72's Progress tab, History, Session
// History drill-down — `ARCHITECTURE.md`'s module table already named `:feature:progress`).
// Same module boundary every other :feature:* module holds: only
// :domain/:core:model/:core:common/:core:designsystem.
android {
    namespace = "com.stepwise.feature.progress"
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

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)

    // History's own paginated list (ARCHITECTURE.md §22's "Paging 3 via Room" rule) -
    // paging-runtime for ViewModel-side .cachedIn(viewModelScope), paging-compose for
    // collectAsLazyPagingItems(). Already reachable transitively via :domain's own
    // `api(libs.paging.common)`, declared explicitly here too since this module uses the
    // Android/Compose-specific pieces directly, not just passes PagingData through.
    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.paging.testing)
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(testFixtures(project(":domain")))
}
