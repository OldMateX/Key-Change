import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing details live in keystore.properties in the project root. That file (and the keystore itself) is
// private and never committed (see .gitignore). Without it, assembleRelease still works but gives an unsigned APK.
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "io.github.oldmatex.keychange"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.oldmatex.keychange"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        aidl = true // the small interface to the Shizuku user service (shizuku/IInjectService.aidl)
    }

    signingConfigs {
        create("release") {
            if (!keystoreProps.isEmpty) {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed only when keystore.properties exists; otherwise the release APK is unsigned (not installable).
            if (!keystoreProps.isEmpty) signingConfig = signingConfigs.getByName("release")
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
