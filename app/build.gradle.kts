import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.ve.bookkeeping"
    compileSdk = 37
    compileSdkMinor = 0

    defaultConfig {
        applicationId = "com.ve.bookkeeping"
        minSdk = 24
        targetSdk = 37
        versionCode = 133
        versionName = "1.4.10-beta"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 按 ABI 拆分：ML Kit 的 OCR 原生库每个架构约 11 MB，四合一会让包体翻倍
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    defaultConfig {
        // 当前安装包是否内置 OCR 模型（用 -PocrBundled 编译时为 true）
        buildConfigField(
            "boolean",
            "OCR_BUNDLED",
            if (project.hasProperty("ocrBundled")) "true" else "false",
        )
        buildConfigField(
            "String",
            "OCR_APK_URL",
            "\"https://gitee.com/yijiang772/saku/releases/download/ocr-component/vebk-ocr.apk\"",
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.okhttp)
    implementation("com.caverock:androidsvg-aar:1.4")
    // OCR：默认走「云端下载模型」版（体积小，首次使用由系统服务下载）
    // 加 -PocrBundled 可编译内置模型的完整版
    if (project.hasProperty("ocrBundled")) {
        implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    } else {
        implementation("com.google.android.gms:play-services-mlkit-text-recognition-chinese:16.0.1")
    }
    implementation(libs.androidx.work)
    implementation(libs.androidx.biometric)

    testImplementation(libs.junit)
    // 单元测试里用真实的 org.json 实现（android.jar 里的只是 stub）
    testImplementation(libs.json)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}










































































