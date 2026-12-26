package com.pantech.stonemanager.data

/**
 * v2.2.1 — the six editable saved colour slots under the colour wheel on 조명.
 *
 * Stored in DataStore as one comma-separated string of six entries. A slot holds a 6-digit RRGGBB
 * hex value, or an empty string for an empty slot. The first install (no saved key) gets the six
 * curated swatches the web app used.
 */
object ColorSlots {
    const val COUNT = 6

    /** First-install swatches: 웜 앰버 · 크림 · 코랄 · 세이지 민트 · 스카이 · 라일락. */
    val DEFAULTS: List<String> = listOf("FFBE73", "FFE8C8", "F07E68", "7EC0A8", "76A2EE", "B28EE2")

    /** Parses the stored string; a missing key gives the default swatches, missing entries are empty. */
    fun parse(raw: String?): List<String> {
        if (raw == null) return DEFAULTS
        val parts = raw.split(",")
        return List(COUNT) { index -> normalize(parts.getOrNull(index)) ?: "" }
    }

    fun encode(slots: List<String>): String =
        (0 until COUNT).joinToString(",") { index -> normalize(slots.getOrNull(index)) ?: "" }

    fun hexOf(r: Int, g: Int, b: Int): String =
        "%02X%02X%02X".format(
            r.coerceIn(0, 255),
            g.coerceIn(0, 255),
            b.coerceIn(0, 255)
        )

    /** Null for an empty / malformed slot. */
    fun rgbOf(hex: String?): Triple<Int, Int, Int>? {
        val clean = normalize(hex) ?: return null
        return Triple(
            clean.substring(0, 2).toInt(16),
            clean.substring(2, 4).toInt(16),
            clean.substring(4, 6).toInt(16)
        )
    }

    /** Returns a copy of [slots] with slot [index] set to [hex], or emptied when [hex] is null. */
    fun withSlot(slots: List<String>, index: Int, hex: String?): List<String> {
        if (index !in 0 until COUNT) return slots
        val next = MutableList(COUNT) { i -> slots.getOrNull(i).orEmpty() }
        next[index] = hex?.let { normalize(it) } ?: ""
        return next
    }

    private fun normalize(raw: String?): String? {
        val clean = raw?.trim()?.removePrefix("#")?.uppercase() ?: return null
        if (clean.length != 6) return null
        if (clean.any { it !in "0123456789ABCDEF" }) return null
        return clean
    }
}
