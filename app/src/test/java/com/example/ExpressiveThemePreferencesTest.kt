package com.example

import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.AppTypography
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.withHighContrastMinimum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExpressiveThemePreferencesTest {

    @Test
    fun highContrastTypographyEnforces14SpMinimum() {
        val scaled = AppTypography.withHighContrastMinimum()
        assertTrue(scaled.bodySmall.fontSize >= 14.sp)
        assertTrue(scaled.labelLarge.fontSize >= 14.sp)
        assertTrue(scaled.labelMedium.fontSize >= 14.sp)
        assertTrue(scaled.labelSmall.fontSize >= 14.sp)
    }

    @Test
    fun appearanceSettingsPersistAcrossPreferenceWrites() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        ThemePreferences.setThemeMode(context, ThemeMode.DARK)
        ThemePreferences.setDynamicColorEnabled(context, true)
        ThemePreferences.setHighContrastEnabled(context, true)

        val current = ThemePreferences.settings.value
        assertEquals(ThemeMode.DARK, current.themeMode)
        assertEquals(true, current.dynamicColorEnabled)
        assertEquals(true, current.highContrastEnabled)
    }
}
