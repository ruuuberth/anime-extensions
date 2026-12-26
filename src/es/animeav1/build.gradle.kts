import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "AnimeAv1"
    versionCode = 15
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl {
            custom("https://animeav1.com")
        }
    }
}

dependencies {
    implementation(project(":lib:serverresolver"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:pixeldrainextractor"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:megaextractor"))
    implementation(project(":lib:universalextractor"))
}
