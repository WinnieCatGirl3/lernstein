package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CefrLevelsTest {

    private fun deck(
        id: Long,
        level: String,
        targetLanguage: String = "en",
        deckKind: String = "LANGUAGE",
        allMastered: Boolean = true
    ) = DeckWithBricks(
        deck = StudyDeckEntity(
            id = id,
            title = "Course $level",
            subject = "Languages",
            deckKind = deckKind,
            targetLanguage = targetLanguage,
            languageLevel = level
        ),
        bricks = listOf(
            LearningBrickEntity(
                id = id * 100,
                deckId = id,
                title = "Brick",
                learningGoal = "Goal",
                difficulty = 1,
                orderIndex = 0,
                status = if (allMastered) BrickStatus.MASTERED else BrickStatus.IN_PROGRESS
            )
        )
    )

    @Test
    fun nextFollowsCefrOrder() {
        assertEquals("A1", CefrLevels.next("A0"))
        assertEquals("A2", CefrLevels.next("a1"))
        assertEquals("B1", CefrLevels.next("A2"))
        assertEquals("C1", CefrLevels.next("B2"))
        assertEquals("C2", CefrLevels.next("C1"))
    }

    @Test
    fun progressionContinuesBeyondCefr() {
        assertEquals("S8", CefrLevels.next("C2"))
        assertEquals("S9", CefrLevels.next("S8"))
        assertEquals(8, CefrLevels.stepOf("S8"))
        assertEquals("S10", CefrLevels.codeForStep(10))
    }

    @Test
    fun aiLevelClampsSyntheticStepsToC2() {
        assertEquals("A0", CefrLevels.aiLevel("A0"))
        assertEquals("C2", CefrLevels.aiLevel("C2"))
        assertEquals("C2", CefrLevels.aiLevel("S8"))
        assertEquals("A0", CefrLevels.aiLevel(""))
    }

    @Test
    fun nextRejectsBlankAndUnknownLevels() {
        assertNull(CefrLevels.next(""))
        assertNull(CefrLevels.next("X9"))
    }

    @Test
    fun completedCourseWithoutNextLevelIsTheCandidate() {
        val candidate = findLevelUpCandidate(listOf(deck(id = 1, level = "A0")), emptySet())
        assertEquals("A0", candidate?.first?.languageLevel)
        assertEquals("A1", candidate?.second)
    }

    @Test
    fun existingNextLevelSuppressesCandidate() {
        // A0 is finished but A1 already exists -> no auto-upgrade for A0.
        val decks = listOf(deck(id = 1, level = "A0"), deck(id = 2, level = "A1", allMastered = false))
        assertNull(findLevelUpCandidate(decks, emptySet()))
    }

    @Test
    fun candidateAdvancesToTheHighestCompletedFrontier() {
        // A0 done (A1 exists) and A1 done (A2 missing) -> A1 must advance to A2.
        val decks = listOf(
            deck(id = 1, level = "A0"),
            deck(id = 2, level = "A1")
        )
        val candidate = findLevelUpCandidate(decks, emptySet())
        assertEquals("A1", candidate?.first?.languageLevel)
        assertEquals("A2", candidate?.second)
    }

    @Test
    fun incompleteCourseIsNoCandidate() {
        val decks = listOf(deck(id = 1, level = "A0", allMastered = false))
        assertNull(findLevelUpCandidate(decks, emptySet()))
    }

    @Test
    fun standardDeckAndBlankLevelAreIgnored() {
        assertNull(
            findLevelUpCandidate(listOf(deck(id = 1, level = "A0", deckKind = "STANDARD")), emptySet())
        )
        assertNull(findLevelUpCandidate(listOf(deck(id = 1, level = "")), emptySet()))
    }

    @Test
    fun dismissedCourseIsSkipped() {
        val decks = listOf(deck(id = 1, level = "A0"))
        assertNull(findLevelUpCandidate(decks, setOf(1L)))
    }

    @Test
    fun completedHighestCefrCourseAdvancesToC2() {
        val candidate = findLevelUpCandidate(listOf(deck(id = 1, level = "C1")), emptySet())
        assertEquals("C1", candidate?.first?.languageLevel)
        assertEquals("C2", candidate?.second)
    }
}
