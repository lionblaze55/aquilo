plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.lionblaze55.aquilo"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.lionblaze55.aquilo"
        minSdk = 26
        targetSdk = 35
        versionCode = 44
        versionName = "1.4.3"
    }

    // Release signing. CI passes the keystore through environment variables (repo secrets);
    // without them, release builds fall back to the debug key so they still install.
    val ksFile = System.getenv("AQUILO_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (ksFile != null) create("release") {
            storeFile = ksFile
            storePassword = System.getenv("AQUILO_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("AQUILO_KEY_ALIAS")
            keyPassword = System.getenv("AQUILO_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Use a local copy of Robolectric's Android jars if there is one (offline machines);
            // otherwise Robolectric downloads them (CI).
            if (File("/opt/robo").isDirectory) {
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", "/opt/robo")
            }
            it.maxHeapSize = "3g"
            // The same time zone, language and numbers everywhere, so screenshots match on any machine.
            it.systemProperty("user.timezone", "America/New_York")
            it.systemProperty("user.language", "en")
            it.systemProperty("user.country", "US")
            // ./gradlew testDebugUnitTest -PupdateScreens saves new pictures (see Screens.kt).
            it.systemProperty("updateScreens", project.hasProperty("updateScreens").toString())
            it.inputs.dir("src/test/screens").optional()
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("org.robolectric:nativeruntime-dist-compat:1.0.17")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.work:work-testing:2.10.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
