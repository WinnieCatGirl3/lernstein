package com.example.data

import com.example.util.LocaleHelper
import org.json.JSONObject
import java.security.MessageDigest

data class TranslatedBrickOverlay(
    val title: String,
    val learningGoal: String,
    val taskContext: String?,
    val nativeTranslation: String? = null,
    val exampleTranslation: String? = null
)

data class TranslatedDeckOverlay(
    val signature: String,
    val title: String,
    val subject: String,
    val bricks: Map<Long, TranslatedBrickOverlay>
)

object DeckTranslationCache {

    fun computeSignature(deckWithBricks: DeckWithBricks): String {
        val payload = buildString {
            append(deckWithBricks.deck.title.trim())
            append('\n')
            append(deckWithBricks.deck.subject.trim())
            append('\n')
            append(deckWithBricks.deck.deckKind)
            append('|')
            append(deckWithBricks.deck.targetLanguage)
            append('|')
            append(deckWithBricks.deck.languageLevel)
            deckWithBricks.bricks
                .sortedBy { it.orderIndex }
                .forEach { brick ->
                    append('\n')
                    append(brick.id)
                    append('|')
                    append(brick.title.trim())
                    append('|')
                    append(brick.learningGoal.trim())
                    append('|')
                    append(brick.taskContext?.trim().orEmpty())
                    append('|')
                    append(brick.targetPhrase?.trim().orEmpty())
                    append('|')
                    append(brick.nativeTranslation?.trim().orEmpty())
                    append('|')
                    append(brick.exampleTranslation?.trim().orEmpty())
                }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun decode(rawJson: String): Map<String, TranslatedDeckOverlay> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(rawJson)
            val result = linkedMapOf<String, TranslatedDeckOverlay>()
            val langKeys = root.keys()
            while (langKeys.hasNext()) {
                val lang = LocaleHelper.normalizeLanguage(langKeys.next())
                val obj = root.optJSONObject(lang) ?: continue
                val signature = obj.optString("signature", "").trim()
                val title = obj.optString("title", "").trim()
                val subject = obj.optString("subject", "").trim()
                val bricksObj = obj.optJSONObject("bricks")
                val bricksMap = linkedMapOf<Long, TranslatedBrickOverlay>()
                if (bricksObj != null) {
                    val bKeys = bricksObj.keys()
                    while (bKeys.hasNext()) {
                        val rawId = bKeys.next()
                        val brickId = rawId.toLongOrNull() ?: continue
                        val bObj = bricksObj.optJSONObject(rawId) ?: continue
                        val bTitle = bObj.optString("title", "").trim()
                        val bGoal = bObj.optString("learningGoal", "").trim()
                        val bContext = bObj.optString("taskContext", "")
                            .trim()
                            .takeIf { it.isNotBlank() && it != "null" }
                        val bNative = bObj.optString("nativeTranslation", "")
                            .trim()
                            .takeIf { it.isNotBlank() && it != "null" }
                        val bExampleTrans = bObj.optString("exampleTranslation", "")
                            .trim()
                            .takeIf { it.isNotBlank() && it != "null" }
                        if (bTitle.isNotBlank() || bGoal.isNotBlank() || bNative != null) {
                            bricksMap[brickId] = TranslatedBrickOverlay(
                                title = bTitle,
                                learningGoal = bGoal,
                                taskContext = bContext,
                                nativeTranslation = bNative,
                                exampleTranslation = bExampleTrans
                            )
                        }
                    }
                }
                result[lang] = TranslatedDeckOverlay(
                    signature = signature,
                    title = title,
                    subject = subject,
                    bricks = bricksMap
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun encode(map: Map<String, TranslatedDeckOverlay>): String {
        if (map.isEmpty()) return ""
        val root = JSONObject()
        map.forEach { (lang, overlay) ->
            val bricksJson = JSONObject()
            overlay.bricks.forEach { (brickId, bOverlay) ->
                bricksJson.put(
                    brickId.toString(),
                    JSONObject().apply {
                        put("title", bOverlay.title)
                        put("learningGoal", bOverlay.learningGoal)
                        if (!bOverlay.taskContext.isNullOrBlank()) {
                            put("taskContext", bOverlay.taskContext)
                        }
                        if (!bOverlay.nativeTranslation.isNullOrBlank()) {
                            put("nativeTranslation", bOverlay.nativeTranslation)
                        }
                        if (!bOverlay.exampleTranslation.isNullOrBlank()) {
                            put("exampleTranslation", bOverlay.exampleTranslation)
                        }
                    }
                )
            }
            root.put(
                LocaleHelper.normalizeLanguage(lang),
                JSONObject().apply {
                    put("signature", overlay.signature)
                    put("title", overlay.title)
                    put("subject", overlay.subject)
                    put("bricks", bricksJson)
                }
            )
        }
        return root.toString()
    }

    fun mergeOverlay(
        existingRawJson: String,
        targetLang: String,
        overlay: TranslatedDeckOverlay
    ): String {
        val current = decode(existingRawJson).toMutableMap()
        current[LocaleHelper.normalizeLanguage(targetLang)] = overlay
        return encode(current)
    }

    fun needsTranslation(
        deckWithBricks: DeckWithBricks,
        targetLang: String
    ): Boolean {
        val normTarget = LocaleHelper.normalizeLanguage(targetLang)
        val normSource = deckWithBricks.deck.sourceLanguage.trim().lowercase()
        if (normSource.isNotBlank() && normSource == normTarget) {
            return false
        }
        val signature = computeSignature(deckWithBricks)
        val cached = decode(deckWithBricks.deck.translationsJson)[normTarget]
        return cached == null || cached.signature != signature
    }

    fun projectForLanguage(
        deckWithBricks: DeckWithBricks,
        targetLang: String,
        localizedGeneralSubject: String
    ): DeckWithBricks {
        val normTarget = LocaleHelper.normalizeLanguage(targetLang)
        val normSource = deckWithBricks.deck.sourceLanguage.trim().lowercase()
        if (normSource.isNotBlank() && normSource == normTarget) {
            val normalizedSubject = LocaleHelper.displaySubject(
                deckWithBricks.deck.subject,
                localizedGeneralSubject
            )
            return if (normalizedSubject != deckWithBricks.deck.subject) {
                deckWithBricks.copy(deck = deckWithBricks.deck.copy(subject = normalizedSubject))
            } else {
                deckWithBricks
            }
        }

        val signature = computeSignature(deckWithBricks)
        val overlay = decode(deckWithBricks.deck.translationsJson)[normTarget]
            ?.takeIf { it.signature == signature }
            ?: run {
                val fallbackSubject = LocaleHelper.displaySubject(
                    deckWithBricks.deck.subject,
                    localizedGeneralSubject
                )
                return if (fallbackSubject != deckWithBricks.deck.subject) {
                    deckWithBricks.copy(deck = deckWithBricks.deck.copy(subject = fallbackSubject))
                } else {
                    deckWithBricks
                }
            }

        val projectedTitle = overlay.title.ifBlank { deckWithBricks.deck.title }
        val projectedSubject = LocaleHelper.displaySubject(
            overlay.subject.ifBlank { deckWithBricks.deck.subject },
            localizedGeneralSubject
        )
        val projectedBricks = deckWithBricks.bricks.map { brick ->
            val bOverlay = overlay.bricks[brick.id] ?: return@map brick
            if (brick.isLanguageBrick) {
                // Never overwrite foreign targetPhrase, pronunciation, or exampleSentence
                brick.copy(
                    title = brick.targetPhrase ?: brick.title,
                    learningGoal = bOverlay.learningGoal.ifBlank { brick.learningGoal },
                    taskContext = bOverlay.taskContext ?: brick.taskContext,
                    nativeTranslation = bOverlay.nativeTranslation ?: brick.nativeTranslation,
                    exampleTranslation = bOverlay.exampleTranslation ?: brick.exampleTranslation
                )
            } else {
                brick.copy(
                    title = bOverlay.title.ifBlank { brick.title },
                    learningGoal = bOverlay.learningGoal.ifBlank { brick.learningGoal },
                    taskContext = bOverlay.taskContext ?: brick.taskContext
                )
            }
        }
        return deckWithBricks.copy(
            deck = deckWithBricks.deck.copy(
                title = projectedTitle,
                subject = projectedSubject
            ),
            bricks = projectedBricks
        )
    }
}
