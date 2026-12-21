import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Hentaijk"
    versionCode = 23
    contentWarning = ContentWarning.NSFW
    libVersion = "14"

    source {
        lang = "es"
        baseUrl {
            custom("https://hentaijk.com")
        }
    }
}

dependencies {
    implementation(project(":lib:okruextractor"))
}
