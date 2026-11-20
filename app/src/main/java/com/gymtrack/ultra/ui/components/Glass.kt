package com.gymtrack.ultra.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.gymtrack.ultra.ui.theme.GtColors

/*
 * „Szkło z charakterem” — Liquid Glass w wersji GymTracka: grafitowe szkło z połyskiem od góry
 * i świetlną krawędzią (jaśniejszą u góry z lewej), a limonka zostaje kolorem akcji i postępu.
 *
 * Wydajność ponad efekt: karty NIE rozmywają tła (w Compose każde rozmycie tła to osobny przebieg
 * renderowania). Za kartami jest tylko statyczna poświata, więc półprzezroczyste wypełnienie wygląda tak samo.
 * Prawdziwe rozmycie (Haze, Android 12+) ma tylko pływający dock, pod którym przewija się treść.
 */

/** Wypełnienie szkła: połysk od góry + przydymiona baza. [tint] = zabarwienie (np. kolor rangi). */
fun glassFill(tint: Color? = null, strong: Boolean = false): Brush {
    val base = when {
        tint != null -> lerp(GtColors.GlassBase, tint, 0.16f).copy(alpha = if (strong) 0.9f else 0.78f)
        strong -> GtColors.GlassBaseStrong
        else -> GtColors.GlassBase
    }
    return Brush.verticalGradient(
        0f to lerp(base, Color.White, 0.13f).copy(alpha = base.alpha),
        0.5f to lerp(base, Color.White, 0.03f).copy(alpha = base.alpha),
        1f to base,
    )
}

/** Świetlna krawędź: jasna u góry z lewej, gaśnie do środka i lekko wraca na dole z prawej. */
fun glassRim(accent: Color? = null): Brush {
    val hi = accent?.copy(alpha = 0.75f) ?: GtColors.GlassRimHi
    val lo = accent?.copy(alpha = 0.28f) ?: GtColors.GlassRimLo
    return Brush.linearGradient(
        0f to hi,
        0.35f to lo,
        0.7f to lo.copy(alpha = lo.alpha * 0.6f),
        1f to hi.copy(alpha = hi.alpha * 0.45f),
        start = Offset.Zero,
        end = Offset.Infinite,
    )
}

/**
 * Powierzchnia szkła dla dowolnego elementu. Użyj po `clip(shape)` (lub zamiast `background`+`border`).
 * [accent] = obrys w kolorze (lime dla akcji dnia, kolor rangi).
 */
fun Modifier.glassSurface(
    shape: Shape,
    tint: Color? = null,
    accent: Color? = null,
    strong: Boolean = false,
): Modifier = this
    .background(glassFill(tint, strong), shape)
    .border(1.dp, glassRim(accent), shape)

/**
 * Tło całej aplikacji: prawie czarny grafit z dwiema miękkimi poświatami (limonka u góry, ogień na dole),
 * żeby szkło miało co przepuszczać. Statyczne — rysowane raz, bez animacji.
 */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(GtColors.Background)
        val w = size.width
        val h = size.height
        drawRect(
            Brush.radialGradient(
                colors = listOf(GtColors.Lime.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(w * 0.12f, h * 0.06f),
                radius = maxOf(w, h) * 0.55f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(GtColors.Fire.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(w * 0.95f, h * 0.78f),
                radius = maxOf(w, h) * 0.5f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(GtColors.Shield.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(w * 0.2f, h * 0.95f),
                radius = maxOf(w, h) * 0.4f,
            ),
        )
    }
}
