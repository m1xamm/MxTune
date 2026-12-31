package mxtune.app.theme

enum class FontPreset(val storageKey: String) {
    Nunito("nunito"),
    Regular("regular"),
    Serif("serif"),
    Monospace("monospace"),
    Imported("imported"),
    System("system"),
}

data class ImportedFont(val id: String, val name: String)

data class FontSettings(
    val preset: FontPreset = FontPreset.Nunito,
    val sizePercent: Int = 100,
    val weightOffset: Int = 0,
    val letterSpacingPercent: Int = 0,
    val lineHeightPercent: Int = 100,
    val imported: ImportedFont? = null,
) {
    companion object {
        val SizeRange = 85..130
        val WeightRange = -2..2
        val LetterSpacingRange = -3..8
        val LineHeightRange = 90..140
    }
}
