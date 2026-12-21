import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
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

// The extension generator only processes the main variant; the test source set has no @Source class.
tasks.matching { it.name == "kspDebugUnitTestKotlin" }.configureEach {
    enabled = false
}

yuzono {
    name = "JavGG"
    versionCode = 26
    contentWarning = ContentWarning.NSFW
    libVersion = "14"

    source {
        lang = "all"
        baseUrl {
            custom("https://javgg.net")
        }
    }
}

dependencies {
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:vidhideextractor"))
    implementation(project(":lib:voeextractor"))
    implementation(project(":lib:youruploadextractor"))

    testImplementation(libs.junit)
    testImplementation(libs.bundles.common)
}
