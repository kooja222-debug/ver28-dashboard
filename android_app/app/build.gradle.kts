plugins {
    id("com.android.application")
}

android {
    namespace = "com.okx.ver27dashboard"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.okx.ver27dashboard"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "27.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
