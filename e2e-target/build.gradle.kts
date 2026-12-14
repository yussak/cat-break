plugins {
    id("com.android.application")
}

android {
    namespace = "app.catpause.e2e"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.catpause.e2e.target"
        minSdk = 29
        targetSdk = 36
    }
}
