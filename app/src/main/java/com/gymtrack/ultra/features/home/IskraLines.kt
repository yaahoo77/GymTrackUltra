package com.gymtrack.ultra.features.home

import com.gymtrack.ultra.core.format.Formatters
import com.gymtrack.ultra.ui.components.IskraMood

data class IskraLine(val text: String, val mood: IskraMood)

/**
 * Co mówi Iskra na ekranie Start. Najpierw zdanie dopasowane do dnia, potem — po dotknięciu — wskazówki.
 * Ton: wspierający, bez presji, bez straszenia utratą serii (zgodnie z zasadą "brak kar za odpoczynek").
 */
internal object IskraLines {

    val tips: List<String> = listOf(
        "Dotknij miniaturki ćwiczenia, a pokażę Ci cały ruch.",
        "Tempo: w dół powoli, w górę pewnie.",
        "Ostatnie powtórzenia mają być ciężkie, ale czyste.",
        "Ciężko dziś idzie? Dotknij „Lżej −10%” przy ćwiczeniu.",
        "Dni wolne nie gaszą serii. Wystarczą 2 treningi w tygodniu.",
        "Weź butelkę wody, zanim zaczniesz pierwszą serię.",
        "Coś boli? Przerwij. Nie trenujemy przez ból.",
        "Rekord ciężaru zaliczę, jeśli zrobisz co najmniej dolną granicę powtórzeń.",
        "Białko łatwiej rozłożyć na 3–4 posiłki, na przykład jajka rano i twaróg wieczorem.",
    )

    fun headline(state: HomeUiState): IskraLine {
        val active = state.activeSession
        val today = state.today
        val streak = state.streak
        return when {
            active != null -> IskraLine("${active.title} w toku · ${active.done}/${active.planned} serii. Wracamy?", IskraMood.FOCUS)
            streak.shieldUsedLastWeek -> IskraLine("Zeszły tydzień był słabszy, ale tarcza uratowała serię.", IskraMood.CHEER)
            today == null -> IskraLine("Nie widzę planu. Uruchom aplikację jeszcze raz.", IskraMood.HAPPY)
            today.isToday && today.doneToday -> IskraLine("Zrobione. Resztę dnia masz na odpoczynek.", IskraMood.CHEER)
            today.isToday && streak.isLit -> IskraLine(
                "Dziś ${today.title}, a w serii masz już ${Formatters.countLabel(streak.current, "trening", "treningi", "treningów")}.",
                IskraMood.HAPPY,
            )
            today.isToday -> IskraLine("Dziś ${today.title}. Zaczynamy od rozgrzewki?", IskraMood.HAPPY)
            else -> IskraLine("Dziś wolne. Wracamy ${today.whenText.lowercase()}.", IskraMood.SLEEPY)
        }
    }

    /** Linia numer [index]: 0 = zdanie dnia, potem wskazówki w kółko. */
    fun lineAt(state: HomeUiState, index: Int): IskraLine {
        val head = headline(state)
        if (index <= 0) return head
        val tip = tips[(index - 1) % tips.size]
        val mood = if (head.mood == IskraMood.SLEEPY) IskraMood.HAPPY else head.mood
        return IskraLine(tip, mood)
    }
}
