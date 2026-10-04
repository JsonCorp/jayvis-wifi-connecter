plugins {
    id("com.android.application")
}

android {
    namespace = "com.jayvis.wificonnecter"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jayvis.wificonnecter"
        // 무선 디버깅(adb_wifi_enabled)은 Android 11(API 30)부터 존재
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 개인 도구라 별도 키스토어 없이 debug 키로 서명
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
