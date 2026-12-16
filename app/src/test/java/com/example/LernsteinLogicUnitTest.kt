package com.example

import com.example.ai.BrickHelpContent
import com.example.ai.BrickQuizSet
import com.example.ai.LernsteinAiService
import com.example.ai.QuizQuestion
import com.example.ai.QuizQuestionType
import com.example.auth.KeycloakClaimsExtractor
import com.example.data.BrickStatus
import com.example.data.DeckTranslationCache
import com.example.data.DeckWithBricks
import com.example.data.FirestoreClassStudentProgress
import com.example.data.LearningBrickEntity
import com.example.data.MainNavTab
import com.example.data.StudentBrickState
import com.example.data.StudyDeckEntity
import com.example.data.TeacherBrickReview
import com.example.data.TranslatedBrickOverlay
import com.example.data.TranslatedDeckOverlay
import com.example.data.UploadMaterialKind
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.example.data.extractStudentBrickStates
import com.example.data.resolveStudentBrickState
import com.example.data.sanitizeCloudKey
import com.example.ui.components.isSentenceMatch
import com.example.ui.components.isTypedAnswerMatch
import com.example.ui.components.shuffled
import com.example.util.LocaleHelper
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

    @Test
    fun extractStudentBrickStates_ignoresSpoofedBrickStateReviewsAndUsesTeacherReviews() {
        val progress = FirestoreClassStudentProgress(
            studentUid = "alice_123",
            teacherId = "teacher_789",
            studentName = "Alice",
            brickStates = mapOf(
                "brick_1" to mapOf(
                    "brickKey" to "brick_1",
                    "deckCloudId" to "deck_1",
                    "status" to "MASTERED",
                    "teacherReview" to "CONFIRMED",
                    "teacherFeedback" to "Gefälscht",
                    "updatedAt" to 100L
                )
            ),
            teacherReviews = mapOf(
                "brick_1" to mapOf(
                    "brickKey" to "brick_1",
                    "deckCloudId" to "deck_1",
                    "status" to "IN_PROGRESS",
                    "teacherReview" to "REJECTED",
                    "teacherFeedback" to "Bitte nochmal üben",
                    "updatedAt" to 200L
                )
            )
        )

        val states = extractStudentBrickStates(progress)
        val state = states["brick_1"]
        assertNotNull(state)
        assertEquals(TeacherBrickReview.REJECTED, state?.teacherReview)
        assertEquals("Bitte nochmal üben", state?.teacherFeedback)
        assertEquals(BrickStatus.IN_PROGRESS, state?.status)

        val spoofOnlyProgress = FirestoreClassStudentProgress(
            studentUid = "alice_123",
            teacherId = "teacher_789",
            studentName = "Alice",
            brickStates = progress.brickStates,
            teacherReviews = null
        )
        val spoofOnlyState = extractStudentBrickStates(spoofOnlyProgress)["brick_1"]
        assertEquals(TeacherBrickReview.NONE, spoofOnlyState?.teacherReview)
        assertNull(spoofOnlyState?.teacherFeedback)
    }

    @Test
    fun keycloakClaimsExtractor_ignoresNestedSubgroupsAndThirdPartyClients() {
        val untrustedClaims = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "name" to "Student User",
                "groups" to listOf("/projects/admin", "/Klassen/teacher-ag/10a"),
                "resource_access" to mapOf(
                    "other-service" to mapOf("roles" to listOf("admin", "teacher"))
                ),
                "realm_access" to mapOf("roles" to listOf("student"))
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )
        assertFalse(untrustedClaims.hasAdminRole)
        assertFalse(untrustedClaims.hasTeacherRole)

        val lernsteinClientClaims = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "name" to "Lernstein Admin",
                "resource_access" to mapOf(
                    "lernstein-android" to mapOf("roles" to listOf("admin"))
                )
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )
        assertTrue(lernsteinClientClaims.hasAdminRole)
    }

    @Test
    fun deckTranslationCache_signatureAndNeedsTranslationTrackContentAndSourceLanguage() {
        val brick1 = LearningBrickEntity(
            id = 101L,
            deckId = 10L,
            title = "Glykolyse",
            learningGoal = "Ich kann die Glykolyse erklären.",
            difficulty = 1,
            orderIndex = 1
        )
        val brick2 = LearningBrickEntity(
            id = 102L,
            deckId = 10L,
            title = "Citratzyklus",
            learningGoal = "Ich kann den Citratzyklus beschreiben.",
            difficulty = 2,
            orderIndex = 2,
            taskContext = "Aufgabe 2a"
        )
        val deck = StudyDeckEntity(
            id = 10L,
            title = "Zellatmung",
            subject = "Biologie",
            sourceLanguage = "de",
            translationsJson = ""
        )
        val base = DeckWithBricks(deck = deck, bricks = listOf(brick1, brick2))
        val reordered = DeckWithBricks(deck = deck, bricks = listOf(brick2, brick1))

        assertEquals(
            DeckTranslationCache.computeSignature(base),
            DeckTranslationCache.computeSignature(reordered)
        )
        assertNotEquals(
            DeckTranslationCache.computeSignature(base),
            DeckTranslationCache.computeSignature(
                base.copy(deck = deck.copy(title = "Zellatmung & Gärung"))
            )
        )

        assertFalse(DeckTranslationCache.needsTranslation(base, "de"))
        assertTrue(DeckTranslationCache.needsTranslation(base, "en"))
        assertTrue(DeckTranslationCache.needsTranslation(base, "fr"))

        val legacyUntagged = base.copy(deck = deck.copy(sourceLanguage = ""))
        assertTrue(DeckTranslationCache.needsTranslation(legacyUntagged, "de"))
        assertTrue(DeckTranslationCache.needsTranslation(legacyUntagged, "en"))
    }

    @Test
    fun deckTranslationCache_projectForLanguageNormalizesGenericSubjects() {
        val deck = StudyDeckEntity(
            id = 11L,
            title = "Topic",
            subject = "Allgemein",
            sourceLanguage = "de",
            translationsJson = ""
        )
        val base = DeckWithBricks(deck = deck, bricks = emptyList())

        val projectedEn = DeckTranslationCache.projectForLanguage(
            deckWithBricks = base,
            targetLang = "en",
            localizedGeneralSubject = "General"
        )
        assertEquals("General", projectedEn.deck.subject)

        val projectedFr = DeckTranslationCache.projectForLanguage(
            deckWithBricks = base.copy(deck = deck.copy(subject = "General", sourceLanguage = "en")),
            targetLang = "fr",
            localizedGeneralSubject = "Général"
        )
        assertEquals("Général", projectedFr.deck.subject)
    }

    @Test
    fun localeHelper_normalizesLanguagesAndGenericSubjects() {
        assertEquals("de", LocaleHelper.normalizeLanguage("invalid"))
        assertEquals("en", LocaleHelper.normalizeLanguage("en-US"))
        assertEquals("fr", LocaleHelper.normalizeLanguage("FR"))
        assertEquals("es", LocaleHelper.normalizeLanguage("es"))
        assertEquals("General", LocaleHelper.displaySubject("Allgemein", "General"))
        assertEquals("General", LocaleHelper.displaySubject("  ", "General"))
        assertEquals("Mathematics", LocaleHelper.displaySubject("Mathematics", "General"))
    }

    @Test
    fun buildSheetAndAppendPrompts_strictlyFollowRequestedLanguage() {
        val enPrompt = LernsteinAiService.buildSheetAnalysisPrompt(
            pageCount = 2,
            existingSubjects = emptyList(),
            subjectOverride = null,
            materialKind = UploadMaterialKind.WORKSHEET,
            profile = UserProfileConfig(appLanguage = "en")
        )
        assertTrue(enPrompt.contains("English"))
        assertTrue(enPrompt.contains("I can"))
        assertFalse(enPrompt.contains("Ich kann"))
        assertFalse(enPrompt.contains("Lern-Bausteine"))

        val frAppendPrompt = LernsteinAiService.buildAppendWorksheetPrompt(
            pageCount = 1,
            deckTitle = "Photosynthèse",
            subject = "Biologie",
            existingBrickTitles = listOf("Phase claire"),
            materialKind = UploadMaterialKind.MIXED,
            profile = UserProfileConfig(appLanguage = "fr")
        )
        assertTrue(frAppendPrompt.contains("French"))
        assertTrue(frAppendPrompt.contains("Je peux"))
        assertFalse(frAppendPrompt.contains("Ich kann"))
    }

    @Test
    fun languageCoursePrompt_andTargetLocale_behaveCorrectly() {
        assertEquals("es", LocaleHelper.normalizeTargetLanguage("ES-MX"))
        assertEquals("", LocaleHelper.normalizeTargetLanguage("xx"))
        assertEquals(java.util.Locale.JAPANESE, LocaleHelper.ttsLocaleFor("ja"))
        assertEquals(java.util.Locale.ITALIAN, LocaleHelper.ttsLocaleFor("it"))

        val coursePrompt = LernsteinAiService.buildLanguageCoursePrompt(
            targetLanguageCode = "es",
            cefrLevel = "A2",
            topicOrFocus = "Im Café bestellen",
            profile = UserProfileConfig(appLanguage = "de")
        )
        assertTrue(coursePrompt.contains("Spanish"))
        assertTrue(coursePrompt.contains("A2"))
        assertTrue(coursePrompt.contains("Im Café bestellen"))
        assertTrue(coursePrompt.contains("targetPhrase"))

        val bilingualSheetPrompt = LernsteinAiService.buildSheetAnalysisPrompt(
            pageCount = 1,
            existingSubjects = emptyList(),
            subjectOverride = null,
            materialKind = UploadMaterialKind.THEORY_SHEET,
            profile = UserProfileConfig(appLanguage = "de"),
            targetLanguageCode = "fr"
        )
        assertTrue(bilingualSheetPrompt.contains("French"))
        assertTrue(bilingualSheetPrompt.contains("targetPhrase"))
    }

    @Test
    fun languageBrick_entityFlagsAndOverlayPreservation() {
        val standardBrick = LearningBrickEntity(
            id = 1L,
            deckId = 1L,
            title = "Satz des Pythagoras",
            learningGoal = "Ich kann a^2 + b^2 = c^2 anwenden.",
            difficulty = 1,
            orderIndex = 1
        )
        assertFalse(standardBrick.isLanguageBrick)

        val langBrick = LearningBrickEntity(
            id = 2L,
            deckId = 2L,
            title = "Buenos días",
            learningGoal = "Ich kann jemanden höflich am Morgen begrüßen.",
            difficulty = 1,
            orderIndex = 1,
            targetPhrase = "Buenos días",
            nativeTranslation = "Guten Morgen",
            pronunciation = "BWEH-nos DEE-ahs",
            exampleSentence = "Buenos días, ¿cómo está?",
            exampleTranslation = "Guten Morgen, wie geht es Ihnen?"
        )
        assertTrue(langBrick.isLanguageBrick)

        val langDeck = DeckWithBricks(
            deck = StudyDeckEntity(
                id = 2L,
                title = "Spanisch A1: Begrüßung",
                subject = "Spanisch",
                sourceLanguage = "de",
                deckKind = "LANGUAGE",
                targetLanguage = "es",
                languageLevel = "A1"
            ),
            bricks = listOf(langBrick)
        )
        assertTrue(langDeck.deck.isLanguageDeck)

        val projectedSame = DeckTranslationCache.projectForLanguage(
            deckWithBricks = langDeck,
            targetLang = "de",
            localizedGeneralSubject = "Allgemein"
        )
        assertEquals("Buenos días", projectedSame.bricks.first().targetPhrase)
        assertEquals("Guten Morgen", projectedSame.bricks.first().nativeTranslation)
    }

    @Test
    fun keycloakClaimsExtractor_extractsLanguageRoleSeparatelyFromStudentAndTeacher() {
        val languageClaims = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "name" to "Lina Sprach",
                "groups" to listOf("/language"),
                "realm_access" to mapOf("roles" to listOf("sprachlerner"))
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )

        assertEquals("Lina Sprach", languageClaims.profileName)
        assertTrue(languageClaims.hasLanguageRole)
        assertFalse(languageClaims.hasTeacherRole)
        assertFalse(languageClaims.hasAdminRole)
        assertNull(languageClaims.gradeLevel)

        val nestedUntrusted = KeycloakClaimsExtractor.extract(
            profileMap = mapOf(
                "name" to "Other User",
                "groups" to listOf("/projects/language")
            ),
            idTokenJwt = null,
            fallbackDisplayName = null
        )
        assertFalse(nestedUntrusted.hasLanguageRole)
    }

    @Test
    fun languageCoursePrompt_a0BeginnerGenerates14BrickPathAndLanguageRoleEnumExists() {
        val a0Prompt = LernsteinAiService.buildLanguageCoursePrompt(
            targetLanguageCode = "ja",
            cefrLevel = "A0",
            topicOrFocus = "",
            profile = UserProfileConfig(
                role = UserRole.LANGUAGE_LEARNER,
                appLanguage = "de"
            )
        )

        assertTrue(a0Prompt.contains("Japanese"))
        assertTrue(a0Prompt.contains("A0"))
        assertTrue(a0Prompt.contains("14"))
        assertTrue(a0Prompt.contains("ZERO PRIOR KNOWLEDGE"))
        assertTrue(a0Prompt.contains("step-by-step"))
        assertTrue(UserRole.entries.contains(UserRole.LANGUAGE_LEARNER))
        assertTrue(MainNavTab.entries.contains(MainNavTab.LANGUAGES))
        assertNotEquals(MainNavTab.CLASSES, MainNavTab.LANGUAGES)
    }

    @Test
    fun orderTilesShuffle_mixesTilesAndPreservesOrderedTokens() {
        val question = QuizQuestion(
            question = "Bringe den spanischen Satz in die richtige Reihenfolge.",
            options = emptyList(),
            correctIndex = 0,
            feedback = "Genau! 'Buenos días' steht zuerst.",
            type = QuizQuestionType.ORDER_TILES,
            orderedTokens = listOf("Buenos días,", "¿cómo", "está", "usted?"),
            hint = "Beginne mit der Begrüßung."
        )

        val shuffled = question.shuffled(Random(42))
        assertEquals(QuizQuestionType.ORDER_TILES, shuffled.type)
        assertEquals(question.orderedTokens, shuffled.orderedTokens)
        assertEquals(4, shuffled.shuffledTiles.size)
        assertEquals(question.orderedTokens.toSet(), shuffled.shuffledTiles.map { it.text }.toSet())
        assertNotEquals(question.orderedTokens, shuffled.shuffledTiles.map { it.text })
        assertEquals("Beginne mit der Begrüßung.", shuffled.hint)
    }

    @Test
    fun typedAnswerMatch_normalizesCaseWhitespacePunctuationAndDiacritics() {
        val accepted = listOf("Buenos días", "buenos dias.")

        assertTrue(isTypedAnswerMatch("buenos días!", accepted))
        assertTrue(isTypedAnswerMatch("  BUENOS   DIAS ", accepted))
        assertTrue(isTypedAnswerMatch("Buenos dias?", accepted))
        assertFalse(isTypedAnswerMatch("", accepted))
        assertFalse(isTypedAnswerMatch("Buenas noches", accepted))

        val mathAccepted = listOf("3x^2", "3 * x^2")
        assertTrue(isTypedAnswerMatch(" 3x^2 ", mathAccepted))
        assertFalse(isTypedAnswerMatch("x^3", mathAccepted))
    }

    @Test
    fun brickHelpAndQuizModels_useV2VersionsAndMultiFormatDefaults() {
        val help = BrickHelpContent(
            explanation = "Schritt 1: Summenregel. Schritt 2: Faktorregel.",
            mnemonic = "Exponent vorziehen, um eins reduzieren.",
            concreteExample = "f(x) = x^3 -> f'(x) = 3x^2",
            commonMistake = "Den konstanten Term nicht stehen lassen, sondern auf 0 ableiten.",
            lang = "de"
        )
        assertEquals(BrickHelpContent.CURRENT_HELP_VERSION, help.version)
        assertEquals(2, BrickHelpContent.CURRENT_HELP_VERSION)
        assertTrue(help.concreteExample.isNotBlank())
        assertTrue(help.commonMistake.isNotBlank())

        val legacyHelp = BrickHelpContent(
            explanation = "Kurz",
            mnemonic = "Merke",
            version = 1
        )
        assertTrue(legacyHelp.version < BrickHelpContent.CURRENT_HELP_VERSION)

        val quiz = BrickQuizSet(
            questions = listOf(
                QuizQuestion(
                    question = "Welcher Fehler steckt in f'(x) = 2x^3?",
                    options = listOf("Exponent nicht verringert", "Alles richtig", "Vorzeichen falsch", "Faktor fehlt"),
                    correctIndex = 0,
                    feedback = "Der Exponent sinkt um 1 auf 2.",
                    type = QuizQuestionType.MULTIPLE_CHOICE
                ),
                QuizQuestion(
                    question = "Ordne die Ableitungsschritte.",
                    options = emptyList(),
                    correctIndex = 0,
                    feedback = "Zuerst Faktor, dann neuer Exponent.",
                    type = QuizQuestionType.ORDER_TILES,
                    orderedTokens = listOf("Exponent vorziehen", "mit Faktor multiplizieren", "Exponent minus 1"),
                    hint = "Starte mit dem alten Exponenten."
                ),
                QuizQuestion(
                    question = "Wie lautet f'(x) für f(x) = x^4?",
                    options = emptyList(),
                    correctIndex = 0,
                    feedback = "4 vorziehen und Exponent auf 3 senken.",
                    type = QuizQuestionType.TYPED_ANSWER,
                    acceptedAnswers = listOf("4x^3", "4*x^3"),
                    hint = "Form: a*x^b"
                )
            ),
            lang = "de"
        )
        assertEquals(BrickQuizSet.CURRENT_QUIZ_VERSION, quiz.version)
        assertEquals(3, BrickQuizSet.CURRENT_QUIZ_VERSION)
        assertEquals(3, quiz.questions.size)
        assertEquals(QuizQuestionType.ORDER_TILES, quiz.questions[1].type)
        assertEquals(3, quiz.questions[1].orderedTokens.size)

        val typedShuffled = quiz.questions[2].shuffled(Random(7))
        assertEquals(QuizQuestionType.TYPED_ANSWER, typedShuffled.type)
        assertEquals(listOf("4x^3", "4*x^3"), typedShuffled.acceptedAnswers)
        assertTrue(typedShuffled.options.isEmpty())
        assertTrue(isTypedAnswerMatch("4*x^3", typedShuffled.acceptedAnswers))

        val legacyQuiz = BrickQuizSet(
            questions = listOf(quiz.questions.first()),
            lang = "de",
            version = 1
        )
        assertTrue(legacyQuiz.version < BrickQuizSet.CURRENT_QUIZ_VERSION)
    }

    @Test
    fun isSentenceMatch_validatesSentenceTypingWithAndWithoutPunctuation() {
        val tokens = listOf("Buenos", "días,", "¿cómo", "está", "usted?")
        assertTrue(isSentenceMatch("Buenos días, ¿cómo está usted?", tokens))
        assertTrue(isSentenceMatch("buenos dias como esta usted", tokens))
        assertTrue(isSentenceMatch("  Buenos dias, como esta usted?  ", tokens))
        assertFalse(isSentenceMatch("Buenas noches", tokens))
        assertFalse(isSentenceMatch("", tokens))
    }
}

