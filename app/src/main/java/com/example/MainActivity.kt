package com.example

import android.content.ContextWrapper
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.data.UserPreferencesRepository
import com.example.data.UserProfileConfig
import com.example.ui.AppNavRequest
import com.example.ui.LernsteinHomeScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.LernsteinTheme
import com.example.util.LocaleHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)
        consumeNavTarget(intent)

        enableEdgeToEdge()
        setContent {
            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val prefs = remember(baseContext.applicationContext) {
                UserPreferencesRepository(baseContext.applicationContext)
            }
            val userProfile by prefs.userProfile.collectAsStateWithLifecycle(
                initialValue = UserProfileConfig()
            )
            val appLang = LocaleHelper.normalizeLanguage(userProfile.appLanguage)
            val localizedConfig = remember(baseConfig, appLang) {
                LocaleHelper.localizedConfiguration(baseConfig, appLang)
            }
            val localizedResources = remember(baseContext, localizedConfig) {
                baseContext.createConfigurationContext(localizedConfig).resources
            }
            val localizedContext = remember(baseContext, localizedResources) {
                object : ContextWrapper(baseContext) {
                    override fun getResources(): Resources = localizedResources
                    override fun getAssets(): AssetManager = localizedResources.assets
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity
            ) {
                LernsteinTheme {
                    AppContent()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNavTarget(intent)
    }

    /**
     * Notification taps carry a one-shot navigation target. The extra is
     * consumed immediately so configuration changes do not re-apply it.
     */
    private fun consumeNavTarget(intent: Intent?) {
        val raw = intent?.getStringExtra(AppNavRequest.EXTRA_TARGET) ?: return
        intent.removeExtra(AppNavRequest.EXTRA_TARGET)
        runCatching { AppNavRequest.Target.valueOf(raw) }
            .getOrNull()
            ?.let(AppNavRequest::request)
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = {
            currentUser = Firebase.auth.currentUser
        })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            LernsteinHomeScreen(userId = uid)
        }
    }
}
