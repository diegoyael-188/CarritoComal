plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.carritogalactus"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.carritogalactus"
        minSdk = 29 // MediaStore sin permisos de almacenamiento (foto/video)
        targetSdk = 37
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
    implementation(libs.okhttp) // WebSocket con el ESP32
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}