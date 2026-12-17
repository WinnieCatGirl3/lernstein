package com.example.data

/**
 * Internal level codes for generated language courses, in ascending order.
 *
 * The first steps use CEFR codes (A0..C2) so the AI keeps generating
 * difficulty-appropriate content. Progression never stops: steps beyond the
 * table use synthetic codes "S8", "S9", ... that map back to C2 for the AI.
 *
 * Display uses friendly localized step labels ("Schritt 1 · Erste Schritte"),
 * see com.example.ui.courseLevelLabel - codes stay internal.
 */
object CefrLevels {
    /** Internal codes for steps 1..7, in ascending order. */
    val BASE = listOf("A0", "A1", "A2", "B1", "B2", "C1", "C2")

    /** Codes offered for manual course creation (the first ten steps). */
    fun manualChoices(): List<String> = (1..10).map { codeForStep(it) }

    /** Internal code for the given 1-based step; steps beyond [BASE] use S8, S9, ... */
    fun codeForStep(step: Int): String = when {
        step < 1 -> ""
        step <= BASE.size -> BASE[step - 1]
        else -> "S$step"
    }

    /** 1-based step number for an internal code, or 0 if blank/unknown. */
    fun stepOf(code: String): Int {
        val trimmed = code.trim().uppercase()
        BASE.indexOf(trimmed).let { if (it >= 0) return it + 1 }
        if (trimmed.startsWith("S")) {
            return trimmed.removePrefix("S").toIntOrNull()?.takeIf { it > BASE.size } ?: 0
        }
        return 0
    }

    /** The next step's code - endless progression; null for blank/unknown levels. */
    fun next(level: String): String? {
        val step = stepOf(level)
        return if (step > 0) codeForStep(step + 1) else null
    }

    /** CEFR level handed to the AI; steps beyond C2 are generated as C2. */
    fun aiLevel(code: String): String {
        val step = stepOf(code)
        return when {
            step <= 0 -> "A0"
            step <= BASE.size -> BASE[step - 1]
            else -> "C2"
        }
    }
}

/**
 * First fully completed language course (every brick mastered) whose next CEFR
 * level does not exist yet for the same target language - i.e. the deck that
 * should trigger an automatic level-up.
 *
 * Decks listed in [dismissedDeckIds] are ignored so a dismissed celebration
 * banner does not immediately reappear for the same course.
 */
fun findLevelUpCandidate(
    decks: List<DeckWithBricks>,
    dismissedDeckIds: Set<Long>
): Pair<StudyDeckEntity, String>? = decks.firstNotNullOfOrNull { deckWithBricks ->
    val deck = deckWithBricks.deck
    if (deck.deckKind != "LANGUAGE") return@firstNotNullOfOrNull null
    if (deck.targetLanguage.isBlank() || deck.languageLevel.isBlank()) {
        return@firstNotNullOfOrNull null
    }
    if (deck.id in dismissedDeckIds) return@firstNotNullOfOrNull null
    if (deckWithBricks.bricks.isEmpty()) return@firstNotNullOfOrNull null
    if (!deckWithBricks.bricks.all { it.status == BrickStatus.MASTERED }) {
        return@firstNotNullOfOrNull null
    }
    val nextLevel = CefrLevels.next(deck.languageLevel) ?: return@firstNotNullOfOrNull null
    val nextLevelExists = decks.any { other ->
        other.deck.deckKind == "LANGUAGE" &&
            other.deck.targetLanguage.equals(deck.targetLanguage, ignoreCase = true) &&
            other.deck.languageLevel.trim().equals(nextLevel, ignoreCase = true)
    }
    if (nextLevelExists) null else deck to nextLevel
}
