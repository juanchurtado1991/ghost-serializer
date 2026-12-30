import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

kotlin {
    android {
        namespace = "com.ghost.serialization"
        compileSdk = 36
        aarMetadata {
            minCompileSdk = libs.versions.android.min.compile.sdk.get().toInt()
        }
        minSdk = 21
        optimization {
            consumerKeepRules.file("consumer-rules.pro")
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        // AGP 9's com.android.kotlin.multiplatform.library disables Android unit tests by
        // default (single-variant architecture) — opt back in to restore what used to run as
        // testDebugUnitTest under the old com.android.library plugin.
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()
    watchosArm64()
    watchosDeviceArm64()
    watchosSimulatorArm64()
    jvm {
        withSourcesJar()
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    @OptIn(ExperimentalAbiValidation::class)
    abiValidation {
        enabled.set(true)
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        val commonMain by getting {
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
            dependencies {
                api(project(":ghost-api"))
                api(libs.okio)
            }
        }

        // Android compiles to JVM bytecode, so `actual`s with no genuinely Android-specific
        // behavior (no android.* API usage, no minSdk-driven divergence) live here once
        // instead of being hand-duplicated across jvmMain/androidMain.
        val jvmAndroidMain by creating {
            dependsOn(commonMain)
        }
        jvmMain.get().dependsOn(jvmAndroidMain)
        androidMain.get().dependsOn(jvmAndroidMain)

        // Kotlin/Native and Kotlin/Wasm share the same single-threaded-or-@ThreadLocal `actual`s
        // (pools, caches, scalar fallbacks); only genuinely platform-specific ones stay in
        // nativeMain/appleMain/wasmJsMain.
        val nonJvmMain by creating {
            dependsOn(commonMain)
        }
        nativeMain.get().dependsOn(nonJvmMain)
        wasmJsMain.get().dependsOn(nonJvmMain)

        // Fixtures for compiler-plugin serializer linking, which only exists on Native/Wasm.
        val nonJvmTest by creating {
            dependsOn(commonTest.get())
        }
        nativeTest.get().dependsOn(nonJvmTest)
        wasmJsTest.get().dependsOn(nonJvmTest)

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.dependencies {
            // Reference implementation used as a correctness oracle for proto3 JSON
            // conformance tests (ProtoJsonConformanceTest) — JVM-only, test-only.
            implementation(libs.protobuf.java)
            implementation(libs.protobuf.java.util)
            // Coverage-guided fuzzing (ProtoWktFuzzTest) — requires the JUnit5 platform.
            implementation(libs.kotlin.test.junit5)
            implementation(libs.jazzer.junit)
            runtimeOnly(libs.junit.engine)
            // Reference JSON tree used only to parse yaml-test-suite's in.json fixtures for the
            // value-conformance check (GhostYamlTestSuiteConformanceTest) — JVM-only, test-only,
            // not a Ghost runtime dependency.
            implementation(libs.kotlinx.serialization.json)
            // DynamicTest/TestFactory for the data-driven yaml-test-suite harness — JVM-only.
            implementation(libs.junit.jupiter.api)
            // Independent second YAML parser used as a validation oracle for
            // GhostYamlFlatWriter's output (GhostYamlWriterConformanceTest) — JVM-only,
            // test-only, not a Ghost runtime dependency.
            implementation(libs.kaml)
        }
    }
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
    // jazzer-junit's regression mode only replays each @FuzzTest's accumulated
    // .cifuzz-corpus/<class>/<method>/ seeds when Utils.isGatheringCoverage() is true (a
    // coverage agent attached, or this var) — see SeedArgumentsProvider#provideArguments in
    // jazzer-junit's sources. Without it, `./gradlew jvmTest` only ever runs "<empty input>" per
    // @FuzzTest method and every crash a local `JAZZER_FUZZ=1` run found is silently never
    // replayed again, despite each fuzz test's own KDoc claiming otherwise.
    environment("JAZZER_COVERAGE", "true")
}

tasks.register<JavaExec>("yamlComplianceMatrix") {
    group = "verification"
    description = "Prints Ghost's YAML spec-compliance report against the vendored yaml-test-suite snapshot"
    dependsOn("jvmTestClasses")
    classpath = tasks.named<Test>("jvmTest").get().classpath
    mainClass.set("com.ghost.serialization.yaml.testsuite.YamlComplianceReportKt")
}

tasks.register<JavaExec>("yamlWriterComplianceMatrix") {
    group = "verification"
    description = "Prints Ghost's YAML writer conformance report (round-trip + kaml oracle) against the vendored yaml-test-suite snapshot"
    dependsOn("jvmTestClasses")
    classpath = tasks.named<Test>("jvmTest").get().classpath
    mainClass.set("com.ghost.serialization.yaml.testsuite.YamlWriterComplianceReportKt")
}

ksp { arg("ghost.moduleName", "ghost_serialization") }

// Native/Wasm test compilations get ghost-compiler-plugin, linking the nonJvmTest fixtures to
// their serializers exactly as the Gradle plugin does for consumers.
val linkedTestCompilations = listOf(
    "IosArm64Test",
    "IosSimulatorArm64Test",
    "WatchosArm64Test",
    "WatchosDeviceArm64Test",
    "WatchosSimulatorArm64Test",
    "WasmJsTest",
)

dependencies {
    linkedTestCompilations.forEach { compilation ->
        add("kotlinCompilerPluginClasspath$compilation", project(":ghost-compiler-plugin"))
    }
    // KSP runs once on common metadata; all platform targets inherit the generated code
    add("kspCommonMainMetadata", project(":ghost-compiler"))
}

// Ensure KSP metadata runs before any compile or sourcesJar task
tasks.configureEach {
    val isSourcesJar = name.contains("sourcesJar", ignoreCase = true)
    if ((name.startsWith("compile") || name.startsWith("ksp") || isSourcesJar) && name != "kspCommonMainKotlinMetadata") {
        dependsOn(tasks.matching { it.name == "kspCommonMainKotlinMetadata" })
    }
}
