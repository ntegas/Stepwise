// Android tests that run on the computer. Shared by :data and :app.

// Robolectric would download Android itself in the middle of a test run, without a second try. Gradle downloads it like
// any other dependency, repeats after a failure and keeps it in its cache.
val android: Configuration =
    configurations.create("robolectricAndroid") {
        isCanBeConsumed = false
        isTransitive = false
    }

dependencies {
    android("org.robolectric:android-all-instrumented:15-robolectric-13954326-i7")
}

val androidDir = layout.buildDirectory.dir("robolectric")
val copyAndroid =
    tasks.register<Sync>("copyRobolectricAndroid") {
        from(android)
        into(androidDir)
    }

tasks.withType<Test>().configureEach {
    dependsOn(copyAndroid)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", androidDir.get().asFile.absolutePath)
    // Robolectric opens JDK internals that newer JDKs keep closed; this is its documented list.
    jvmArgs(
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED",
        "--add-opens=java.base/java.util.concurrent=ALL-UNNAMED",
        "--add-opens=java.base/java.util.concurrent.atomic=ALL-UNNAMED",
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.net=ALL-UNNAMED",
        "--add-opens=java.base/java.security=ALL-UNNAMED",
        "--add-opens=java.base/java.text=ALL-UNNAMED",
        "--add-opens=java.base/java.lang.invoke=ALL-UNNAMED",
        "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
        "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
    )
}
