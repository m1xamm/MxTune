package mxtune.app.theme

const val MinGradientStops = 2
const val MaxGradientStops = 10

enum class CustomAnimationType(val storageKey: String) {
    HueRotation("hue"),
    SaturationPulse("saturation"),
    GradientShift("gradient"),
}

enum class GradientArea(val storageKey: String) {
    Background("background"),
    Surfaces("surfaces"),
    Accents("accents"),
}

data class GradientStop(
    val position: Float,
    val colorArgb: Int,
)

fun defaultGradientStops(): List<GradientStop> = defaultGradientStopsFor(dark = false)

fun defaultGradientStopsFor(dark: Boolean): List<GradientStop> =
    if (dark) {
        listOf(
            GradientStop(0f, 0xFF2E1F5E.toInt()),
            GradientStop(1f, 0xFF5E2A67.toInt()),
        )
    } else {
        listOf(
            GradientStop(0f, 0xFFEADDFF.toInt()),
            GradientStop(1f, 0xFFFFD8E4.toInt()),
        )
    }

data class CustomGradient(
    val areas: Set<GradientArea> = emptySet(),
    val stops: List<GradientStop> = defaultGradientStops(),
    val angle: Float = 90f,
    val strength: Float = 0.55f,
)

data class CustomAnimation(
    val enabled: Boolean = false,
    val type: CustomAnimationType = CustomAnimationType.HueRotation,
    val speed: Float = 1f,
    val range: Float = 1f,
)

data class CustomTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val primaryHue: Float = 272f,
    val primaryChroma: Float = 68f,
    val secondaryHue: Float = 272f,
    val secondaryChroma: Float = 33f,
    val tertiaryHue: Float = 332f,
    val tertiaryChroma: Float = 50f,
    val neutralHue: Float = 272f,
    val neutralChroma: Float = 10f,
    val surfaceTone: Float = 0.5f,
    val contrast: Float = 0f,
    val gradient: CustomGradient = CustomGradient(),
    val animation: CustomAnimation = CustomAnimation(),
)

internal fun normalizeCustomTheme(theme: CustomTheme): CustomTheme {
    val stops =
        theme.gradient.stops
            .mapIndexed { index, stop ->
                GradientStop(
                    position = stop.position.coerceIn(0f, 1f),
                    colorArgb = stop.colorArgb,
                )
            }
            .sortedBy { it.position }
            .let { list ->
                when {
                    list.size < MinGradientStops -> defaultGradientStops()
                    list.size > MaxGradientStops -> list.take(MaxGradientStops)
                    else -> list
                }
            }
    return theme.copy(
        name = theme.name.trim().take(40).ifBlank { theme.name.trim().ifBlank { "Моя тема" } },
        primaryHue = wrapHueFloat(theme.primaryHue),
        primaryChroma = theme.primaryChroma.coerceIn(0f, 100f),
        secondaryHue = wrapHueFloat(theme.secondaryHue),
        secondaryChroma = theme.secondaryChroma.coerceIn(0f, 100f),
        tertiaryHue = wrapHueFloat(theme.tertiaryHue),
        tertiaryChroma = theme.tertiaryChroma.coerceIn(0f, 100f),
        neutralHue = wrapHueFloat(theme.neutralHue),
        neutralChroma = theme.neutralChroma.coerceIn(0f, 40f),
        surfaceTone = theme.surfaceTone.coerceIn(0f, 1f),
        contrast = theme.contrast.coerceIn(0f, 1f),
        gradient =
            theme.gradient.copy(
                stops = stops,
                angle = wrapHueFloat(theme.gradient.angle),
                strength = theme.gradient.strength.coerceIn(0f, 1f),
            ),
        animation =
            theme.animation.copy(
                speed = theme.animation.speed.coerceIn(0.5f, 2f),
                range = theme.animation.range.coerceIn(0f, 1f),
            ),
    )
}

private fun wrapHueFloat(hue: Float): Float {
    val wrapped = (hue % 360f + 360f) % 360f
    return wrapped
}
