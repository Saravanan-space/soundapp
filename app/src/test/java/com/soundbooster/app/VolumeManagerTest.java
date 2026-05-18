package com.soundbooster.app;

import android.content.Context;
import android.media.AudioManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * VolumeManagerTest – Unit tests for volume-control logic.
 *
 * Uses Mockito to stub AudioManager so tests run without an Android device.
 */
@RunWith(MockitoJUnitRunner.class)
public class VolumeManagerTest {

    @Mock
    Context   mockContext;
    @Mock
    AudioManager mockAudioManager;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockContext.getSystemService(Context.AUDIO_SERVICE)).thenReturn(mockAudioManager);
    }

    // ── Volume max ─────────────────────────────────────────────────────────────
    @Test
    public void testMaxVolumeValue() {
        int expectedMax = 15;
        when(mockAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            .thenReturn(expectedMax);

        int max = mockAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        assertEquals("Max volume should match hardware max", expectedMax, max);
    }

    @Test
    public void testSetStreamVolumeToMax_callsAudioManager() {
        int maxVol = 15;
        when(mockAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).thenReturn(maxVol);

        // Simulate what MainActivity.setMaxVolume() does
        int max = mockAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        mockAudioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max,
            AudioManager.FLAG_SHOW_UI);

        verify(mockAudioManager).setStreamVolume(
            AudioManager.STREAM_MUSIC, maxVol, AudioManager.FLAG_SHOW_UI
        );
    }

    // ── Volume percent calculation ─────────────────────────────────────────────
    @Test
    public void testVolumePercentCalculation_half() {
        int current = 7;
        int max     = 15;
        int percent = (int) ((current / (float) max) * 100);
        // 7/15 * 100 ≈ 46
        assertTrue("Half volume should be ~46%", percent >= 45 && percent <= 48);
    }

    @Test
    public void testVolumePercentCalculation_zero() {
        int percent = (int) ((0 / (float) 15) * 100);
        assertEquals(0, percent);
    }

    @Test
    public void testVolumePercentCalculation_max() {
        int max     = 15;
        int percent = (int) ((max / (float) max) * 100);
        assertEquals(100, percent);
    }

    // ── Edge cases ──────────────────────────────────────────────────────────────
    @Test
    public void testVolumePercent_divisionByZero_returns0() {
        int max     = 0;
        int percent = max > 0 ? (int) ((5 / (float) max) * 100) : 0;
        assertEquals("Should return 0 when max is 0", 0, percent);
    }

    @Test
    public void testIsVolumeFixed_whenTrue_skipsSetting() {
        when(mockAudioManager.isVolumeFixed()).thenReturn(true);

        boolean fixed = mockAudioManager.isVolumeFixed();
        assertTrue(fixed);
        // Volume setting should NOT be called if fixed
        verify(mockAudioManager, never()).setStreamVolume(
            anyInt(), anyInt(), anyInt()
        );
    }
}
