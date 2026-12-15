package com.example

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import com.example.ui.LernsteinHomeScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.LernsteinTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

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
            val appLang = userProfile.appLanguage.lowercase().ifBlank { "de" }
            val locale = remember(appLang) {
                when (appLang) {
                    "en" -> Locale.ENGLISH
                    "fr" -> Locale.FRENCH
                    "es" -> Locale("es", "ES")
                    else -> Locale.GERMAN
                }
            }
            val localizedConfig = remember(baseConfig, locale) {
                Locale.setDefault(locale)
                Configuration(baseConfig).apply {
                    setLocale(locale)
                }
            }
            val localizedContext = remember(baseContext, localizedConfig) {
                baseContext.createConfigurationContext(localizedConfig)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig
            ) {
                LernsteinTheme {
                    AppContent()
                }
            }
        }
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
