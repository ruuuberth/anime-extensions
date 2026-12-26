import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "PelisPlusPh"
    versionCode = 84
    contentWarning = ContentWarning.SAFE
    libVersion = "14"
    theme = "pelisplus"

    source {
        lang = "es"
        baseUrl {
            custom("https://www.pelisplushd.la")
        }
    }
}
