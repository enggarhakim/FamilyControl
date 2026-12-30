plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "id.nggr.familycontrol"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "id.nggr.familycontrol"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
    }

    // Flavors select the environment only. Never add a flavor per role: both roles share one APK.
    flavorDimensions += "environment"
    productFlavors {
        create("demo") {
            dimension = "environment"
            versionNameSuffix = "-demo"
        }
        create("prod") {
            dimension = "environment"
            // Public client configuration, not secrets. Empty values give a build that refuses to
            // enroll. See docs/BACKEND_SETUP.md.
            for (name in listOf("API_URL", "FIREBASE_PROJECT_ID", "FIREBASE_APP_ID", "FIREBASE_API_KEY", "GOOGLE_WEB_CLIENT_ID")) {
                val value = providers.gradleProperty("familyGuard.$name").getOrElse("")
                require(value.none { it == '"' || it == '\\' }) { "Invalid familyGuard.$name" }
                buildConfigField("String", name, "\"$value\"")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.systemProperty(
                    "screenshotDir",
                    providers.gradleProperty("screenshotDir").getOrElse(""),
                )
            }
        }
    }
}

androidComponents {
    // Fake data must never reach a release artifact.
    beforeVariants(
        selector().withBuildType("release").withFlavor("environment" to "demo"),
    ) { it.enable = false }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)

    // Only the real environment can reach a network. The demo stays without any permission.
    "prodImplementation"(platform(libs.firebase.bom))
    "prodImplementation"(libs.firebase.auth)
    "prodImplementation"(libs.firebase.firestore)
    "prodImplementation"(libs.credentials)
    "prodImplementation"(libs.credentials.play.services)
    "prodImplementation"(libs.googleid)
    "prodImplementation"(libs.coroutines.play.services)
    "prodImplementation"(libs.work.runtime)
    "testProdImplementation"(libs.work.testing)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
