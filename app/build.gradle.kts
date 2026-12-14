plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

val releaseKeystore = providers.environmentVariable("CAT_BREAK_KEYSTORE").orNull

android {
    namespace = "app.catpause"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.catpause"
        minSdk = 29
        targetSdk = 36
        versionCode = providers.gradleProperty("catBreakVersionCode").map { it.toInt() }.getOrElse(3)
        versionName = providers.gradleProperty("catBreakVersionName").getOrElse("0.1.2")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (releaseKeystore != null) {
        val distributionSigning = signingConfigs.create("distribution") {
            storeFile = file(releaseKeystore)
            storePassword = providers.environmentVariable("CAT_BREAK_KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("CAT_BREAK_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("CAT_BREAK_KEY_PASSWORD").get()
        }
        buildTypes.named("release") {
            signingConfig = distributionSigning
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core:1.16.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1") {
        // The service tests exercise window actions, not native rendering.
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
}
