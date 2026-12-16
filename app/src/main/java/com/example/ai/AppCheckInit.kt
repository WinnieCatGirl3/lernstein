package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val META_PREFS = "lernstein_appcheck_meta"
private const val META_SOURCE = "provider_source"
private const val META_MANUAL_OVERRIDE = "manual_debug_override"
private const val META_LAST_CI_TOKEN = "last_ci_debug_token"
private const val META_LAST_ERROR = "last_init_error"
private const val META_RECAPTCHA_PREFIX = "recaptcha_key_prefix"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckProviderSource {
    INTENT_EXTRA,
    CI_SECRET,
    MANUAL_OVERRIDE,
    LOCAL_GENERATED,
    RECAPTCHA_ENTERPRISE,
    UNINITIALIZED
}

data class AppCheckDiagnostics(
    val source: AppCheckProviderSource,
    val isDebugBuild: Boolean,
    val debugToken: String?,
    val hasCiToken: Boolean,
    val recaptchaKeyPrefix: String? = null,
    val lastInitError: String? = null
)

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val app = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        } else {
            FirebaseApp.getInstance()
        }
        if (app == null) {
            Log.e(TAG, "FirebaseApp could not be initialized. Ensure app/google-services.json is bundled at build time.")
            return
        }

        val metaPrefs = context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)

        if (BuildConfig.DEBUG) {
            val persistenceKey = app.persistenceKey
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            // 1. Highest priority: Launch Intent extra injected by AI Studio or ADB harness
            val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()?.takeIf { it.isNotEmpty() }
            if (intentToken != null) {
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentToken)
                    .commit()
                metaPrefs.edit()
                    .putString(META_SOURCE, AppCheckProviderSource.INTENT_EXTRA.name)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed from Intent extra.")
                return
            }

            // 2. GitHub CI / BuildConfig debug token (unless user saved a custom override that matches current build)
            val ciToken = BuildConfig.APPCHECK_DEBUG_TOKEN.trim().takeIf { it.isNotEmpty() }
            val manualOverride = metaPrefs.getBoolean(META_MANUAL_OVERRIDE, false)
            val lastCiToken = metaPrefs.getString(META_LAST_CI_TOKEN, null)

            if (ciToken != null && (!manualOverride || ciToken != lastCiToken)) {
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, ciToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(META_MANUAL_OVERRIDE, false)
                    .putString(META_LAST_CI_TOKEN, ciToken)
                    .putString(META_SOURCE, AppCheckProviderSource.CI_SECRET.name)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed from BuildConfig CI secret.")
                return
            }

            // 3. Persisted or freshly generated per-device debug secret (must use synchronous .commit())
            var persistedSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
            val source = if (persistedSecret != null) {
                if (manualOverride) AppCheckProviderSource.MANUAL_OVERRIDE else AppCheckProviderSource.LOCAL_GENERATED
            } else {
                persistedSecret = UUID.randomUUID().toString()
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, persistedSecret)
                    .commit()
                AppCheckProviderSource.LOCAL_GENERATED
            }

            metaPrefs.edit()
                .putString(META_SOURCE, source.name)
                .commit()

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed ($source).")
        } else {
            val (installed, keyPrefix, initError) = installRecaptchaAppCheck(context)
            metaPrefs.edit()
                .putString(
                    META_SOURCE,
                    if (installed) AppCheckProviderSource.RECAPTCHA_ENTERPRISE.name
                    else AppCheckProviderSource.UNINITIALIZED.name
                )
                .putString(META_RECAPTCHA_PREFIX, keyPrefix)
                .putString(META_LAST_ERROR, initError)
                .commit()
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        runCatching {
            context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(META_LAST_ERROR, e.localizedMessage ?: e::class.simpleName)
                .commit()
        }
    }
}

@SuppressLint("DiscouragedApi")
private fun installRecaptchaAppCheck(context: Context): Triple<Boolean, String?, String?> {
    val ciSiteKey = BuildConfig.RECAPTCHA_SITE_KEY.trim().takeIf { it.isNotEmpty() }
    val directResKey = runCatching { context.getString(R.string.recaptcha_site_key) }
        .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    val siteKey = ciSiteKey ?: directResKey ?: run {
        val packages = listOf(context.packageName, "com.example").distinct()
        var resolved: String? = null
        for (pkg in packages) {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", pkg)
            if (resId != 0) {
                val candidate = runCatching { context.getString(resId) }.getOrNull()?.trim()
                if (!candidate.isNullOrBlank()) {
                    resolved = candidate
                    break
                }
            }
        }
        resolved
    }

    if (siteKey.isNullOrBlank()) {
        Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
        return Triple(false, null, "recaptcha_site_key missing or blank")
    }

    val prefix = if (siteKey.length > 8) "${siteKey.take(8)}…" else siteKey
    return try {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
        )
        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed ($prefix).")
        Triple(true, prefix, null)
    } catch (e: Exception) {
        Log.e(TAG, "RecaptchaAppCheckProviderFactory install failed", e)
        Triple(false, prefix, e.localizedMessage ?: e::class.simpleName)
    }
}

fun getAppCheckDiagnostics(context: Context): AppCheckDiagnostics {
    val app = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
        else FirebaseApp.getInstance()
    }.getOrNull()

    val metaPrefs = context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    val rawSource = metaPrefs.getString(META_SOURCE, null)
    val source = rawSource?.let { runCatching { AppCheckProviderSource.valueOf(it) }.getOrNull() }
        ?: AppCheckProviderSource.UNINITIALIZED

    val debugToken = if (BuildConfig.DEBUG && app != null) {
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX${app.persistenceKey}",
            Context.MODE_PRIVATE
        )
        debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
    } else {
        null
    }

    return AppCheckDiagnostics(
        source = source,
        isDebugBuild = BuildConfig.DEBUG,
        debugToken = debugToken,
        hasCiToken = BuildConfig.APPCHECK_DEBUG_TOKEN.isNotBlank(),
        recaptchaKeyPrefix = metaPrefs.getString(META_RECAPTCHA_PREFIX, null),
        lastInitError = metaPrefs.getString(META_LAST_ERROR, null)
    )
}

fun saveCustomAppCheckDebugToken(context: Context, token: String): Boolean {
    val cleanToken = token.trim()
    if (cleanToken.isBlank() || !BuildConfig.DEBUG) return false
    val app = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
        else FirebaseApp.getInstance()
    }.getOrNull() ?: return false

    val debugPrefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${app.persistenceKey}",
        Context.MODE_PRIVATE
    )
    debugPrefs.edit()
        .putString(DEBUG_SECRET_KEY, cleanToken)
        .commit()

    context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(META_MANUAL_OVERRIDE, true)
        .putString(META_SOURCE, AppCheckProviderSource.MANUAL_OVERRIDE.name)
        .commit()

    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
    )
    Log.d(TAG, "Updated custom App Check debug token and reinstalled DebugAppCheckProviderFactory.")
    return true
}

fun resetAppCheckDebugToken(context: Context) {
    if (!BuildConfig.DEBUG) return
    val app = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
        else FirebaseApp.getInstance()
    }.getOrNull() ?: return

    context.getSharedPreferences("$DEBUG_STORE_PREFIX${app.persistenceKey}", Context.MODE_PRIVATE)
        .edit()
        .remove(DEBUG_SECRET_KEY)
        .commit()

    context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(META_MANUAL_OVERRIDE, false)
        .remove(META_SOURCE)
        .commit()

    configureAppCheck(context, null)
}

suspend fun verifyAppCheckToken(forceRefresh: Boolean = true): Result<String> {
    return try {
        val result = FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh).await()
        if (result.token.isNotBlank()) {
            Result.success(result.token)
        } else {
            Result.failure(IllegalStateException("Leeres App Check Token erhalten."))
        }
    } catch (e: Exception) {
        val chain = generateSequence<Throwable>(e) { it.cause }
            .take(4)
            .mapNotNull { it.localizedMessage?.trim()?.takeIf { m -> m.isNotBlank() } ?: it::class.simpleName }
            .distinct()
            .joinToString(" → ")
        Log.e(TAG, "App Check verification failed: $chain", e)
        Result.failure(IllegalStateException(chain.ifBlank { "App Check fehlgeschlagen" }, e))
    }
}
