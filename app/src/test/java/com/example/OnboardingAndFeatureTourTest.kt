package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.CoachMarkStep
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.OnboardingPreferencesStore
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.ui.components.CoachMarkAnchorState
import com.example.ui.components.CoachMarkSpotlightOverlay
import com.example.ui.components.LocalCoachMarkAnchors
import com.example.ui.components.OnboardingOverlay
import com.example.ui.components.WhatsNewBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnboardingAndFeatureTourTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createTestStore(testScope: TestScope, fileName: String = "onboarding_test.preferences_pb"): OnboardingPreferencesStore {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = testScope.backgroundScope,
            produceFile = { File(tempFolder.root, fileName) }
        )
        return OnboardingPreferencesStore(dataStore)
    }

    @Test
    fun onboardingFlag_defaultsFalse_persistsCompleteAndReset() = runTest(UnconfinedTestDispatcher()) {
        val store = createTestStore(this, "flag_test.preferences_pb")

        val initial = store.stateFlow.first()
        assertTrue(initial.loaded)
        assertFalse(initial.onboardingCompleted)
        assertEquals(0, initial.lastSeenVersionCode)
        assertTrue(initial.seenCoachMarkIds.isEmpty())

        store.completeOnboarding(currentVersionCode = 105)
        val afterComplete = store.stateFlow.first()
        assertTrue(afterComplete.onboardingCompleted)
        assertEquals(105, afterComplete.lastSeenVersionCode)

        store.resetOnboarding()
        val afterReset = store.stateFlow.first()
        assertFalse(afterReset.onboardingCompleted)
        // lastSeenVersionCode resets only if explicitly changed
        assertEquals(105, afterReset.lastSeenVersionCode)
    }

    @Test
    fun featureTour_freshInstallReturnsEmpty() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 0,
            currentVersionCode = 105,
            isFreshInstall = true
        )
        assertTrue(entries.isEmpty())

        val entriesEvenWithOldVersion = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 100,
            currentVersionCode = 105,
            isFreshInstall = true
        )
        assertTrue(entriesEvenWithOldVersion.isEmpty())
    }

    @Test
    fun featureTour_upgradeFrom103To105_returnsOnly104And105() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 103,
            currentVersionCode = 105,
            isFreshInstall = false
        )
        val versionCodes = entries.map { it.versionCode }
        assertEquals(listOf(105, 104), versionCodes)
        assertTrue(entries.any { it.id == "religious_days_redesign" })
        assertTrue(entries.any { it.id == "widget_quick_silence" })
        assertFalse(entries.any { it.versionCode == 103 })
    }

    @Test
    fun featureTour_upgradeFrom102To105_includes103Through105_newestFirst() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 102,
            currentVersionCode = 105,
            isFreshInstall = false
        )
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { it.versionCode in 103..105 })
        assertEquals(105, entries.first().versionCode)
        assertEquals(103, entries.last().versionCode)
    }

    @Test
    fun featureTour_sameVersionOrDowngrade_returnsEmpty() {
        assertTrue(
            FeatureTourCatalog.entriesForUpgrade(
                lastSeenVersionCode = 105,
                currentVersionCode = 105,
                isFreshInstall = false
            ).isEmpty()
        )
        assertTrue(
            FeatureTourCatalog.entriesForUpgrade(
                lastSeenVersionCode = 106,
                currentVersionCode = 105,
                isFreshInstall = false
            ).isEmpty()
        )
    }

    @Test
    fun coachMarks_shownOnceAndResettable() = runTest(UnconfinedTestDispatcher()) {
        val store = createTestStore(this, "coach_test.preferences_pb")

        val initial = store.stateFlow.first()
        val initialUnseen = FeatureTourCatalog.unseenHomeCoachMarks(initial.seenCoachMarkIds)
        assertEquals(4, initialUnseen.size)

        val firstId = initialUnseen.first().id
        store.markCoachMarkSeen(firstId)
        val afterOne = store.stateFlow.first()
        val remaining = FeatureTourCatalog.unseenHomeCoachMarks(afterOne.seenCoachMarkIds)
        assertEquals(3, remaining.size)
        assertFalse(remaining.any { it.id == firstId })

        store.markCoachMarksSeen(remaining.map { it.id })
        val afterAll = store.stateFlow.first()
        assertTrue(FeatureTourCatalog.unseenHomeCoachMarks(afterAll.seenCoachMarkIds).isEmpty())

        store.resetCoachMarks()
        val afterReset = store.stateFlow.first()
        assertEquals(4, FeatureTourCatalog.unseenHomeCoachMarks(afterReset.seenCoachMarkIds).size)
    }

    @Test
    fun onboardingOverlay_skipButtonInvokesOnFinished() {
        var finishedCalled = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                OnboardingOverlay(
                    onFinished = { finishedCalled = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("onboarding_overlay_root").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hoş Geldiniz").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue(finishedCalled)
    }

    @Test
    fun onboardingOverlay_navigatesFivePagesAndShowsStartButton() {
        var finishedCalled = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                OnboardingOverlay(
                    onFinished = { finishedCalled = true }
                )
            }
        }

        repeat(4) {
            composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
            composeTestRule.waitForIdle()
        }

        composeTestRule.onNodeWithText("Kur'an ve Dini Günler").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_start_button").assertIsDisplayed().performClick()
        assertTrue(finishedCalled)
    }

    @Test
    fun whatsNewBottomSheet_displaysFilteredEntriesAndInvokesTryCallback() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 103,
            currentVersionCode = 105,
            isFreshInstall = false
        )
        var selectedId: String? = null

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                WhatsNewBottomSheet(
                    entries = entries,
                    onTryFeature = { selectedId = it.id },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Yenilikler").assertIsDisplayed()
        composeTestRule.onNodeWithTag("whats_new_card_religious_days_redesign").assertIsDisplayed()
        composeTestRule.onNodeWithTag("whats_new_try_religious_days_redesign").performClick()
        assertEquals("religious_days_redesign", selectedId)
    }

    @Test
    fun settingsAbout_whatsNewAndReplayOnboardingEntriesInvokeCallbacks() {
        var whatsNewClicked = false
        var replayClicked = false

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                SettingsScreen(
                    alarmSettings = AlarmSettingsEntity(),
                    isIgnoringBattery = true,
                    onOpenDistrictPicker = {},
                    onOpenNotificationPanel = {},
                    onOpenSoundPicker = {},
                    onOpenSunriseAlarmPicker = {},
                    onOpenMosqueMode = {},
                    onOpenReligiousDays = {},
                    onOpenKuran = {},
                    onToggleAggressiveFajrAlarm = {},
                    onToggleForeground = {},
                    onRequestBattery = {},
                    onTestAlarm = {},
                    onTestNotification = {},
                    onReplayOnboarding = { replayClicked = true },
                    onOpenWhatsNew = { whatsNewClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_screen_root")
            .performScrollToNode(hasTestTag("settings_whats_new_row"))
        composeTestRule.onNodeWithTag("settings_whats_new_row")
            .assertIsDisplayed()
            .performClick()
        assertTrue(whatsNewClicked)

        composeTestRule.onNodeWithTag("settings_screen_root")
            .performScrollToNode(hasTestTag("settings_replay_onboarding_row"))
        composeTestRule.onNodeWithTag("settings_replay_onboarding_row")
            .assertIsDisplayed()
            .performClick()
        assertTrue(replayClicked)
    }

    @Test
    fun homeScreen_moreMenuCoachMarkScrollsBackToTopAndMeasuresVisibleBounds() {
        val anchors = CoachMarkAnchorState()
        val activeKey = mutableStateOf<String?>(FeatureTourCatalog.ANCHOR_ZIKIR_CARD)

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                CompositionLocalProvider(LocalCoachMarkAnchors provides anchors) {
                    HomeScreen(
                        today = null,
                        nextPrayerName = "İkindi",
                        nextPrayerTime = "16:30",
                        remainingSeconds = 3600L,
                        countdownProgress = 0.5f,
                        alarmSettings = AlarmSettingsEntity(),
                        isLoading = false,
                        onRefreshLocation = {},
                        onOpenDistrictPicker = {},
                        activeCoachMarkTargetKey = activeKey.value
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Step 2/4 scrolled down; now switch to step 3/4 targeting '...' menu button.
        composeTestRule.runOnIdle {
            activeKey.value = FeatureTourCatalog.ANCHOR_MORE_MENU
        }
        composeTestRule.waitForIdle()

        val moreMenuRect = anchors.get(FeatureTourCatalog.ANCHOR_MORE_MENU)
        assertTrue("Expected non-null bounds for more_menu_button", moreMenuRect != null)
        assertTrue("Expected more_menu_button to be visible at top (top=${moreMenuRect!!.top})", moreMenuRect.top >= 0f)
        assertFalse(anchors.isScrollingTarget)
        composeTestRule.onNodeWithTag("home_more_menu_button").assertIsDisplayed()
    }

    @Test
    fun coachMarkSpotlightOverlay_handlesOffscreenBoundsAndScrollingGracefully() {
        val anchors = CoachMarkAnchorState()
        val step = CoachMarkStep(
            id = "home_tip_edit_cards",
            targetKey = FeatureTourCatalog.ANCHOR_MORE_MENU,
            title = "Kartları Düzenle",
            message = "Sağ üstteki '...' menüsünden kartları düzenleyin."
        )

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                CompositionLocalProvider(LocalCoachMarkAnchors provides anchors) {
                    CoachMarkSpotlightOverlay(
                        step = step,
                        stepIndex = 2,
                        totalSteps = 4,
                        targetBounds = Rect(left = 300f, top = -120f, right = 348f, bottom = -72f),
                        onNext = {},
                        onDismissAll = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("coach_mark_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Kartları Düzenle").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 / 4").assertIsDisplayed()
    }
}
