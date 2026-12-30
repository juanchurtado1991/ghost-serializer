import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kover)
}

kotlin {
    android {
        namespace = "com.ghost.serialization.api"
        compileSdk = 36
        aarMetadata {
            minCompileSdk = libs.versions.android.min.compile.sdk.get().toInt()
        }
        optimization {
            consumerKeepRules.file("ghost-proguard-rules.pro")
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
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

    sourceSets {
        commonMain.dependencies {
            // Core annotations and types only. Keep runtime deps zero.
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
