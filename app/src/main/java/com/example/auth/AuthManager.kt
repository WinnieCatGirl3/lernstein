package com.example.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.StudyDatabase
import com.example.data.UserPreferencesRepository
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.OAuthCredential
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.example.BuildConfig
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "AuthManager"

@SuppressLint("DiscouragedApi")
private fun resolveWebClientId(context: Context): String? {
    val packages = listOf(context.packageName, "com.example").distinct()
    for (pkg in packages) {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            pkg
        )
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
            if (value != null) return value
        }
    }
    return null
}

@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? = getAppSigningFingerprint(context, "SHA-1")

@Suppress("DEPRECATION")
fun getAppSigningSha256(context: Context): String? = getAppSigningFingerprint(context, "SHA-256")

@Suppress("DEPRECATION")
private fun getAppSigningFingerprint(context: Context, algorithm: String): String? {
    return runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching null
        val digest = MessageDigest.getInstance(algorithm).digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                runCatching {
                    val prefs = UserPreferencesRepository(context)
                    Firebase.auth.currentUser?.uid?.let { prefs.ensureSessionForUser(it) }
                    prefs.setKeycloakTeacherHint(false)
                    prefs.setKeycloakAdminHint(false)
                    prefs.setKeycloakLanguageHint(false)
                    prefs.setKeycloakProfileName(null)
                    prefs.setKeycloakGradeLevel(null)
                }
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    onAuthCancelledReason: ((String) -> Unit)? = null
) {
    val activity = context.findActivity() ?: run {
        onAuthError(context.getString(R.string.auth_err_no_activity))
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError(context.getString(R.string.auth_err_google_config))
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                runCatching {
                    val prefs = UserPreferencesRepository(context)
                    Firebase.auth.currentUser?.uid?.let { prefs.ensureSessionForUser(it) }
                    prefs.setKeycloakTeacherHint(false)
                    prefs.setKeycloakAdminHint(false)
                    prefs.setKeycloakLanguageHint(false)
                    prefs.setKeycloakProfileName(null)
                    prefs.setKeycloakGradeLevel(null)
                }
                onAuthSuccess()
            } else {
                onAuthError(context.getString(R.string.auth_err_unexpected_credential))
            }
        } catch (e: GetCredentialCancellationException) {
            val sha1 = getAppSigningSha1(context) ?: "unknown"
            Log.w(TAG, "Google Sign-In cancelled/closed (SHA-1=$sha1): ${e.message}", e)
            onAuthCancelled()
            onAuthCancelledReason?.invoke(context.getString(R.string.auth_err_cancelled))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: context.getString(R.string.auth_err_failed))
        }
    }
}

/**
 * Verknüpft ein Google-Konto mit dem aktuell angemeldeten Firebase-User.
 *
 * Bewusst nur für Keycloak-OIDC-Nutzer erlaubt: Die Rolle kommt aus Keycloak
 * (bzw. dem Firebase-Claim) und darf nicht über einen separaten Google-Login
 * neu gesetzt werden. Nach der Verknüpfung kann der User am Login-Screen
 * direkt mit Google signieren – Firebase behält dieselbe UID und damit alle
 * Custom Claims.
 */
suspend fun linkGoogleAccount(
    context: Context,
    credentialManager: CredentialManager
): Result<String> {
    return try {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Kein angemeldeter Nutzer vorhanden.")
        if (!isKeycloakOidcUser(user)) {
            throw IllegalStateException("Bitte zuerst mit Keycloak anmelden, bevor ein Google-Konto verknüpft wird.")
        }
        if (hasLinkedGoogleAccount(user)) {
            throw IllegalStateException("Für dieses Konto ist bereits ein Google-Konto verknüpft.")
        }

        val activity = context.findActivity()
            ?: throw IllegalStateException("Verknüpfung konnte nicht gestartet werden (kein Activity-Kontext).")
        val clientId = resolveWebClientId(context)
            ?: throw IllegalStateException("Google Sign-In Konfiguration fehlt (google-services.json / default_web_client_id).")

        val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Unerwarteter Anmelde-Typ empfangen.")
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val authCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
        val linkResult = user.linkWithCredential(authCredential).await()
        try {
            linkResult.user?.reload()?.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Reload ist nur kosmetisch; die Verknüpfung selbst ist bereits erfolgt.
        }

        // googleid 1.1.1 exposes no email property; the Firebase user record is
        // authoritative for the address shown in the UI.
        val linkedEmail = linkResult.user?.email.orEmpty()
        Log.i(TAG, "Google-Konto verknüpft: uid=${linkResult.user?.uid}")
        Result.success(linkedEmail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Result.failure(IllegalStateException("Verknüpfung abgebrochen.", e))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(googleLinkErrorMessage(e.errorCode), e))
    } catch (e: Exception) {
        Log.e(TAG, "Google-Verknüpfung fehlgeschlagen", e)
        Result.failure(e)
    }
}

private fun googleLinkErrorMessage(errorCode: String?): String = when (errorCode) {
    "ERROR_EMAIL_ALREADY_IN_USE",
    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
        "Dieses Google-Konto gehört bereits zu einem anderen Lernstein-Konto."

    "ERROR_PROVIDER_ALREADY_LINKED" ->
        "Für dieses Konto ist bereits ein Google-Konto verknüpft."

    "ERROR_CREDENTIAL_TOO_OLD_LOGIN_AGAIN" ->
        "Bitte neu anmelden und die Verknüpfung danach erneut versuchen."

    "ERROR_INVALID_CREDENTIAL" ->
        "Das Google-Konto konnte nicht bestätigt werden."

    else -> "Google-Verknüpfung fehlgeschlagen (${errorCode ?: "unbekannter Fehler"})."
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    context: Context? = null,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Bereinigen des Credential-Status: ${e.message}")
            } finally {
                if (context != null) {
                    runCatching {
                        UserPreferencesRepository(context).clearUserSession()
                    }
                    // Release this user's cached Room instances - the next login
                    // opens a fresh per-user database.
                    runCatching { StudyDatabase.closeAll() }
                }
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

fun detectSchoolDomain(email: String?): String? {
    if (email.isNullOrBlank()) return null
    val parts = email.split("@")
    if (parts.size != 2) return null
    val domain = parts[1].lowercase()
    return if (domain.contains("logoip") || domain.contains("bbs") || domain.contains("schule") || domain.contains(".edu")) {
        domain
    } else null
}

fun normalizeOidcProviderId(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    val fallback = BuildConfig.OIDC_PROVIDER_ID.trim().ifBlank { "oidc.keycloak" }
    if (trimmed.isBlank()) return fallback
    return if (trimmed.startsWith("oidc.")) trimmed else "oidc.$trimmed"
}

@SuppressLint("DiscouragedApi")
fun resolveFirebaseAuthCallbackUrl(context: Context): String {
    val packages = listOf(context.packageName, "com.example").distinct()
    for (pkg in packages) {
        val resId = context.resources.getIdentifier("project_id", "string", pkg)
        if (resId != 0) {
            val projectId = runCatching { context.getString(resId) }
                .getOrNull()
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            if (projectId != null) {
                return "https://$projectId.firebaseapp.com/__/auth/handler"
            }
        }
    }
    return "https://<firebase-project-id>.firebaseapp.com/__/auth/handler"
}

fun isKeycloakOidcUser(user: FirebaseUser?): Boolean {
    return user?.providerData?.any { it.providerId.startsWith("oidc.") } == true
}

fun hasLinkedGoogleAccount(user: FirebaseUser?): Boolean {
    return user?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
}

private val ADMIN_ROLE_NAMES = setOf(
    "admin", "lernstein-admin", "lernstein_admin", "app-admin", "realm-admin"
)

private val TEACHER_ROLE_NAMES = setOf(
    "teacher", "lehrer", "lehrkraft", "faculty", "dozent"
)

private val LANGUAGE_ROLE_NAMES = setOf(
    "language", "language_learner", "language-learner", "sprachlerner", "sprachen", "languages"
)

suspend fun hasFirebaseAdminClaim(user: FirebaseUser?, forceRefresh: Boolean = false): Boolean {
    if (user == null) return false
    return try {
        val claims = user.getIdToken(forceRefresh).await()?.claims ?: return false
        val singleRole = (claims["role"] as? String)?.trim()?.lowercase()
        if (singleRole in ADMIN_ROLE_NAMES) {
            return true
        }
        val rolesList = (claims["roles"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.lowercase() }
            ?: emptyList()
        rolesList.any { it in ADMIN_ROLE_NAMES }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Konnte Firebase Admin-Claims nicht lesen: ${e.message}")
        false
    }
}

suspend fun hasFirebaseTeacherClaim(user: FirebaseUser?, forceRefresh: Boolean = false): Boolean {
    if (user == null) return false
    return try {
        val claims = user.getIdToken(forceRefresh).await()?.claims ?: return false
        val singleRole = (claims["role"] as? String)?.trim()?.lowercase()
        if (singleRole in TEACHER_ROLE_NAMES) {
            return true
        }
        val rolesList = (claims["roles"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.lowercase() }
            ?: emptyList()
        rolesList.any { it in TEACHER_ROLE_NAMES }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Konnte Firebase Token-Claims nicht lesen: ${e.message}")
        false
    }
}

suspend fun hasFirebaseLanguageClaim(user: FirebaseUser?, forceRefresh: Boolean = false): Boolean {
    if (user == null) return false
    return try {
        val claims = user.getIdToken(forceRefresh).await()?.claims ?: return false
        val singleRole = (claims["role"] as? String)?.trim()?.lowercase()
        if (singleRole in LANGUAGE_ROLE_NAMES) {
            return true
        }
        val rolesList = (claims["roles"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.lowercase() }
            ?: emptyList()
        rolesList.any { it in LANGUAGE_ROLE_NAMES }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Konnte Firebase Sprachlerner-Claims nicht lesen: ${e.message}")
        false
    }
}

private fun isAdminRoleName(rawRole: String): Boolean {
    val clean = rawRole.trim().lowercase().substringAfterLast("/").removePrefix("role_")
    return clean in ADMIN_ROLE_NAMES
}

private fun isTeacherRoleName(rawRole: String): Boolean {
    val clean = rawRole.trim().lowercase().substringAfterLast("/").removePrefix("role_")
    return clean in TEACHER_ROLE_NAMES
}

private fun isLanguageRoleName(rawRole: String): Boolean {
    val clean = rawRole.trim().lowercase().substringAfterLast("/").removePrefix("role_")
    return clean in LANGUAGE_ROLE_NAMES
}

data class KeycloakOidcClaims(
    val hasTeacherRole: Boolean = false,
    val hasAdminRole: Boolean = false,
    val hasLanguageRole: Boolean = false,
    val profileName: String? = null,
    val gradeLevel: String? = null
)

object KeycloakClaimsExtractor {
    private val gradeClaimKeys = listOf(
        "klasse",
        "lernstufe",
        "klassenstufe",
        "grade_level",
        "gradeLevel",
        "grade",
        "school_class",
        "schoolClass",
        "class_name",
        "className",
        "class",
        "jahrgang",
        "kurs"
    )

    private val ignoredGroupNames = setOf(
        "teacher", "lehrer", "lehrkraft", "faculty", "dozent",
        "admin", "lernstein-admin", "lernstein_admin", "app-admin", "realm-admin",
        "language", "language_learner", "language-learner", "sprachlerner", "sprachen", "languages",
        "student", "schueler", "schüler", "users", "user",
        "offline_access", "uma_authorization"
    )

    fun extract(
        profileMap: Map<String, Any?>?,
        idTokenJwt: String?,
        fallbackDisplayName: String? = null
    ): KeycloakOidcClaims {
        val jwtJson = decodeJwtPayload(idTokenJwt)
        val collectedRoles = collectRoleAndGroupStrings(profileMap, jwtJson)
        val hasAdmin = collectedRoles.any(::isAdminRoleName)
        val hasTeacher = collectedRoles.any(::isTeacherRoleName)
        val hasLanguage = collectedRoles.any(::isLanguageRoleName)
        val profileName = extractProfileName(profileMap, jwtJson, fallbackDisplayName)
        val gradeLevel = extractGradeLevel(profileMap, jwtJson)
        return KeycloakOidcClaims(
            hasTeacherRole = hasTeacher,
            hasAdminRole = hasAdmin,
            hasLanguageRole = hasLanguage,
            profileName = profileName,
            gradeLevel = gradeLevel
        )
    }

    private fun decodeJwtPayload(idTokenJwt: String?): JSONObject? {
        if (idTokenJwt.isNullOrBlank()) return null
        return runCatching {
            val parts = idTokenJwt.split(".")
            if (parts.size < 2) return@runCatching null
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            JSONObject(String(payloadBytes, Charsets.UTF_8))
        }.getOrNull()
    }

    private fun collectRoleAndGroupStrings(
        profileMap: Map<String, Any?>?,
        jwtJson: JSONObject?
    ): List<String> {
        val collected = mutableListOf<String>()

        fun addRoleGroups(rawGroups: List<String>) {
            rawGroups.forEach { rawGroup ->
                val clean = rawGroup.trim().trim('/')
                if (clean.isEmpty()) return@forEach
                val lower = clean.lowercase()
                // Only accept top-level role groups (e.g. "/teacher") or explicit "roles/<role>" groups,
                // never arbitrary nested subgroups like "/projects/admin".
                if (!lower.contains('/') || lower.startsWith("roles/")) {
                    collected += lower.removePrefix("roles/")
                }
            }
        }

        fun isAppResourceClient(clientId: String): Boolean {
            val lower = clientId.trim().lowercase()
            return lower.contains("lernstein")
        }

        if (profileMap != null) {
            collected += extractStringList(profileMap["roles"])
            addRoleGroups(extractStringList(profileMap["groups"]))
            collected += extractStringList(profileMap["role"])
            collected += extractStringList((profileMap["realm_access"] as? Map<*, *>)?.get("roles"))
            val resAccess = profileMap["resource_access"] as? Map<*, *>
            resAccess?.forEach { (clientKey, clientObj) ->
                if (clientKey is String && isAppResourceClient(clientKey)) {
                    collected += extractStringList((clientObj as? Map<*, *>)?.get("roles"))
                }
            }
        }
        if (jwtJson != null) {
            collected += extractStringList(jwtJson.opt("roles"))
            addRoleGroups(extractStringList(jwtJson.opt("groups")))
            collected += extractStringList(jwtJson.opt("role"))
            jwtJson.optJSONObject("realm_access")?.let { realm ->
                collected += extractStringList(realm.opt("roles"))
            }
            jwtJson.optJSONObject("resource_access")?.let { res ->
                val keys = res.keys()
                while (keys.hasNext()) {
                    val clientKey = keys.next()
                    if (isAppResourceClient(clientKey)) {
                        val clientObj = res.optJSONObject(clientKey)
                        if (clientObj != null) {
                            collected += extractStringList(clientObj.opt("roles"))
                        }
                    }
                }
            }
        }
        return collected
    }

    private fun extractProfileName(
        profileMap: Map<String, Any?>?,
        jwtJson: JSONObject?,
        fallbackDisplayName: String?
    ): String? {
        fun firstNonBlank(key: String): String? {
            val fromMap = (profileMap?.get(key) as? String)?.trim()?.takeIf { it.isNotBlank() }
            if (fromMap != null) return fromMap
            return jwtJson?.optString(key)?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        }

        firstNonBlank("name")?.let { return it }
        val given = firstNonBlank("given_name")
        val family = firstNonBlank("family_name")
        val combined = listOfNotNull(given, family).joinToString(" ").trim()
        if (combined.isNotBlank()) return combined

        firstNonBlank("preferred_username")?.let { return it }
        return fallbackDisplayName?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractGradeLevel(profileMap: Map<String, Any?>?, jwtJson: JSONObject?): String? {
        for (key in gradeClaimKeys) {
            val fromMap = extractFirstScalar(profileMap?.get(key))
            if (fromMap != null) return fromMap
            val fromJwt = extractFirstScalar(jwtJson?.opt(key))
            if (fromJwt != null) return fromJwt
        }

        // Optional fallback: Keycloak groups like "/Klassen/10a" or "/10a"
        val groups = extractStringList(profileMap?.get("groups")) + extractStringList(jwtJson?.opt("groups"))
        for (rawGroup in groups) {
            val clean = rawGroup.trim().trim('/')
            val lower = clean.lowercase()
            if (lower.startsWith("default-roles") || lower in ignoredGroupNames) continue
            val leaf = clean.substringAfterLast('/').trim()
            if (leaf.lowercase() in ignoredGroupNames) continue
            val isExplicitClassPath = lower.startsWith("klassen/") || lower.startsWith("classes/") || lower.startsWith("klasse/")
            val looksLikeClassName = leaf.length in 1..16 && leaf.any { it.isDigit() }
            if (isExplicitClassPath || looksLikeClassName) {
                return leaf
            }
        }
        return null
    }

    private fun extractFirstScalar(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotBlank() && it != "null" }
        is Number -> value.toString()
        is List<*> -> value.firstNotNullOfOrNull { extractFirstScalar(it) }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { idx ->
            extractFirstScalar(value.opt(idx))
        }
        else -> null
    }

    private fun extractStringList(value: Any?): List<String> = when (value) {
        is JSONArray -> buildList {
            for (i in 0 until value.length()) {
                val item = value.optString(i).trim()
                if (item.isNotBlank() && item != "null") add(item)
            }
        }
        is List<*> -> value.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
        is String -> value.trim().takeIf { it.isNotBlank() && it != "null" }?.let(::listOf).orEmpty()
        else -> emptyList()
    }
}

private suspend fun persistKeycloakClaims(context: Context?, result: AuthResult) {
    if (context == null) return
    val idToken = (result.credential as? OAuthCredential)?.idToken
    val claims = KeycloakClaimsExtractor.extract(
        profileMap = result.additionalUserInfo?.profile,
        idTokenJwt = idToken,
        fallbackDisplayName = result.user?.displayName
    )
    val prefs = UserPreferencesRepository(context)
    result.user?.uid?.let { prefs.ensureSessionForUser(it) }
    prefs.setKeycloakTeacherHint(claims.hasTeacherRole)
    prefs.setKeycloakAdminHint(claims.hasAdminRole)
    prefs.setKeycloakLanguageHint(claims.hasLanguageRole)
    prefs.setKeycloakProfileName(claims.profileName)
    prefs.setKeycloakGradeLevel(claims.gradeLevel)
}

fun checkPendingOidcSignIn(
    context: Context? = null,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val pending = Firebase.auth.pendingAuthResult ?: return
    scope.launch {
        try {
            val result = pending.await()
            runCatching { persistKeycloakClaims(context, result) }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Ausstehender OIDC-Login fehlgeschlagen", e)
            onAuthError(formatOidcError(context, e, BuildConfig.OIDC_PROVIDER_ID))
        }
    }
}

fun onKeycloakOidcSignInClicked(
    context: Context,
    providerId: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError(context.getString(R.string.auth_err_no_activity))
        return
    }
    val normalizedId = normalizeOidcProviderId(providerId)

    scope.launch {
        try {
            val pending = Firebase.auth.pendingAuthResult
            val result = if (pending != null) {
                pending.await()
            } else {
                val provider = OAuthProvider.newBuilder(normalizedId)
                    .setScopes(listOf("openid", "email", "profile"))
                    .addCustomParameters(mapOf("prompt" to "login"))
                    .build()
                Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            runCatching { persistKeycloakClaims(context, result) }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_WEB_CONTEXT_CANCELED") {
                onAuthCancelled()
            } else {
                Log.e(TAG, "Keycloak OIDC login failed (${e.errorCode})", e)
                onAuthError(formatOidcError(context, e, normalizedId))
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
                onAuthCancelled()
            } else {
                Log.e(TAG, "Keycloak OIDC login failed", e)
                onAuthError(formatOidcError(context, e, normalizedId))
            }
        }
    }
}

private fun formatOidcError(context: Context?, e: Exception, providerId: String): String {
    val raw = e.localizedMessage ?: e.message ?: "Unknown error"
    val errorCode = (e as? FirebaseAuthException)?.errorCode.orEmpty()
    val sha1 = context?.let(::getAppSigningSha1) ?: "unknown"
    val sha256 = context?.let(::getAppSigningSha256) ?: "unknown"
    Log.e(TAG, "OIDC error (provider=$providerId, code=$errorCode, sha1=$sha1, sha256=$sha256): $raw", e)
    return when {
        errorCode == "ERROR_INVALID_CERT_HASH" ||
            raw.contains("INVALID_CERT_HASH", ignoreCase = true) ||
            raw.contains("certificate hash", ignoreCase = true) -> {
            context?.getString(R.string.auth_err_oidc_cert)
                ?: "School sign-in is currently unavailable (app signature check failed)."
        }
        raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
            raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
            raw.contains("not enabled", ignoreCase = true) ||
            raw.contains("does not exist", ignoreCase = true) -> {
            context?.getString(R.string.auth_err_oidc_disabled)
                ?: "School sign-in is not enabled for this app configuration yet."
        }
        raw.contains("redirect_uri", ignoreCase = true) -> {
            context?.getString(R.string.auth_err_oidc_redirect)
                ?: "School sign-in failed (invalid redirect)."
        }
        raw.contains("Unable to resolve host", ignoreCase = true) ||
            raw.contains("timeout", ignoreCase = true) ||
            raw.contains("network", ignoreCase = true) -> {
            context?.getString(R.string.auth_err_oidc_network)
                ?: "Sign-in server is currently unreachable."
        }
        else -> context?.getString(R.string.auth_err_oidc_generic)
            ?: "School sign-in failed. Please try again."
    }
}

