import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "FlixLatam"
    versionCode = 30
    contentWarning = ContentWarning.SAFE
    libVersion = "14"
    theme = "dooplay"

    source {
        lang = "es"
        baseUrl {
            custom("https://flixlatam.com")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
    implementation(project(":lib:cryptoaes"))
}
