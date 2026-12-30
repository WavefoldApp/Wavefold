package app.wavefold.player.data

/** Stable, opaque RGB tokens. Old named palette keys remain valid indefinitely. */
internal data class FolderColors(val start: Int, val end: Int = start, val direction: String = "diagonal") {
    val gradient: Boolean get() = start != end
    fun token(): String = if (!gradient) "solid:" + hex(start) else "gradient:" + hex(start) + ":" + hex(end) + ":" + direction
    companion object {
        val legacy = linkedMapOf(
            "blue" to FolderColors(0x213B58, 0x4275AA),
            "rose" to FolderColors(0x683A55, 0xC86A83),
            "green" to FolderColors(0x254E48, 0x589B83),
            "amber" to FolderColors(0x654825, 0xC28B45),
            "slate" to FolderColors(0x303943, 0x68717D),
            "lilac" to FolderColors(0x48385C, 0x8B79BC),
        )
        val directions = listOf("diagonal", "horizontal", "vertical", "reverse")
        private val rgb = Regex("[0-9A-Fa-f]{6}")
        fun hex(value: Int): String = (value and 0xFFFFFF).toString(16).uppercase(java.util.Locale.ROOT).padStart(6, '0')
        fun parseHex(value: String): Int? = value.removePrefix("#").takeIf(rgb::matches)?.toIntOrNull(16)
        fun parse(token: String): FolderColors? {
            legacy[token]?.let { return it }
            val parts = token.split(':')
            return when {
                parts.size == 2 && parts[0] == "solid" -> parseHex(parts[1])?.let { FolderColors(it) }
                parts.size == 4 && parts[0] == "gradient" && parts[3] in directions -> {
                    val start = parseHex(parts[1]) ?: return null
                    val end = parseHex(parts[2]) ?: return null
                    FolderColors(start, end, parts[3])
                }
                else -> null
            }
        }
        fun normalized(token: String): String = if (token in legacy) token else parse(token)?.token() ?: "blue"
        val solids = listOf(0xD85558, 0xE98250, 0xE1B653, 0xA1BD60, 0x489B79, 0x3BA8A8,
            0x5B9CC8, 0x536BC0, 0x8D6CC1, 0xC77DBD, 0xD68EA9, 0x775A49,
            0x68717D, 0xAEB6C0, 0x292B30, 0xECE6DD).map { FolderColors(it) }
        val gradients = legacy.values.toList() + listOf(
            FolderColors(0x5A233B, 0xD4555C), FolderColors(0xB65D35, 0xF3B766),
            FolderColors(0x8A7D28, 0xD5D988), FolderColors(0x244947, 0xA9D8B3),
            FolderColors(0x193E59, 0x72D9D1), FolderColors(0x3542A1, 0xA7C8F3),
            FolderColors(0x7E4CAA, 0xECA5C5), FolderColors(0x537DA8, 0xF6BBD2),
            FolderColors(0x51443D, 0xDBC7A4), FolderColors(0x28282B, 0x81868D),
        )
    }
}
