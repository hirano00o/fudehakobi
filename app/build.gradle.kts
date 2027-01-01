import com.google.protobuf.gradle.id

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.protobuf)
}

// 設定画面の「このアプリについて」に出す、ビルドの元。取れなければ（git がない、リポジトリでない）空にし、
// 画面には「不明」と出す。ビルドは止めない。
val sourceCommit = runCatching {
    providers.exec {
        commandLine("git", "rev-parse", "--short=12", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
}.getOrDefault("")

// 同梱する Mozc の版。取得のスクリプトが固定しているコミット。
val mozcCommit = Regex("""^MOZC_COMMIT=([0-9a-f]{40})$""", RegexOption.MULTILINE)
    .find(rootProject.file("scripts/fetch_deps.sh").readText())
    ?.groupValues?.get(1)
    ?: error("scripts/fetch_deps.sh に MOZC_COMMIT がない")

android {
    namespace = "dev.hirano00o.fudehakobi"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.hirano00o.fudehakobi"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "SOURCE_COMMIT", "\"$sourceCommit\"")
        buildConfigField("String", "MOZC_COMMIT", "\"${mozcCommit.take(12)}\"")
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

    buildTypes {
        // 配るのは release。debug はデバッグ可能の印が付き、PC につなぐとアプリの領域
        // （学習内容、登録した語）を読み出せるので、配らない。
        // ここでは署名しない。署名は、ビルドの後に、鍵を持つ別のジョブが行う（.github/workflows/apk.yml）。
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    // ライセンスの表示に使う文面。assets は scripts/ が生成するもの（git に入れない）なので、別の場所に置いて同梱する。
    sourceSets["main"].assets.srcDir("src/main/notices")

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
    // LicensesAssetsTest が読む。変えたら、テストをやり直す。
    inputs.dir("src/main/notices")
    testLogging {
        // 通った件数を CI の記録で確かめられるように、成功も出す（core と同じ）。
        events("passed", "failed", "skipped")
    }
}
