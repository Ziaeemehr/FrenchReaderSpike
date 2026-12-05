package com.ziaee.frenchreader.ui

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ziaee.frenchreader.R
import com.ziaee.frenchreader.ui.theme.FrenchReaderTheme
import com.ziaee.frenchreader.ui.theme.ThemeMode
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ZabankhanAnnouncementTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    @Before @After
    fun clearNotice() {
        check(context.packageName.endsWith(".debug"))
        context.getSharedPreferences(ANNOUNCEMENT_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun dismissalSurvivesRecreationAndSettingsCanReopen() {
        val generation = mutableIntStateOf(0)
        compose.setContent {
            FrenchReaderTheme(ThemeMode.LIGHT) {
                key(generation.intValue) {
                    ZabankhanAnnouncementHost { Text("update-check-ready") }
                    ZabankhanAnnouncementEntry()
                }
            }
        }
        compose.onNodeWithText("update-check-ready").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.zabankhan_close)).performClick()
        compose.onNodeWithText("update-check-ready").assertExists()
        compose.runOnIdle { generation.intValue++ }
        compose.onNodeWithText(text(R.string.zabankhan_close)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.zabankhan_title)).performClick()
        compose.onNodeWithText(text(R.string.zabankhan_download)).assertExists()
        compose.onNodeWithText(text(R.string.zabankhan_dictionary_download)).assertExists()
        compose.onNodeWithText(text(R.string.zabankhan_migration_steps)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.zabankhan_migration_title)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.zabankhan_migration_steps)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.zabankhan_migration_hide)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.zabankhan_migration_steps)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.zabankhan_close)).performClick()
        compose.onNodeWithText("update-check-ready").assertExists()
    }
}
