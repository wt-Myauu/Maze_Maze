plugins {
    alias(libs.plugins.android.application)
    // app/google-services.json 을 읽어 Firebase 프로젝트와 연결
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.maze_maze"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.maze_maze"
        minSdk = 26   // 안드로이드 8.0 이상 (35 였을 때는 안드로이드 15 폰에만 설치돼서 "패키지를 파싱하는 중 문제" 가 났음)
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // Firebase (버전은 BoM 이 정해 줌)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)       // 이메일 로그인 · 회원가입
    implementation(libs.firebase.firestore)  // 데이터베이스
    implementation(libs.firebase.storage)    // 사진 파일 저장

    // 사진 주소(URL)를 ImageView 에 불러오기
    implementation(libs.glide)

    // [beta] 근처 매장 지점명 일본어 → 한국어 번역 (Google ML Kit, 휴대폰 안 번역)
    implementation(libs.mlkit.translate)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}