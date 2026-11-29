plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "r2ixzp.toolkit"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "r2ixzp.toolkit"
        minSdk = 26
        targetSdk = 34
        versionCode = 1161
        versionName = "1.2.24"
    }

    // 签名：CI 里由仓库 Secrets 注入（KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD），
    // 本地没有这些环境变量时回退到工程自带的 debug.keystore
    val ksFile = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() } ?: "../debug.keystore"
    val ksPass = System.getenv("KEYSTORE_PASSWORD") ?: "android"
    val ksAlias = System.getenv("KEY_ALIAS") ?: "androiddebugkey"
    val ksKeyPass = System.getenv("KEY_PASSWORD") ?: "android"

    signingConfigs {
        create("releaseKey") {
            storeFile = file(ksFile)
            storePassword = ksPass
            keyAlias = ksAlias
            keyPassword = ksKeyPass
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("releaseKey")
        }
        debug {
            signingConfig = signingConfigs.getByName("releaseKey")
        }
    }
    packaging {
        jniLibs {
            // libbusybox.so / libzstd.so 需要作为真实文件解压到 nativeLibraryDir 才能执行
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.github.topjohnwu.libsu:core:5.2.2")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.core:core-ktx:1.13.1")
}
