plugins {
    alias(kei.plugins.library)
}

android {
    sourceSets {
        named("test") {
            java.directories.clear()
            java.directories.add("test/java")
            kotlin.directories.clear()
            kotlin.directories.add("test/kotlin")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":lib:cryptoaes"))
    implementation(project(":lib:unpacker"))

    testImplementation(libs.bundles.common)
    testImplementation(libs.junit)
}
