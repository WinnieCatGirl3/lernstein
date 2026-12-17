package com.example.data

/**
 * CEFR levels offered for generated language courses, in ascending order.
 * Shared by the course creation sheet and the automatic level progression.
 */
object CefrLevels {
    val ALL = listOf("A0", "A1", "A2", "B1", "B2", "C1")

    /** The level above [level], or null for the highest or an unknown level. */
    fun next(level: String): String? {
        val index = ALL.indexOf(level.trim().uppercase())
        return if (index >= 0 && index < ALL.lastIndex) ALL[index + 1] else null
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
