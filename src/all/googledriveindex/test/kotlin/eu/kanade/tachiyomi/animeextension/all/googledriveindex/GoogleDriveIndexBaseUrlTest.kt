package eu.kanade.tachiyomi.animeextension.all.googledriveindex

import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleDriveIndexBaseUrlTest {

    @Test
    fun `an empty domain list yields an empty base url`() {
        assertEquals("", firstDomain(emptyList()))
    }

    @Test
    fun `the default unconfigured list yields an empty base url`() {
        assertEquals("", firstDomain("".split(",")))
    }

    @Test
    fun `the first configured domain is used`() {
        assertEquals(
            "https://first.example/0:/",
            firstDomain(listOf("https://first.example/0:/", "https://second.example/0:/")),
        )
    }

    @Test
    fun `the optional name prefix is stripped from the first domain`() {
        assertEquals(
            "https://first.example/0:/",
            firstDomain(listOf("[drive 1]https://first.example/0:/", "https://second.example/0:/")),
        )
    }
}
