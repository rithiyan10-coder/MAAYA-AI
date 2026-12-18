plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.maaya.assistant"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures { buildConfig = true }
    defaultConfig {
        applicationId = "com.maaya.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        buildConfigField("String", "MAAYA_API_URL", "\"https://YOUR-WORKER.workers.dev/chat\"")
        buildConfigField("String", "SUPABASE_URL", "\"https://bhpadcnhafutosaiwyuv.supabase.co\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"sb_publishable_Nr-Ota_-Ie-jt_7vnP20Qw_cf8s6dlw\"")
    }
}

dependencies {
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
}
