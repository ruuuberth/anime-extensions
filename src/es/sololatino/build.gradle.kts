import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "SoloLatino"
    versionCode = 31
    contentWarning = ContentWarning.SAFE
    libVersion = "14"
    theme = "dooplay"

    source {
        lang = "es"
        baseUrl {
            custom("https://sololatino.net")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
    implementation(project(":lib:cryptoaes"))
}
