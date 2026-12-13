package com.example.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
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
fun getAppSigningSha1(context: Context): String? {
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
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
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
        onAuthError("Anmeldung konnte nicht gestartet werden (kein Activity-Kontext).")
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError("Google Sign-In Konfiguration fehlt (google-services.json / default_web_client_id).")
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
                onAuthSuccess()
            } else {
                onAuthError("Unerwarteter Anmelde-Typ empfangen.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In abgebrochen oder geschlossen: ${e.message}", e)
            onAuthCancelled()
            val detail = e.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            val sha1 = getAppSigningSha1(context) ?: "unbekannt"
            onAuthCancelledReason?.invoke(
                "Anmeldung abgebrochen$detail. Falls ein Konto ausgewählt wurde, prüfe ob dieser App-SHA-1 in Firebase & google-services.json hinterlegt ist:\n$sha1"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In fehlgeschlagen", e)
            onAuthError(e.localizedMessage ?: "Anmeldung fehlgeschlagen")
        }
    }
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
                        UserPreferencesRepository(context).setKeycloakTeacherHint(false)
                    }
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

suspend fun hasFirebaseTeacherClaim(user: FirebaseUser?, forceRefresh: Boolean = false): Boolean {
    if (user == null) return false
    return try {
        val claims = user.getIdToken(forceRefresh).await()?.claims ?: return false
        val singleRole = (claims["role"] as? String)?.trim()?.lowercase()
        if (singleRole in setOf("teacher", "lehrer", "admin")) {
            return true
        }
        val rolesList = (claims["roles"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.lowercase() }
            ?: emptyList()
        rolesList.any { it in setOf("teacher", "lehrer", "admin") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Konnte Firebase Token-Claims nicht lesen: ${e.message}")
        false
    }
}

private fun isTeacherRoleName(rawRole: String): Boolean {
    val clean = rawRole.trim().lowercase().substringAfterLast("/").removePrefix("role_")
    return clean in setOf("teacher", "lehrer", "lehrkraft", "faculty", "dozent", "admin")
}

private fun extractRolesFromMapOrJson(value: Any?): List<String> = when (value) {
    is JSONArray -> buildList {
        for (i in 0 until value.length()) {
            val item = value.optString(i)
            if (item.isNotBlank()) add(item)
        }
    }
    is List<*> -> value.mapNotNull { it as? String }
    is String -> listOf(value)
    else -> emptyList()
}

private fun hasTeacherRoleInAuthResult(authResult: AuthResult): Boolean {
    val profile = authResult.additionalUserInfo?.profile
    if (profile != null) {
        val directRoles = extractRolesFromMapOrJson(profile["roles"]) +
            extractRolesFromMapOrJson(profile["groups"]) +
            extractRolesFromMapOrJson(profile["role"])
        val realmRoles = extractRolesFromMapOrJson((profile["realm_access"] as? Map<*, *>)?.get("roles"))
        if ((directRoles + realmRoles).any(::isTeacherRoleName)) {
            return true
        }
    }
    val idToken = (authResult.credential as? OAuthCredential)?.idToken ?: return false
    return runCatching {
        val parts = idToken.split(".")
        if (parts.size < 2) return@runCatching false
        val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
        val collected = mutableListOf<String>()
        collected += extractRolesFromMapOrJson(json.opt("roles"))
        collected += extractRolesFromMapOrJson(json.opt("groups"))
        collected += extractRolesFromMapOrJson(json.opt("role"))
        json.optJSONObject("realm_access")?.let { realm ->
            collected += extractRolesFromMapOrJson(realm.opt("roles"))
        }
        json.optJSONObject("resource_access")?.let { res ->
            val keys = res.keys()
            while (keys.hasNext()) {
                val clientObj = res.optJSONObject(keys.next())
                if (clientObj != null) {
                    collected += extractRolesFromMapOrJson(clientObj.opt("roles"))
                }
            }
        }
        collected.any(::isTeacherRoleName)
    }.getOrDefault(false)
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
            if (context != null) {
                runCatching {
                    UserPreferencesRepository(context).setKeycloakTeacherHint(hasTeacherRoleInAuthResult(result))
                }
            }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Ausstehender OIDC-Login fehlgeschlagen", e)
            onAuthError(formatOidcError(e, BuildConfig.OIDC_PROVIDER_ID))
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
        onAuthError("Anmeldung konnte nicht gestartet werden (kein Activity-Kontext).")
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
                    .build()
                Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            runCatching {
                UserPreferencesRepository(context).setKeycloakTeacherHint(hasTeacherRoleInAuthResult(result))
            }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_WEB_CONTEXT_CANCELED") {
                onAuthCancelled()
            } else {
                Log.e(TAG, "Keycloak OIDC Login fehlgeschlagen (${e.errorCode})", e)
                onAuthError(formatOidcError(e, normalizedId))
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
                onAuthCancelled()
            } else {
                Log.e(TAG, "Keycloak OIDC Login fehlgeschlagen", e)
                onAuthError(formatOidcError(e, normalizedId))
            }
        }
    }
}

private fun formatOidcError(e: Exception, providerId: String): String {
    val raw = e.localizedMessage ?: e.message ?: "Unbekannter Fehler"
    return when {
        raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
            raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
            raw.contains("not enabled", ignoreCase = true) ||
            raw.contains("does not exist", ignoreCase = true) -> {
            "OIDC-Provider „$providerId“ ist in Firebase noch nicht aktiv. Prüfe Firebase Authentication (Identity Platform) und die Provider-ID."
        }
        raw.contains("redirect_uri", ignoreCase = true) -> {
            "Keycloak Redirect-URI stimmt nicht. Trage in Keycloak die Firebase Callback-URL (/__/auth/handler) ein."
        }
        raw.contains("Unable to resolve host", ignoreCase = true) ||
            raw.contains("timeout", ignoreCase = true) ||
            raw.contains("network", ignoreCase = true) -> {
            "Keycloak-Server nicht erreichbar. Prüfe, ob dein Cloudflare-HTTPS-Tunnel und Docker-Container laufen."
        }
        else -> "Keycloak-Anmeldung fehlgeschlagen: $raw"
    }
}

