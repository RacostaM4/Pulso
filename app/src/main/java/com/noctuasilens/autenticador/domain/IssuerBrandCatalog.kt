package com.noctuasilens.autenticador.domain

import kotlin.math.abs

/**
 * Local brand identity used to draw circular monogram badges in the vault list.
 * Uses pure Kotlin ARGB `Long` values to remain 100% JVM unit-testable.
 */
data class IssuerBrand(
    val id: String,
    val displayName: String,
    val monogram: String,
    val backgroundColorArgb: Long,
    val foregroundColorArgb: Long = 0xFFFFFFFFL,
)

/**
 * 100% offline catalog of 50+ popular 2FA issuers (global tech, privacy, dev, finance,
 * gaming, and Mexican banking).
 */
object IssuerBrandCatalog {

    private data class BrandRule(
        val keywords: List<String>,
        val brand: IssuerBrand,
    )

    private val FALLBACK_COLORS = listOf(
        0xFF2563EBL, // Blue
        0xFF0F766EL, // Teal
        0xFF7C3AEDL, // Violet
        0xFFBE123CL, // Rose
        0xFFB45309L, // Amber
        0xFF0369A1L, // Sky
        0xFF4338CAL, // Indigo
        0xFF15803DL, // Green
    )

    private val RULES: List<BrandRule> = listOf(
        // Big Tech & Productivity
        BrandRule(listOf("google", "gmail", "youtube"), IssuerBrand("google", "Google", "G", 0xFF4285F4L)),
        BrandRule(listOf("github"), IssuerBrand("github", "GitHub", "GH", 0xFF24292FL)),
        BrandRule(listOf("gitlab"), IssuerBrand("gitlab", "GitLab", "GL", 0xFFFC6D26L)),
        BrandRule(listOf("microsoft", "outlook", "azure", "xbox"), IssuerBrand("microsoft", "Microsoft", "MS", 0xFF0078D4L)),
        BrandRule(listOf("apple", "icloud"), IssuerBrand("apple", "Apple", "A", 0xFF1D1D1FL)),
        BrandRule(listOf("aws", "amazon web"), IssuerBrand("aws", "AWS", "AW", 0xFFFF9900L, 0xFF111827L)),
        BrandRule(listOf("amazon"), IssuerBrand("amazon", "Amazon", "AZ", 0xFFFF9900L, 0xFF111827L)),
        BrandRule(listOf("proton", "protonmail"), IssuerBrand("proton", "Proton", "P", 0xFF6D4AFFL)),
        BrandRule(listOf("cloudflare"), IssuerBrand("cloudflare", "Cloudflare", "CF", 0xFFF38020L)),
        BrandRule(listOf("bitwarden"), IssuerBrand("bitwarden", "Bitwarden", "BW", 0xFF175DDCL)),
        BrandRule(listOf("1password"), IssuerBrand("1password", "1Password", "1P", 0xFF0094F5L)),
        BrandRule(listOf("dropbox"), IssuerBrand("dropbox", "Dropbox", "DB", 0xFF0061FFL)),
        BrandRule(listOf("slack"), IssuerBrand("slack", "Slack", "SL", 0xFF4A154BL)),
        BrandRule(listOf("notion"), IssuerBrand("notion", "Notion", "N", 0xFF191919L)),
        BrandRule(listOf("figma"), IssuerBrand("figma", "Figma", "FG", 0xFFA259FFL)),
        BrandRule(listOf("atlassian", "jira", "confluence"), IssuerBrand("atlassian", "Atlassian", "AT", 0xFF0052CCL)),
        BrandRule(listOf("zoom"), IssuerBrand("zoom", "Zoom", "ZM", 0xFF2D8CFFL)),
        BrandRule(listOf("adobe"), IssuerBrand("adobe", "Adobe", "AD", 0xFFFF0000L)),
        BrandRule(listOf("oracle"), IssuerBrand("oracle", "Oracle", "OR", 0xFFC74634L)),
        BrandRule(listOf("ibm"), IssuerBrand("ibm", "IBM", "IB", 0xFF0F62FEL)),
        BrandRule(listOf("docker"), IssuerBrand("docker", "Docker", "DK", 0xFF2496EDL)),
        BrandRule(listOf("digitalocean"), IssuerBrand("digitalocean", "DigitalOcean", "DO", 0xFF0080FFL)),

        // AI
        BrandRule(listOf("openai", "chatgpt"), IssuerBrand("openai", "OpenAI", "OA", 0xFF10A37FL)),
        BrandRule(listOf("anthropic", "claude"), IssuerBrand("anthropic", "Anthropic", "AN", 0xFFD97757L)),

        // Social & Comms
        BrandRule(listOf("discord"), IssuerBrand("discord", "Discord", "DC", 0xFF5865F2L)),
        BrandRule(listOf("reddit"), IssuerBrand("reddit", "Reddit", "RD", 0xFFFF4500L)),
        BrandRule(listOf("instagram"), IssuerBrand("instagram", "Instagram", "IG", 0xFFE1306CL)),
        BrandRule(listOf("facebook", "meta"), IssuerBrand("meta", "Meta", "M", 0xFF0866FFL)),
        BrandRule(listOf("whatsapp"), IssuerBrand("whatsapp", "WhatsApp", "WA", 0xFF25D366L, 0xFF0B2E1AL)),
        BrandRule(listOf("telegram"), IssuerBrand("telegram", "Telegram", "TG", 0xFF26A5E4L)),
        BrandRule(listOf("signal"), IssuerBrand("signal", "Signal", "SG", 0xFF3A76F0L)),
        BrandRule(listOf("linkedin"), IssuerBrand("linkedin", "LinkedIn", "IN", 0xFF0A66C2L)),
        BrandRule(listOf("twitter", "x.com"), IssuerBrand("x", "X", "X", 0xFF111827L)),

        // Banking Mexico & LATAM
        BrandRule(listOf("bbva", "bancomer"), IssuerBrand("bbva", "BBVA", "BV", 0xFF004481L)),
        BrandRule(listOf("banorte"), IssuerBrand("banorte", "Banorte", "BN", 0xFFEB0029L)),
        BrandRule(listOf("santander"), IssuerBrand("santander", "Santander", "ST", 0xFFEC0000L)),
        BrandRule(listOf("banamex", "citibanamex"), IssuerBrand("banamex", "Banamex", "BM", 0xFF003B70L)),
        BrandRule(listOf("mercado pago", "mercadopago", "mercado libre", "mercadolibre"), IssuerBrand("mercadolibre", "Mercado Libre", "ML", 0xFFFFE600L, 0xFF1F2937L)),
        BrandRule(listOf("nubank", "nu mexico"), IssuerBrand("nubank", "Nu", "NU", 0xFF820AD1L)),

        // Payments & Crypto
        BrandRule(listOf("paypal"), IssuerBrand("paypal", "PayPal", "PP", 0xFF003087L)),
        BrandRule(listOf("stripe"), IssuerBrand("stripe", "Stripe", "SP", 0xFF635BFFL)),
        BrandRule(listOf("binance"), IssuerBrand("binance", "Binance", "BI", 0xFFF0B90BL, 0xFF111827L)),
        BrandRule(listOf("coinbase"), IssuerBrand("coinbase", "Coinbase", "CB", 0xFF0052FFL)),
        BrandRule(listOf("kraken"), IssuerBrand("kraken", "Kraken", "KR", 0xFF5741D9L)),
        BrandRule(listOf("wise", "transferwise"), IssuerBrand("wise", "Wise", "WS", 0xFF9FE870L, 0xFF163300L)),
        BrandRule(listOf("revolut"), IssuerBrand("revolut", "Revolut", "RV", 0xFF191C1FL)),

        // Gaming & Media
        BrandRule(listOf("steam", "valve"), IssuerBrand("steam", "Steam", "SM", 0xFF1B2838L)),
        BrandRule(listOf("nintendo"), IssuerBrand("nintendo", "Nintendo", "NT", 0xFFE60012L)),
        BrandRule(listOf("playstation", "sony"), IssuerBrand("sony", "Sony", "PS", 0xFF003791L)),
        BrandRule(listOf("epic games", "epicgames"), IssuerBrand("epic", "Epic Games", "EG", 0xFF313131L)),
        BrandRule(listOf("twitch"), IssuerBrand("twitch", "Twitch", "TW", 0xFF9146FFL)),
        BrandRule(listOf("spotify"), IssuerBrand("spotify", "Spotify", "SF", 0xFF1DB954L, 0xFF0B2E16L)),

        // Mobility & Travel
        BrandRule(listOf("uber"), IssuerBrand("uber", "Uber", "UB", 0xFF000000L)),
        BrandRule(listOf("airbnb"), IssuerBrand("airbnb", "Airbnb", "AB", 0xFFFF5A5FL)),
    )

    val catalogSize: Int get() = RULES.size

    /**
     * Resolves an [IssuerBrand] from [issuer] and [accountName], case-insensitively.
     * Falls back to a deterministic color + 1-2 character monogram for unknown services.
     */
    fun resolve(issuer: String, accountName: String = ""): IssuerBrand {
        val issuerClean = issuer.trim().lowercase()
        val accountClean = accountName.trim().lowercase()

        if (issuerClean.isNotEmpty()) {
            // Exact match for single-letter issuer "X"
            if (issuerClean == "x") {
                return IssuerBrand("x", "X", "X", 0xFF111827L)
            }
            for (rule in RULES) {
                if (rule.keywords.any { issuerClean.contains(it) }) {
                    return rule.brand
                }
            }
        }

        if (accountClean.isNotEmpty()) {
            for (rule in RULES) {
                if (rule.keywords.any { accountClean.contains(it) }) {
                    return rule.brand
                }
            }
        }

        val label = issuer.trim().ifEmpty { accountName.trim() }.ifEmpty { "2FA" }
        val monogram = buildMonogram(label)
        val color = FALLBACK_COLORS[abs(label.lowercase().hashCode()) % FALLBACK_COLORS.size]
        return IssuerBrand(
            id = "custom_${label.lowercase()}",
            displayName = label,
            monogram = monogram,
            backgroundColorArgb = color,
        )
    }

    private fun buildMonogram(label: String): String {
        val tokens = label.split(Regex("[\\s._@-]+")).filter { it.isNotEmpty() }
        return when {
            tokens.size >= 2 -> "${tokens[0].first().uppercaseChar()}${tokens[1].first().uppercaseChar()}"
            label.length >= 2 -> label.substring(0, 2).uppercase()
            else -> label.uppercase()
        }
    }
}
