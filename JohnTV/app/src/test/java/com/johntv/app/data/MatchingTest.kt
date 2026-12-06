package com.johntv.app.data

import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class MatchingTest {
    companion object {
        @JvmStatic
        @BeforeClass
        fun setup() {
            Logos.load(File("src/main/assets/logo_index.json").readText())
        }
    }

    private fun file(name: String, c: Country) = Logos.resolve(name, c)?.substringAfterLast('/')

    @Test
    fun greekLogos() {
        assertEquals("ant1-gr.png", file("GR: ANT1 HD", Country.GR))
        assertEquals("mega-channel-gr.png", file("MEGA FHD", Country.GR))
        assertEquals("mega-channel-gr.png", file("|GR| Mega HD", Country.GR))
        assertEquals("skai-tv-gr.png", file("GR: SKAI HD", Country.GR))
        assertEquals("star-channel-gr.png", file("Star Channel HD", Country.GR))
        assertEquals("alpha-tv-gr.png", file("GR: ALPHA FHD", Country.GR))
        assertEquals("ert1-gr.png", file("ERT 1 HD", Country.GR))
        assertEquals("ert1-gr.png", file("GR| EPT 1 HD", Country.GR))
        assertEquals("ert1-gr.png", file("ΕΡΤ1", Country.GR))
        assertEquals("open-tv-gr.png", file("OPEN BEYOND HD", Country.GR))
        assertEquals("action-24-gr.png", file("ACTION 24", Country.GR))
    }

    @Test
    fun germanLogos() {
        assertEquals("das-erste-de.png", file("DE: ARD Das Erste HD", Country.DE))
        assertEquals("zdf-de.png", file("ZDF HD", Country.DE))
        assertEquals("pro-sieben-de.png", file("DE: Pro7 FHD", Country.DE))
        assertEquals("sat-1-de.png", file("SAT.1 HD", Country.DE))
        assertEquals("rtl-zwei-de.png", file("RTL 2 HD", Country.DE))
        assertEquals("kabel-eins-de.png", file("Kabel 1 HD", Country.DE))
        assertEquals("vox-de.png", file("VOX HD", Country.DE))
    }

    @Test
    fun turkishLogos() {
        assertEquals("trt-1-tr.png", file("TR: TRT 1 HD", Country.TR))
        assertEquals("show-tr.png", file("SHOW TV HD", Country.TR))
        assertEquals("kanal-d-tr.png", file("Kanal D HD", Country.TR))
        assertEquals("atv-tr.png", file("ATV HD", Country.TR))
        assertEquals("star-tv-tr.png", file("STAR TV FHD", Country.TR))
    }

    @Test
    fun noCrossCountryLogo() {
        // "Star" darf in DE nicht das griechische oder türkische Logo bekommen
        val de = Logos.resolve("Star HD", Country.DE)
        assert(de == null || de.contains("/germany/"))
    }

    @Test
    fun countries() {
        assertEquals(Country.GR, Country.of("EU | GREECE"))
        assertEquals(Country.GR, Country.of("GR | Ελληνικά"))
        assertEquals(Country.DE, Country.of("EU | GERMANY"))
        assertEquals(Country.DE, Country.of("DE: Sport"))
        assertEquals(Country.TR, Country.of("EU | TÜRKİYE"))
        assertEquals(Country.TR, Country.of("TR ULUSAL"))
        assertEquals(null, Country.of("UK | ENTERTAINMENT"))
        assertEquals(null, Country.of("GR | XXX ADULT"))
        assertEquals(null, Country.of("[ES] CRIMEN / NOVELAS DE MISTERIO"))
        assertEquals(Country.DE, Country.of("[DE] NEUE FILME"))
        assertEquals(Country.TR, Country.of("TR| YERLI FILMLER"))
        assertEquals(Country.GR, Country.of("EU | GREECE ΑΘΛΗΤΙΚΑ"))
        assertEquals("NOVA SPORT PRIME HD", Country.stripPrefix("GR| NOVA SPORT PRIME HD"))
        assertEquals("Savage Streets", Country.stripPrefix("DE| Savage Streets"))
        assertEquals("ZDF HD", Country.stripPrefix("ZDF HD"))
        assertEquals(true, Country.isSeparator("✦●✦ |GR| NOVA ✦●✦"))
        assertEquals(false, Country.isSeparator("|GR| NOVA"))
    }
}
