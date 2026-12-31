import com.google.protobuf.gradle.id

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.protobuf)
}

android {
    namespace = "dev.hirano00o.fudehakobi"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.hirano00o.fudehakobi"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                targets += "fudehakobi_ai"
                // debug ビルドでも推論部分は最適化する。最適化なしでは実用にならないほど遅い。
                arguments += "-DCMAKE_BUILD_TYPE=Release"
                // CI では警告をエラーにする。手元では、NDK の版による警告の差でビルドを止めない。
                if (System.getenv("CI") == "true") arguments += "-DFUDEHAKOBI_WARNINGS_AS_ERRORS=ON"
            }
        }
    }

    externalNativeBuild {
        cmake { path = file("../native/ai/CMakeLists.txt") }
    }

    // FUDEHAKOBI_DEBUG_KEYSTORE があれば、debug の APK をその鍵で署名する（.github/workflows/apk.yml）。
    // 鍵が毎回同じなら、前の APK の上に入れられる。なければ、その環境の debug の鍵を使う。
    System.getenv("FUDEHAKOBI_DEBUG_KEYSTORE")?.let { keystore ->
        signingConfigs.getByName("debug") {
            storeFile = file(keystore)
            storeType = "pkcs12"
            storePassword = System.getenv("FUDEHAKOBI_DEBUG_KEYSTORE_PASSWORD")
            keyAlias = "hitoiki-debug"
            keyPassword = storePassword
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    androidResources {
        noCompress += listOf("gguf", "data")
    }
}

protobuf {
    protoc { artifact = libs.protobuf.protoc.get().toString() }
    generateProtoTasks {
        all().configureEach {
            builtins { id("java") { option("lite") } }
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.protobuf.javalite)
    implementation(libs.androidx.emojipicker)
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    testLogging {
        // 通った件数を CI の記録で確かめられるように、成功も出す（core と同じ）。
        events("passed", "failed", "skipped")
    }
}
