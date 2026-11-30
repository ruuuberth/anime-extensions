plugins {
    alias(kei.plugins.multisrc)
}

yuzono {
    baseVersionCode = 5
    libVersion = "14"

    deeplink {
        path("/.*/..*")
    }
}
