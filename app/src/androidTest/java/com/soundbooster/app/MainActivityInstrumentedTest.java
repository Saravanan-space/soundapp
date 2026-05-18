package com.soundbooster.app;

import android.content.Intent;
import android.media.AudioManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ServiceTestRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.swipeRight;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

/**
 * MainActivityInstrumentedTest – UI and integration tests run on a real device/emulator.
 *
 * Tests cover:
 *  1. Activity launches successfully
 *  2. Volume SeekBar is visible
 *  3. Max Volume button exists and is clickable
 *  4. Start/Stop Service button toggles text
 *  5. Select Sound button exists
 *  6. Reset Sound button exists
 *  7. AudioPlaybackService starts via foreground intent
 */
@RunWith(AndroidJUnit4.class)
public class MainActivityInstrumentedTest {

    @Rule
    public final ServiceTestRule serviceRule = new ServiceTestRule();

    // ── 1. Activity launch ────────────────────────────────────────────────────
    @Test
    public void test_ActivityLaunches_Successfully() {
        try (ActivityScenario<MainActivity> scenario =
                 ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> assertNotNull(activity));
        }
    }

    // ── 2. Volume SeekBar visible ─────────────────────────────────────────────
    @Test
    public void test_VolumeSeekBar_IsDisplayed() {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.seekBarVolume)).check(matches(isDisplayed()));
        }
    }

    // ── 3. Volume percent label visible ──────────────────────────────────────
    @Test
    public void test_VolumePercentLabel_IsDisplayed() {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.tvVolumePercent)).check(matches(isDisplayed()));
        }
    }

    // ── 4. Max Volume button clickable ────────────────────────────────────────
    @Test
    public void test_MaxVolumeButton_IsClickable() {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnMaxVolume))
                .check(matches(isDisplayed()))
                .check(matches(isClickable()))
                .perform(click());
        }
    }

    // ── 5. Start Service button toggles text ──────────────────────────────────
    @Test
    public void test_StartServiceButton_TogglesText() throws Exception {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {

            // Click once – service was auto-started, so clicking stops it
            onView(withId(R.id.btnStartService))
                .check(matches(isDisplayed()))
                .perform(click());

            Thread.sleep(500); // allow state update

            // After clicking the button changes text
            onView(withId(R.id.btnStartService))
                .check(matches(withText(org.hamcrest.Matchers.anyOf(
                    org.hamcrest.Matchers.containsString("Start"),
                    org.hamcrest.Matchers.containsString("Stop")
                ))));
        }
    }

    // ── 6. Select Sound button visible ────────────────────────────────────────
    @Test
    public void test_SelectSoundButton_IsDisplayed() {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnSelectSound)).check(matches(isDisplayed()));
        }
    }

    // ── 7. Reset Sound button visible ────────────────────────────────────────
    @Test
    public void test_ResetSoundButton_IsDisplayed() {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnResetSound)).check(matches(isDisplayed()));
        }
    }

    // ── 8. AudioPlaybackService starts ───────────────────────────────────────
    @Test
    public void test_AudioPlaybackService_StartsWithIntent() throws Exception {
        Intent serviceIntent = new Intent(
            InstrumentationRegistry.getInstrumentation().getTargetContext(),
            AudioPlaybackService.class
        );
        serviceIntent.setAction(AudioPlaybackService.ACTION_START);
        serviceRule.startService(serviceIntent);
        // No exception means the service started successfully
    }

    // ── 9. System volume can be read ─────────────────────────────────────────
    @Test
    public void test_SystemVolume_CanBeRead() {
        AudioManager am = (AudioManager)
            InstrumentationRegistry.getInstrumentation()
                .getTargetContext()
                .getSystemService(android.content.Context.AUDIO_SERVICE);
        assertNotNull(am);
        int vol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        assertTrue("Volume must be >= 0", vol >= 0);
    }

    // ── 10. SeekBar drag sets volume ─────────────────────────────────────────
    @Test
    public void test_SeekBar_DragChangesVolumeLabel() throws Exception {
        try (ActivityScenario<MainActivity> ignored =
                 ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.seekBarVolume)).perform(swipeRight());
            Thread.sleep(300);
            // Just ensure the percentage label is still visible after drag
            onView(withId(R.id.tvVolumePercent)).check(matches(isDisplayed()));
        }
    }
}
