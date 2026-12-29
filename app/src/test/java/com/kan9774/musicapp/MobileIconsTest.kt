package com.kan9774.musicapp

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackService
import com.kan9774.musicapp.ui.mobile.MOBILE_ICON_GRID
import com.kan9774.musicapp.ui.mobile.MOBILE_ICON_STROKE
import com.kan9774.musicapp.ui.mobile.MobileIcon
import com.kan9774.musicapp.ui.mobile.MobilePlaylistActionsRow
import com.kan9774.musicapp.ui.mobile.MobileTrackOverflowMenu
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MobileIconsTest {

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
    fun `iconos propios usan grilla 24 y trazo 1_25`() {
        assertEquals(24f, MOBILE_ICON_GRID)
        assertEquals(1.25f, MOBILE_ICON_STROKE)
        assertEquals(
            listOf(
                MobileIcon.ADD_TRACK,
                MobileIcon.EDIT,
                MobileIcon.SHARE,
                MobileIcon.DELETE,
                MobileIcon.QUEUE_PLAY,
                MobileIcon.HOME,
                MobileIcon.FIND,
                MobileIcon.LIB,
                MobileIcon.NEW,
                MobileIcon.SETTINGS
            ),
            MobileIcon.entries
        )
    }

    @Test
    fun `menu de playlist muestra cuatro iconos sin texto con area de 48dp`() {
        val clicked = mutableListOf<String>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        MobilePlaylistActionsRow(
                            sharedReadonly = false,
                            onAddTrack = { clicked += "add" },
                            onEdit = { clicked += "edit" },
                            onShare = { clicked += "share" },
                            onDelete = { clicked += "delete" }
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            val expected = listOf(
                "Agregar tema",
                "Editar",
                "Compartir",
                "Eliminar playlist"
            )
            expected.forEach { description ->
                composeRule.onNodeWithContentDescription(description)
                    .assertIsDisplayed()
                    .assertWidthIsEqualTo(48.dp)
                    .assertHeightIsEqualTo(48.dp)
                    .performClick()
            }
            assertEquals(listOf("add", "edit", "share", "delete"), clicked)
        }
    }

    @Test
    fun `menu de playlist compartida ofrece dejar de compartir`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        MobilePlaylistActionsRow(
                            sharedReadonly = true,
                            onAddTrack = {},
                            onEdit = {},
                            onShare = {},
                            onDelete = {}
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Dejar de compartir").assertIsDisplayed()
        }
    }

    @Test
    fun `menu de fila abre cola y agregar a playlist`() {
        var queued = 0
        var added = 0
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        MobileTrackOverflowMenu(
                            trackTitle = "Tema",
                            onAddToQueue = { queued++ },
                            onAddToPlaylist = { added++ }
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Opciones de Tema").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Agregar a la cola")
                .assertIsDisplayed()
                .performClick()
            composeRule.waitForIdle()
            assertEquals(1, queued)

            composeRule.onNodeWithContentDescription("Opciones de Tema").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Agregar a playlist")
                .assertIsDisplayed()
                .performClick()
            composeRule.waitForIdle()
            assertEquals(1, added)
        }
    }
}
