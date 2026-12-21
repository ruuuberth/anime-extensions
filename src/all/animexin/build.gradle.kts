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

tasks.matching { it.name == "kspDebugUnitTestKotlin" }.configureEach {
    enabled = false
}

yuzono {
    name = "AnimeXin"
    versionCode = 29
    contentWarning = ContentWarning.SAFE
    libVersion = "14"
    theme = "animestream"

    source {
        lang = "all"
        id = 4620219025406449669L
        baseUrl {
            custom("https://animexin.dev")
        }
    }
}

dependencies {
    implementation(project(":lib:dailymotionextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:gdriveplayerextractor"))
    implementation(project(":lib:doodextractor"))
    implementation(project(":lib:rumbleextractor"))
    implementation(project(":lib:megaextractor"))
    implementation(project(":lib:playlistutils"))

    testImplementation(libs.junit)
    testImplementation(libs.bundles.common)
}
