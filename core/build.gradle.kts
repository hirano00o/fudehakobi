plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    // テストの結果は環境（Mozc の有無）で変わる。条件が違う実行の結果を使い回さない。
    inputs.property("requireMozc", providers.environmentVariable("HITOIKI_REQUIRE_MOZC").orElse(""))
    testLogging {
        events("failed", "skipped")
    }
}
