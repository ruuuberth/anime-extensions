import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "AnimeYT.es"
    versionCode = 35
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl {
            custom("https://animeyt.cc")
        }
    }
}

dependencies {
    implementation(project(":lib:burstcloudextractor"))
    implementation(project(":lib:filemoonextractor"))
    implementation(project(":lib:megaextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:universalextractor"))
    implementation(project(":lib:youruploadextractor"))
}
