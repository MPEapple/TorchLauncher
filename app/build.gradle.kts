plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val uiShell = (findProperty("uiShell") as String?) == "1"
@Suppress("UNUSED_VARIABLE")


android {
    namespace = "com.torch.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.torch.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 202
        versionName = "2.0.2"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
    }
    buildFeatures { compose = true }
    sourceSets {
        getByName("main") {
            if (uiShell) {
                jniLibs.setSrcDirs(listOf<File>())
                assets.setSrcDirs(listOf<File>())
            }
        }
    }
    packaging {
        if (uiShell) {
            jniLibs.excludes += "**/*.so"
            resources.excludes += "assets/runtime/java/**"
        }
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
        // 关键：JVM 侧要按真实路径 dlopen，native 必须解压到 nativeLibraryDir
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    // JRE 分片是 tar.xz，Android 没有原生 xz 支持
    implementation("org.apache.commons:commons-compress:1.26.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.tukaani:xz:1.9")
    implementation("com.tencent:mmkv:2.4.3")
    implementation("com.google.code.gson:gson:2.15.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout-compose:1.1.1")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")

    // 输入子系统（从 FCL 搬入）依赖
    // TouchController 的启动器侧代理：和游戏内 mod 走 socket 通信
    // Maven Central 对 aar 偶发 503，落成本地文件
}
