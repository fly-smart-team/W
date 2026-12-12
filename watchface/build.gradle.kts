// 코드 없는 워치페이스(Watch Face Format) 모듈: res/raw/watchface.xml 이 본체
plugins {
    id("com.android.application")
}

android {
    namespace = "com.flysmart.crewwatch.watchface"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.flysmart.crewwatch.watchface"
        minSdk = 34 // Watch Face Format v2 = Wear OS 5 이상
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}
