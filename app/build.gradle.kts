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
        versionCode = 2
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        aidl = true // the small interface to the Shizuku user service (shizuku/IInjectService.aidl)
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    // Shizuku: lets the app inject key events (Page Up/Down, the normal press sent on release). Optional at run time.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // Only for the PC-side unit tests of the key-timing logic; the app itself uses just the Android framework.
    testImplementation("junit:junit:4.13.2")
}
