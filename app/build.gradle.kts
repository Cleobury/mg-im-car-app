plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Robolectric's Android runtimes, fetched by Gradle because the tests themselves have no network.
// One configuration each: in a shared one, Gradle would keep only the newer version.
val robolectricSdk14: Configuration by configurations.creating { isTransitive = false }
val robolectricSdk15: Configuration by configurations.creating { isTransitive = false }
val copyRobolectricSdk by tasks.registering(Copy::class) {
    from(robolectricSdk14, robolectricSdk15)
    into(layout.buildDirectory.dir("robolectric"))
}

android {
    namespace = "dev.mgwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.mgwidget"
        // Android 12+: expedited work runs without a foreground service.
        minSdk = 31
        targetSdk = 35
        versionCode = 16
        versionName = "0.8.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with this computer's debug key, so a release and a debug build can update each other.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // The licence texts of the code and font we include travel inside the APK too.
    sourceSets["main"].assets.srcDir(rootProject.file("licenses"))

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.maxParallelForks = 3
                it.dependsOn(copyRobolectricSdk)
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
                // Tests must never reach MG's servers: send any connection to a closed port.
                listOf("http", "https").forEach { p ->
                    it.systemProperty("$p.proxyHost", "127.0.0.1")
                    it.systemProperty("$p.proxyPort", "9")
                }
            }
        }
    }
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // ScreenshotTest renders the real app on this PC (no device or emulator here).
    testImplementation("org.robolectric:robolectric:4.14.1")
    robolectricSdk14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricSdk15("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7") // resources for compileSdk 35
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.work:work-testing:2.10.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Frosted blur behind the floating tab bar. 1.1.1 is the last version for Kotlin 2.0.
    implementation("dev.chrisbanes.haze:haze:1.1.1")

    // In-app map: OpenStreetMap tiles, no API key.
    implementation("org.osmdroid:osmdroid-android:6.1.20")
}
