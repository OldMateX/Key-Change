plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.oldmatex.keychange"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.oldmatex.keychange"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    // Only for the PC-side unit tests of the key-timing logic; the app itself uses just the Android framework.
    testImplementation("junit:junit:4.13.2")
}
