import java.util.Properties

plugins {
    id("com.android.application")
}

// 크래시 수집 (선택). 비공개 SDK 라 저장소에 없다. app/libs 의 AAR 과 local.properties 의 crashUrl, crashKey 가 모두 있을 때만 들어간다
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val crashSdk = fileTree("libs") { include("jayvis-crashlytics-*.aar") }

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
        manifestPlaceholders["crashUrl"] = local.getProperty("crashUrl", "")
        manifestPlaceholders["crashKey"] = local.getProperty("crashKey", "")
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

dependencies {
    implementation(crashSdk)
}
