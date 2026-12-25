import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "AnimeOnline.Ninja"
    versionCode = 66
    contentWarning = ContentWarning.SAFE
    libVersion = "14"
    theme = "dooplay"

    source {
        lang = "es"
        baseUrl {
            custom("https://ww3.animeonline.ninja")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
    implementation(project(":lib:mixdropextractor"))
}
