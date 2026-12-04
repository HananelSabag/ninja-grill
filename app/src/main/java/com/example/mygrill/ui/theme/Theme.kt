package com.example.mygrill.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.mygrill.R
import com.example.mygrill.data.ThemeMode

/** What the grill is doing, as weather. */
enum class SkyMood { DAY, DAWN, WARM, DONE, OFF }

/**
 * Colour roles. The page is one continuous sky whose four stops follow the grill ([SkyMood]); every
 * surface on it is glass ([glass]) and the only dark things are the grill and its display ([lcd]).
 * Azure selects and informs, orange is heat (and the button that makes it), red only stops, green
 * is only "done". Light is the default (read beside a grill in daylight).
 */
@Immutable
data class GrillColors(
    val dark: Boolean,
    private val day: List<Color>,
    private val dawn: List<Color>,
    private val warm: List<Color>,
    private val done: List<Color>,
    private val off: List<Color>,
    private val sunDay: Color,
    private val sunWarm: Color,
    /** Cards and tiles on the sky: see-through, with a lit edge. */
    val glass: Color,
    /** A quieter glass, for what only informs. */
    val glassSoft: Color,
    val glassEdge: Color,
    /** The display: its glass, its digits, the ones that are off duty, and the selected field's mark. */
    val lcd: Color,
    val lcdHi: Color,
    val lcdInk: Color,
    val lcdDim: Color,
    val lcdAccent: Color,
    val lcdHeat: Color,
    /** Controls are raised: a gentle top-to-bottom tone, a lit top edge, a tinted shadow. */
    val controlTop: Color,
    val controlBottom: Color,
    val controlEdge: Color,
    val controlShadow: Color,
    /** The lighter top of a selected (primary) control's gradient. */
    val primaryHi: Color,
    /** The button that lights the grill. */
    val igniteTop: Color,
    val igniteBottom: Color,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val heat: Color,
    val heatFill: Color,
    val heatContainer: Color,
    val onHeatContainer: Color,
    val ok: Color,
    val okContainer: Color,
    val onOkContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val ble: Color,
    val cloud: Color,
    val track: Color,
    /** The curve's lines: the grill, then up to four probes. */
    val lineGrill: Color,
    val lineA: Color,
    val lineB: Color,
) {
    fun sky(m: SkyMood): List<Color> = when (m) {
        SkyMood.DAY -> day
        SkyMood.DAWN -> dawn
        SkyMood.WARM -> warm
        SkyMood.DONE -> done
        SkyMood.OFF -> off
    }

    fun sun(m: SkyMood): Color = when (m) {
        SkyMood.WARM, SkyMood.DAWN -> sunWarm
        SkyMood.OFF -> sunDay.copy(alpha = sunDay.alpha * 0.45f)
        else -> sunDay
    }
}

val LightGrill = GrillColors(
    dark = false,
    day = listOf(Color(0xFF63B4F6), Color(0xFF82C6FA), Color(0xFF9AD3FC), Color(0xFFACDCFD)),
    dawn = listOf(Color(0xFF76B4EE), Color(0xFFA9C9EC), Color(0xFFE3CFD4), Color(0xFFFFD2AE)),
    warm = listOf(Color(0xFF86B8F0), Color(0xFFCFC9E2), Color(0xFFFFD2AA), Color(0xFFFFB97C)),
    done = listOf(Color(0xFF6FC3EE), Color(0xFF8FD9E2), Color(0xFFA5E8D2), Color(0xFFB9F0D3)),
    off = listOf(Color(0xFFA5B7C8), Color(0xFFB4C4D3), Color(0xFFC1CFDC), Color(0xFFCBD7E2)),
    sunDay = Color(0x8CFFFFFF),
    sunWarm = Color(0xB3FFF0D6),
    glass = Color(0xC7FFFFFF),
    glassSoft = Color(0x73FFFFFF),
    glassEdge = Color(0xD9FFFFFF),
    lcd = Color(0xFF0E141B),
    lcdHi = Color(0xFF1C2733),
    lcdInk = Color(0xFFEAF4FF),
    lcdDim = Color(0xFF90A6BC),
    lcdAccent = Color(0xFF6CC6FF),
    lcdHeat = Color(0xFFFFAE66),
    controlTop = Color(0xFFFFFFFF),
    controlBottom = Color(0xFFEAF4FD),
    controlEdge = Color(0xF2FFFFFF),
    controlShadow = Color(0xFF1B4F86),
    primaryHi = Color(0xFF4AA6F2),
    igniteTop = Color(0xFFFF8A3D),
    igniteBottom = Color(0xFFDD4B0C),
    bg = Color(0xFF8ECBFB),
    surface = Color(0xFFF7FBFF),
    surfaceAlt = Color(0xFFE7F2FC),
    surfaceStrong = Color(0xFFD3E6F6),
    text = Color(0xFF0A2540),
    textSecondary = Color(0xFF2F4D6B),
    textMuted = Color(0xFF4F6C88),
    primary = Color(0xFF1668BD),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5EAFF),
    onPrimaryContainer = Color(0xFF0B3D6E),
    heat = Color(0xFFC2420A),
    heatFill = Color(0xFFFF7A2B),
    heatContainer = Color(0xFFFFEBDB),
    onHeatContainer = Color(0xFF86300C),
    ok = Color(0xFF08794A),
    okContainer = Color(0xFFDCF7EA),
    onOkContainer = Color(0xFF0B4D30),
    danger = Color(0xFFD92D20),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFFFE4E1),
    onDangerContainer = Color(0xFF7A1F17),
    ble = Color(0xFF1F6FEB),
    cloud = Color(0xFF6D3FD6),
    track = Color(0x2E0A2540),
    lineGrill = Color(0xFFE2601A),
    lineA = Color(0xFF0A2540),
    lineB = Color(0xFF2E86DE),
)

val DarkGrill = GrillColors(
    dark = true,
    day = listOf(Color(0xFF12335C), Color(0xFF0E2848), Color(0xFF0B2039), Color(0xFF091A30)),
    dawn = listOf(Color(0xFF17325A), Color(0xFF2A2D50), Color(0xFF43303F), Color(0xFF4A2C26)),
    warm = listOf(Color(0xFF1E2C50), Color(0xFF3B2A42), Color(0xFF562E28), Color(0xFF4A2115)),
    done = listOf(Color(0xFF0F3450), Color(0xFF0E3B47), Color(0xFF0E3D3A), Color(0xFF0B3230)),
    off = listOf(Color(0xFF1B222B), Color(0xFF171D25), Color(0xFF13181F), Color(0xFF10141A)),
    sunDay = Color(0x3D6FB4F5),
    sunWarm = Color(0x66FF9A4D),
    glass = Color(0x1FCFE6FF),
    glassSoft = Color(0x12CFE6FF),
    glassEdge = Color(0x26FFFFFF),
    lcd = Color(0xFF05090E),
    lcdHi = Color(0xFF121B25),
    lcdInk = Color(0xFFEAF4FF),
    lcdDim = Color(0xFF8399AF),
    lcdAccent = Color(0xFF6CC6FF),
    lcdHeat = Color(0xFFFFAE66),
    controlTop = Color(0xFF28435F),
    controlBottom = Color(0xFF1D3450),
    controlEdge = Color(0x24FFFFFF),
    controlShadow = Color(0xFF000000),
    primaryHi = Color(0xFFA9D8FF),
    igniteTop = Color(0xFFFF8A3D),
    igniteBottom = Color(0xFFD9480B),
    bg = Color(0xFF0B1D33),
    surface = Color(0xFF10233A),
    surfaceAlt = Color(0xFF182F4A),
    surfaceStrong = Color(0xFF223D5C),
    text = Color(0xFFF0F6FC),
    textSecondary = Color(0xFFB9CCE0),
    textMuted = Color(0xFF93AAC2),
    primary = Color(0xFF7CC2FF),
    onPrimary = Color(0xFF062441),
    primaryContainer = Color(0xFF173B5E),
    onPrimaryContainer = Color(0xFFD8ECFF),
    heat = Color(0xFFFFB27A),
    heatFill = Color(0xFFFF8F4D),
    heatContainer = Color(0xFF4A2512),
    onHeatContainer = Color(0xFFFFD9BF),
    ok = Color(0xFF5BE49B),
    okContainer = Color(0xFF113A26),
    onOkContainer = Color(0xFFC0F5D8),
    danger = Color(0xFFFF5A52),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFF4C1614),
    onDangerContainer = Color(0xFFFFCDC9),
    ble = Color(0xFF8EBBFF),
    cloud = Color(0xFFC3AEFF),
    track = Color(0x33CFE6FF),
    lineGrill = Color(0xFFFF9A57),
    lineA = Color(0xFFF0F6FC),
    lineB = Color(0xFF6CC6FF),
)

val LocalGrillColors = staticCompositionLocalOf { LightGrill }

/** Shorthand for the current colours inside composables. */
val G: GrillColors
    @Composable @ReadOnlyComposable get() = LocalGrillColors.current

/** Tabular figures: temperatures and countdowns that change don't make the text jump. */
val Numeric = TextStyle(fontFeatureSettings = "tnum")

/** Rubik (OFL, licenses/Rubik-OFL.txt): one variable file, Hebrew and Latin drawn together. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Rubik = FontFamily(
    listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
        Font(R.font.rubik, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** The lead number of a cook: the largest on screen. */
val LiveNumeral = TextStyle(fontFamily = Rubik, fontSize = 58.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum")

private val AppTypography = Typography().run {
    fun TextStyle.r(w: FontWeight? = null) = copy(fontFamily = Rubik, fontWeight = w ?: fontWeight, letterSpacing = 0.sp)
    copy(
        displayLarge = displayLarge.r(), displayMedium = displayMedium.r(FontWeight.SemiBold), displaySmall = displaySmall.r(),
        headlineLarge = headlineLarge.r(FontWeight.SemiBold), headlineMedium = headlineMedium.r(FontWeight.SemiBold), headlineSmall = headlineSmall.r(FontWeight.SemiBold),
        titleLarge = titleLarge.r(FontWeight.SemiBold), titleMedium = titleMedium.r(FontWeight.Medium), titleSmall = titleSmall.r(FontWeight.Medium),
        bodyLarge = bodyLarge.r(), bodyMedium = bodyMedium.r(), bodySmall = bodySmall.r(),
        labelLarge = labelLarge.r(FontWeight.Medium), labelMedium = labelMedium.r(FontWeight.Medium), labelSmall = labelSmall.r(FontWeight.Medium),
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun MyGrillTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkGrill else LightGrill
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
            secondaryContainer = c.primaryContainer, onSecondaryContainer = c.onPrimaryContainer,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surfaceAlt,
            surfaceContainerHigh = c.surfaceAlt, surfaceContainerHighest = c.surfaceStrong,
            outline = c.textMuted, outlineVariant = c.surfaceStrong, error = c.danger, onError = c.onDanger,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
            secondaryContainer = c.primaryContainer, onSecondaryContainer = c.onPrimaryContainer,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surfaceAlt,
            surfaceContainerHigh = c.surfaceAlt, surfaceContainerHighest = c.surfaceStrong,
            outline = c.textMuted, outlineVariant = c.surfaceStrong, error = c.danger, onError = c.onDanger,
        )
    }
    CompositionLocalProvider(LocalGrillColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
