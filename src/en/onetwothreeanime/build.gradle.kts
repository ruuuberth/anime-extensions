import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "123Anime"
    versionCode = 6
    contentWarning = ContentWarning.SAFE
    libVersion = "14"

    source {
        lang = "en"
        // Only live mirror left: 123anime.la no longer resolves and the rest 301 to the hub
        baseUrl {
            custom("https://123animehub.cc")
        }
    }
}

dependencies {
    implementation("com.github.komikku-app.nanohttpd:nanohttpd:gradle-upgrade-SNAPSHOT")
}
