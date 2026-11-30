buildscript {
    dependencies {
        classpath(libs.kotlin.gradle)
        classpath(platform(libs.netty.bom))
        libs.bundles.build.pins.get().forEach { classpath(it) }
    }
}

subprojects {
    configurations.configureEach {
        resolutionStrategy {
            libs.bundles.build.pins.get().forEach { dependency -> force("${dependency.module}:${dependency.version}") }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.serialization) apply false

    alias(kei.plugins.spotless)
}

val buildLogic: IncludedBuild = gradle.includedBuild("build-logic")
tasks {
    listOf("clean", "spotlessApply", "spotlessCheck").forEach { task ->
        named(task) {
            dependsOn(buildLogic.task(":$task"))
        }
    }
}
