import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Katanime"
    versionCode = 30
    contentWarning = ContentWarning.SAFE
    libVersion = "14"

    source {
        lang = "es"
        baseUrl {
            custom("https://katanime.net")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
    implementation(project(":lib:sendvidextractor"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:unpacker"))
    implementation(project(":lib:cryptoaes"))
}
