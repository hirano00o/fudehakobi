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
    // 結果は Gradle から見えない条件（Mozc の有無、FUDEHAKOBI_REQUIRE_MOZC）で変わるので、前の結果を使い回さない。
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    testLogging {
        // 通った件数を CI の記録で確かめられるように、成功も出す。
        events("passed", "failed", "skipped")
    }
}
