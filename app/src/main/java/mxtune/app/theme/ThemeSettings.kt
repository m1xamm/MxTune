package mxtune.app.theme

enum class ThemeMode(val storageKey: String) {
    System("system"),
    Light("light"),
    Dark("dark"),
}

enum class ColorTheme(val storageKey: String) {
    Default("default"),
    Monochrome("monochrome"),
    Rainbow("rainbow"),
    Aurora("aurora"),
    Expressive("expressive"),
    Fruit("fruit"),
    Contrast("contrast"),
    Synthwave("synthwave"),
}

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.System,
    val accentHue: Float = 272f,
    val accentBrightness: Float = 0.66f,
    val amoled: Boolean = false,
    val dynamicColor: Boolean = true,
    val colorTheme: ColorTheme = ColorTheme.Default,
    val rainbowSpeed: Float = 1f,
    val auroraSpeed: Float = 1f,
    val customThemes: List<CustomTheme> = emptyList(),
    val selectedCustomThemeId: String? = null,
    val font: FontSettings = FontSettings(),
)
