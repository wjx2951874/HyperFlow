plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.hyperflowplus"
    // 0.9.5-rc02 的 miuix 工件要求 compileSdk 37.2（AGP 9 minor API 语法），
    // 停在 37.0 会直接卡在 checkReleaseAarMetadata。
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.hyperflowplus"
        minSdk = 33          // miuix-blur 硬性要求（RuntimeShader）
        targetSdk = 35
        versionCode = 284
        versionName = "1.2.0-beta83"
        // beta53：开 R8 + keep 让 Xposed 入口进主 dex（beta52 的 multiDexKeepProguard 在
        // AGP9+minSdk33 下被 D8 独立模式忽略，dex 分配未变）。R8 模式下 keep 类强制进主 dex，
        // zygote 期 LSPosed 才能加载 XposedEntry → system_server 注入恢复（分身跳转/密码捕获）。
    }

    val hfKeystore = File("${rootProject.projectDir}/keystore.jks")
    signingConfigs {
        if (hfKeystore.exists()) {
            create("release") {
                storeFile = hfKeystore
                storePassword = System.getenv("HF_KEY_PASS")?.takeIf { it.isNotEmpty() } ?: "hyperflowplus"
                keyAlias = System.getenv("HF_KEY_ALIAS")?.takeIf { it.isNotEmpty() } ?: "hyperflowplus"
                keyPassword = System.getenv("HF_KEY_PASS")?.takeIf { it.isNotEmpty() } ?: "hyperflowplus"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }


    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/java")
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    // Compose BOM（Miuix 依赖的基础 Compose UI）
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-core")
    // v0.5.13：InstallerX 同款状态卡图标（Rounded.CheckCircleOutline / ErrorOutline 圆环家族，
    // Google Material Icons 官方开源库 Apache-2.0；R8 会裁剪未使用图标，包体增量很小）
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.9.3")
    // v0.5.12：FileProvider（分享运行日志文件）
    implementation("androidx.core:core-ktx:1.13.1")

    // Miuix（HyperOS 风格）核心 / 设置项 / 图标
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc02")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc02")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.5-rc02")

    // 1.1.0：导航栈（NavDisplay 页面转场）+ 超椭圆圆角（squircle）—— miuix 0.9.4 专属模块
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:0.9.5-rc02")
    implementation("top.yukonga.miuix.kmp:miuix-squircle-android:0.9.5-rc02")
    // 弹窗兜底返回分发器：根 Scaffold 的 MiuixPopupHost 提升到 entry 外时提供 owner，消除
    // "No NavigationEventDispatcher was provided via LocalNavigationEventDispatcherOwner" 闪退
    implementation("androidx.navigationevent:navigationevent-compose:1.1.2")
    implementation("androidx.navigationevent:navigationevent:1.1.2")

    // 1.1.0：预测性返回（反射调用 hidden API setEnableOnBackInvokedCallback，00 规范 §10）
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")

    // 1.1.0：导航返回栈持久化（miuix-nav 硬要求 @Serializable Route，JSON 存取）
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    // Miuix 模糊（柔光玻璃，minSdk 33）
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc02")
    // 1.2.0：官方玻璃导航栏（miuix-glass 0.9.5-rc02 起才有；0.9.4 无此工件）。
    // 自带传递依赖 miuix-material / miuix-blur / miuix-ui，无需重复声明。
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc02")

    // 1.2.0：液态玻璃 —— Kyant0/AndroidLiquidGlass 的 Backdrop 库（Apache-2.0）。
    // 官方 miuix-glass 的 GlassStyle 档位在真机上区分不出液态感，这一态改用该开源库：
    // lens（圆角矩形折射 + 色散）、vibrancy（提纯）、innerShadow（内阴影）都由库提供，
    // 本项目只负责底栏的排版与动效。
    implementation("io.github.kyant0:backdrop:2.0.2")


    // LSPosed libxposed API（compileOnly；官方 Maven 坐标，与 LSPosed 2.2.x 运行时混淆签名一致）
    // libxposed service：App 侧绑定 LSPosed daemon，秒级实时获取框架连接与模块作用域（参考 HyperModifier）
    implementation("io.github.libxposed:service:102.0.0")
    compileOnly("io.github.libxposed:api:102.0.0")

    implementation("org.json:json:20240303")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}
