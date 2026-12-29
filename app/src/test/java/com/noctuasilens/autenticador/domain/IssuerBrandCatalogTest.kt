package com.noctuasilens.autenticador.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IssuerBrandCatalogTest {

    @Test
    fun catalogHasAtLeast45Brands() {
        assertTrue(
            "Expected >= 45 brand definitions, got ${IssuerBrandCatalog.catalogSize}",
            IssuerBrandCatalog.catalogSize >= 45,
        )
    }

    @Test
    fun matchesMajorBrandsCaseInsensitively() {
        assertEquals("GH", IssuerBrandCatalog.resolve("GITHUB").monogram)
        assertEquals("G", IssuerBrandCatalog.resolve("google").monogram)
        assertEquals("P", IssuerBrandCatalog.resolve("ProtonMail").monogram)
        assertEquals("CF", IssuerBrandCatalog.resolve("Cloudflare Zero Trust").monogram)
        assertEquals("BW", IssuerBrandCatalog.resolve("bitwarden").monogram)
        assertEquals("X", IssuerBrandCatalog.resolve("X").monogram)
    }

    @Test
    fun matchesMexicanBanks() {
        assertEquals("BV", IssuerBrandCatalog.resolve("BBVA México").monogram)
        assertEquals("BN", IssuerBrandCatalog.resolve("Banorte").monogram)
        assertEquals("ST", IssuerBrandCatalog.resolve("Santander").monogram)
        assertEquals("BM", IssuerBrandCatalog.resolve("Citibanamex").monogram)
        assertEquals("ML", IssuerBrandCatalog.resolve("Mercado Pago").monogram)
    }

    @Test
    fun fallsBackToAccountNameWhenIssuerEmpty() {
        assertEquals("GH", IssuerBrandCatalog.resolve("", "alice@github.com").monogram)
    }

    @Test
    fun producesDeterministicFallbackForUnknownIssuer() {
        val a = IssuerBrandCatalog.resolve("Noctua Internal Vault")
        val b = IssuerBrandCatalog.resolve("Noctua Internal Vault")
        assertEquals("NI", a.monogram)
        assertEquals(a.backgroundColorArgb, b.backgroundColorArgb)
    }
}
