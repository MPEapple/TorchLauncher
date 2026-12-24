import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val uiShell = (findProperty("uiShell") as String?) == "1"

// 发布签名：密钥与口令放在 signing/keystore.properties，不进仓库
val keystoreProps = Properties().apply {
    val file = rootProject.file("signing/keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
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
    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        // 项目 Apache-2.0 全开源，混淆/加密无意义，release 与 debug 一样不混淆。
        release {
            isMinifyEnabled = false
            // 没给密钥时仍出未签名包，CI 之类没有密钥的场景不会因此失败
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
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
    // Compose 渲染验证：Robolectric 在 JVM 上跑真实 Android 框架 + Compose 合成，
    // 不需要模拟器或 KVM，用来验证 Composable 能真正渲染、不抛异常。
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("org.tukaani:xz:1.9")
    implementation("com.tencent:mmkv:2.4.3")
    implementation("com.google.code.gson:gson:2.15.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout-compose:1.1.1")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")

    // ===== 服务端模块（torch-server AAR）=====
    // 开服的全部逻辑与 UI 都在 AAR 里，火把只负责加载 TorchHostScreen 入口。
    // AAR 随源码进仓库，克隆即可编译；更新时重新构建 torch-server 覆盖即可。
    implementation(files("libs/torch-server.aar"))
    // AAR 传递依赖（文件方式不会自动传递，手动补齐）
    val ktorVersion = "2.3.12"
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
}
