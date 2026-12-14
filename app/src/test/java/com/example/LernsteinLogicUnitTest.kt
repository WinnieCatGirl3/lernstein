package com.example

import com.example.ai.QuizQuestion
import com.example.auth.KeycloakClaimsExtractor
import com.example.data.BrickStatus
import com.example.data.StudentBrickState
import com.example.data.TeacherBrickReview
import com.example.data.resolveStudentBrickState
import com.example.data.sanitizeCloudKey
import com.example.ui.components.shuffled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertFalse(claims.hasAdminRole)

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
        assertFalse(teacherClaims.hasAdminRole)
        assertNotEquals("teacher", teacherClaims.gradeLevel)

        val adminClaims = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "name" to "System Admin",
                "realm_access" to mapOf("roles" to listOf("lernstein-admin"))
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )

        assertEquals("System Admin", adminClaims.profileName)
        assertTrue(adminClaims.hasAdminRole)
        assertFalse(adminClaims.hasTeacherRole)
    }

    @Test
    fun resolveStudentBrickState_matchesSanitizedAndUnsanitizedKeys() {
        val sanitizedKey = sanitizeCloudKey("deck:1/brick.alpha")
        assertEquals("deck_1_brick_alpha", sanitizedKey)

        val confirmedState = StudentBrickState(
            brickKey = sanitizedKey,
            deckCloudId = "deck_cloud_1",
            status = BrickStatus.MASTERED,
            teacherReview = TeacherBrickReview.CONFIRMED,
            teacherFeedback = "Sauber gelöst",
            updatedAt = 12345L
        )
        val states = mapOf(sanitizedKey to confirmedState)

        val exact = resolveStudentBrickState(states, sanitizedKey, "deck_cloud_1")
        assertNotNull(exact)
        assertEquals(TeacherBrickReview.CONFIRMED, exact?.teacherReview)

        val viaUnsanitized = resolveStudentBrickState(states, "deck:1/brick.alpha", "deck_cloud_1")
        assertNotNull(viaUnsanitized)
        assertEquals("Sauber gelöst", viaUnsanitized?.teacherFeedback)

        val missing = resolveStudentBrickState(states, "non_existent_brick", "deck_cloud_1")
        assertNull(missing)
    }
}

