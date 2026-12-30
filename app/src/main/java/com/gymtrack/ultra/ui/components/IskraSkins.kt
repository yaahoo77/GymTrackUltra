package com.gymtrack.ultra.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.gymtrack.ultra.domain.progression.IskraSkin

/** Kolory płomienia: zewnętrzny (góra → dół), środkowy (góra → dół) i jasne wnętrze z buzią. */
data class FlameColors(
    val outerTop: Color,
    val outerBottom: Color,
    val middleTop: Color,
    val middleBottom: Color,
    val inner: Color,
)

/** Wygląd Iskry wybrany przez użytkownika; ustawia go GymTrackRoot. */
val LocalIskraSkin = staticCompositionLocalOf { IskraSkin.CLASSIC }

fun IskraSkin.flameColors(): FlameColors = when (this) {
    IskraSkin.CLASSIC -> FlameColors(Color(0xFFFFB13B), Color(0xFFFF5A1F), Color(0xFFFFD452), Color(0xFFFF9A2E), Color(0xFFFFF2B0))
    IskraSkin.LIME -> FlameColors(Color(0xFFD9FF8A), Color(0xFF6FBF1E), Color(0xFFECFFB8), Color(0xFFB6FF4D), Color(0xFFFBFFE6))
    IskraSkin.ICE -> FlameColors(Color(0xFFA8E6FF), Color(0xFF2F8FE0), Color(0xFFD3F3FF), Color(0xFF7CC8FF), Color(0xFFF4FCFF))
    IskraSkin.PINK -> FlameColors(Color(0xFFFF9EC4), Color(0xFFD9296F), Color(0xFFFFC7DD), Color(0xFFFF78AC), Color(0xFFFFEEF5))
    IskraSkin.COPPER -> FlameColors(Color(0xFFE9A37A), Color(0xFF8C4A28), Color(0xFFF7C8A8), Color(0xFFCB7F4E), Color(0xFFFFEBDD))
    IskraSkin.SEA -> FlameColors(Color(0xFF7DF0DF), Color(0xFF148A7E), Color(0xFFBFFBF2), Color(0xFF4FD1C5), Color(0xFFEBFFFC))
    IskraSkin.VIOLET -> FlameColors(Color(0xFFD5A6FF), Color(0xFF7A2BD0), Color(0xFFE9CFFF), Color(0xFFB57BFF), Color(0xFFF8EFFF))
    IskraSkin.SILVER -> FlameColors(Color(0xFFF0F4F8), Color(0xFF7E8894), Color(0xFFFFFFFF), Color(0xFFBFC8D2), Color(0xFFFFFFFF))
    IskraSkin.GOLD -> FlameColors(Color(0xFFFFE9A3), Color(0xFFB97A12), Color(0xFFFFF4C9), Color(0xFFF2C55C), Color(0xFFFFFBEA))
    IskraSkin.COSMIC -> FlameColors(Color(0xFFFF8AD8), Color(0xFF3A2BC8), Color(0xFF8FE9FF), Color(0xFFB45CFF), Color(0xFFF3ECFF))
}
