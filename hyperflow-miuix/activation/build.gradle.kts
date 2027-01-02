plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.demu.activation"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 33          // miuix-blur 硬性要求（RuntimeShader），弹窗玻璃要用它
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Miuix 0.9.4 内部引用 androidx.navigationevent，缺这两个会编译不过
    implementation("androidx.navigationevent:navigationevent:1.1.2")
    implementation("androidx.navigationevent:navigationevent-compose:1.1.2")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc08")
    // 弹窗要官方的模糊玻璃材质：glassDialogSurface 走 glass，采样与模糊走 blur。
    // 用 api 而不是 implementation，宿主要一起带上这两个运行时依赖。
    api("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc08")
    api("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc08")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                groupId = "com.handemu"
                artifactId = "activation"
                version = "1.0.0"
                from(components["release"])
            }
        }
    }
}
