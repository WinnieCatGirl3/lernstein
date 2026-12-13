package com.example

import com.example.ai.QuizQuestion
import com.example.auth.KeycloakClaimsExtractor
import com.example.data.BrickStatus
import com.example.ui.components.shuffled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LernsteinLogicUnitTest {

    @Test
    fun studentStatusCycle_neverMarksMasteredWithoutQuiz() {
        assertEquals(BrickStatus.IN_PROGRESS, BrickStatus.NOT_LEARNED.nextStudentSafe())
        assertEquals(BrickStatus.NOT_LEARNED, BrickStatus.IN_PROGRESS.nextStudentSafe())
        assertEquals(BrickStatus.IN_PROGRESS, BrickStatus.MASTERED.nextStudentSafe())
    }

    @Test
    fun quizShuffle_preservesCorrectOptionAndVariesOrder() {
        val question = QuizQuestion(
            question = "Was ist 2 + 2?",
            options = listOf("3", "4", "5", "6"),
            correctIndex = 1,
            feedback = "2 + 2 ergibt 4."
        )

        val orders = (1L..10L).map { seed ->
            val shuffled = question.shuffled(Random(seed))
            assertEquals(4, shuffled.options.size)
            assertEquals("4", shuffled.options[shuffled.correctIndex])
            assertEquals(question.options.toSet(), shuffled.options.toSet())
            shuffled.options
        }.toSet()

        assertTrue("Expected shuffled option orders to vary across seeds", orders.size > 1)
    }

    @Test
    fun keycloakClaimsExtractor_readsNameGradeAndRoleFromProfileMap() {
        val profileMap: Map<String, Any?> = mapOf(
            "name" to "Max Mustermann",
            "klasse" to "10b",
            "realm_access" to mapOf("roles" to listOf("student"))
        )

        val claims = KeycloakClaimsExtractor.extract(
            profileMap = profileMap,
            idTokenJwt = null,
            fallbackDisplayName = null
        )

        assertEquals("Max Mustermann", claims.profileName)
        assertEquals("10b", claims.gradeLevel)
        assertFalse(claims.hasTeacherRole)

        val teacherClaims = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "given_name" to "Erika",
                "family_name" to "Muster",
                "groups" to listOf("/teacher", "/Klassen/BG24"),
                "realm_access" to mapOf("roles" to listOf("teacher"))
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )

        assertEquals("Erika Muster", teacherClaims.profileName)
        assertEquals("BG24", teacherClaims.gradeLevel)
        assertTrue(teacherClaims.hasTeacherRole)
        assertNotEquals("teacher", teacherClaims.gradeLevel)
    }
}
