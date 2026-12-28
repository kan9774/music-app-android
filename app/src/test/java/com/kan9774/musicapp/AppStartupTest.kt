package com.kan9774.musicapp

import android.app.Application
import android.content.ComponentName
import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackService
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppStartupTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ConnectionStore.clear(context)
        CrashReporter.clear(context)
        // En Robolectric no hay MediaSessionService real: se acorta el bind para
        // que PlaybackSession falle de forma controlada y la Activity siga.
        val app = context as Application
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, PlaybackService::class.java),
            null
        )
    }

    @After
    fun tearDown() {
        ConnectionStore.clear(context)
        CrashReporter.clear(context)
    }

    @Test
    fun abreSinConexionYMuestraLaPantallaDeConexion() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Vincular este celular").assertIsDisplayed()
        }
    }

    @Test
    fun abreConConexionGuardadaYLlegaAInicio() {
        ConnectionStore.save(
            context,
            ConnectionConfig(host = "127.0.0.1", port = 1, token = "token-de-prueba")
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Music-App").assertIsDisplayed()
            // En celular "Inicio" aparece como título grande y como pestaña inferior.
            composeRule.onAllNodesWithText("Inicio").assertCountEquals(2)
            composeRule.onAllNodesWithText("Inicio")[0].assertIsDisplayed()
        }
    }

    @Test
    fun trasUnCierrePorExcepcionMuestraElDetalleYContinuarLoBorra() {
        CrashReporter.save(
            context,
            "IllegalArgumentException: fallo de prueba"
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("La app se cerró por un error").assertIsDisplayed()
            composeRule.onNodeWithText("IllegalArgumentException: fallo de prueba")
                .assertIsDisplayed()
            composeRule.onNodeWithText("Continuar").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Vincular este celular").assertIsDisplayed()
        }
        assertNull(CrashReporter.load(context))
    }
}
