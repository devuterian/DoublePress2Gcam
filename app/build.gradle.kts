plugins {
    id("com.android.application")
}

android {
    namespace = "org.oos16camredirect"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.oos16camredirect.module"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        multiDexEnabled = false
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
            proguardFiles("proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles("proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf("META-INF/**")
        }
    }
}

dependencies {
    compileOnly("de.robv.android.xposed:api:82")
}
