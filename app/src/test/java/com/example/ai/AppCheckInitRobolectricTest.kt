package com.example.ai

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppCheckInitRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("lernstein_appcheck_meta", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        FirebaseApp.getApps(context).forEach { app ->
            context.getSharedPreferences(
                "com.google.firebase.appcheck.debug.store.${app.persistenceKey}",
                Context.MODE_PRIVATE
            ).edit().clear().commit()
        }
    }

    @Test
    fun `configureAppCheck prefers launch intent extra over local generation`() {
        val intent = Intent().apply {
            putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "11111111-2222-3333-4444-555555555555")
        }

        configureAppCheck(context, intent)
        val diag = getAppCheckDiagnostics(context)

        assertEquals(AppCheckProviderSource.INTENT_EXTRA, diag.source)
        assertEquals("11111111-2222-3333-4444-555555555555", diag.debugToken)
    }

    @Test
    fun `configureAppCheck generates and persists stable UUID when no intent or CI secret exists`() {
        configureAppCheck(context, null)
        val first = getAppCheckDiagnostics(context)

        assertEquals(AppCheckProviderSource.LOCAL_GENERATED, first.source)
        assertFalse(first.debugToken.isNullOrBlank())

        configureAppCheck(context, null)
        val second = getAppCheckDiagnostics(context)

        assertEquals(first.debugToken, second.debugToken)
    }

    @Test
    fun `saveCustomAppCheckDebugToken updates diagnostics and reset restores generated token`() {
        configureAppCheck(context, null)
        val originalToken = getAppCheckDiagnostics(context).debugToken
        assertNotNull(originalToken)

        val saved = saveCustomAppCheckDebugToken(context, "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
        assertTrue(saved)

        val afterSave = getAppCheckDiagnostics(context)
        assertEquals(AppCheckProviderSource.MANUAL_OVERRIDE, afterSave.source)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", afterSave.debugToken)

        resetAppCheckDebugToken(context)
        val afterReset = getAppCheckDiagnostics(context)
        assertEquals(AppCheckProviderSource.LOCAL_GENERATED, afterReset.source)
        assertFalse(afterReset.debugToken.isNullOrBlank())
    }
}
