plugins {
    alias(kei.plugins.multisrc)
}

dependencies {
    api(project(":lib:serverresolver"))
    api(project(":lib:universalextractor"))
}

yuzono {
    baseVersionCode = 19
    libVersion = "14"
}
