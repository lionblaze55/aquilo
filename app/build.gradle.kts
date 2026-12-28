import java.time.Duration
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.lionblaze55.aquilo"
    // The Android version we build with. It can be newer than targetSdk, which decides how the app behaves.
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.lionblaze55.aquilo"
        minSdk = 26
        targetSdk = 35
        versionCode = 47
        versionName = "1.5.2"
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
        debug {
            // Lets a test build sit next to the real app on one phone.
            applicationIdSuffix = ".debug"
        }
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
    buildFeatures { compose = true }
    lint {
        // Every warning has to be fixed, or listed in lint.xml with a reason.
        warningsAsErrors = true
        lintConfig = file("lint.xml")
    }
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
            // They take a few minutes. If one waits for something that never comes, stop and say so.
            it.timeout.set(Duration.ofMinutes(30))
            // Say why a test failed, since the message names the picture to look at.
            it.testLogging {
                events("failed")
                exceptionFormat = TestExceptionFormat.FULL
                showStackTraces = false
            }
            // The same time zone, language and numbers everywhere, so screenshots match on any machine.
            it.systemProperty("user.timezone", "America/New_York")
            it.systemProperty("user.language", "en")
            it.systemProperty("user.country", "US")
            // ./gradlew testDebugUnitTest -PupdateScreens saves new pictures (see Screens.kt).
            it.systemProperty("updateScreens", project.hasProperty("updateScreens").toString())
            // Run the tests again when one of these changes.
            it.inputs.dir("src/test/screens").optional()
            it.inputs.files(fileTree("../docs"), "../README.md", "../CONTRIBUTING.md", "../site/build.py")
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// Versions are in gradle/libs.versions.toml.
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.work)
    implementation(libs.androidx.glance)
    implementation(libs.kotlinx.coroutines)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.robolectric.graphics)
    testImplementation(libs.compose.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    debugImplementation(libs.compose.test.manifest)
}
