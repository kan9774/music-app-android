package com.kan9774.musicapp

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackService
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Interfaz de celular: barra inferior con Inicio, Buscar y Biblioteca, y engranaje de Ajustes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MobileNavigationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ConnectionStore.clear(context)
        CrashReporter.clear(context)
        val app = context as Application
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, false)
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
    fun `barra inferior navega entre Inicio Buscar y Biblioteca`() {
        ConnectionStore.save(
            context,
            ConnectionConfig(host = "127.0.0.1", port = 1, token = "token-de-prueba")
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Music-App").assertIsDisplayed()
            composeRule.onAllNodesWithText("Inicio").assertCountEquals(2)

            composeRule.onNodeWithText("Buscar").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Título, artista o álbum").assertIsDisplayed()

            composeRule.onNodeWithText("Biblioteca").performClick()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Biblioteca").assertCountEquals(2)
            composeRule.onNodeWithText("Música").assertIsDisplayed()
            composeRule.onNodeWithText("Playlists").assertIsDisplayed()
            composeRule.onNodeWithText("Artistas").assertIsDisplayed()
            composeRule.onNodeWithText("Descargado").assertIsDisplayed()

            composeRule.onNodeWithText("Crear").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Crear playlist").assertIsDisplayed()

            composeRule.onNodeWithText("Inicio").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Ajustes").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Color de acento").assertIsDisplayed()
            composeRule.onAllNodesWithText("Diagnóstico de Biblioteca").assertCountEquals(1)
        }
    }
}
