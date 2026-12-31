plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.compass_cat"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.compass_cat"
        // Wear OS 5 (API 34) through Wear OS 7 on Pixel Watch 5 (API 37).
        minSdk = 34
        targetSdk = 37
        versionCode = 24
        versionName = "2.4"

    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            isProfileable = true
            // The watch already has the debug-signed app. Signing release with that same
            // key lets adb install -r replace it. Minify stays off so traces match source.
            // assembleDebug is still the attachable build.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(libs.activity)
    implementation(libs.wear)
    implementation(libs.play.services.location)
    testImplementation("junit:junit:4.13.2")
}
