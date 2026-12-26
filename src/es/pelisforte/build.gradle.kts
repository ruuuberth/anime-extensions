import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "PelisForte"
    versionCode = 58
    contentWarning = ContentWarning.SAFE
    libVersion = "14"

    source {
        lang = "es"
        baseUrl {
            custom("https://www2.pelisforte.se")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
}
