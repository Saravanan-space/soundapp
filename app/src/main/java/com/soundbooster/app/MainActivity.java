package com.soundbooster.app;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.soundbooster.app.databinding.ActivityMainBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * MainActivity – Entry-point UI for Sound Booster.
 *
 * Features:
 *  • Set / boost device volume via AudioManager
 *  • Start/stop foreground playback service
 *  • Pick a custom MP3 from device storage
 *  • Live volume SeekBar that stays in sync with system changes
 */
public class MainActivity extends AppCompatActivity {

    // ─────────────────────────────── constants ────────────────────────────────
    private static final int PERM_REQUEST_CODE   = 101;
    private static final String PREFS_NAME       = "SoundBoosterPrefs";
    private static final String KEY_CUSTOM_URI   = "custom_audio_uri";
    private static final long   VIBRATE_SHORT_MS = 50;

    // ─────────────────────────────── fields ───────────────────────────────────
    private ActivityMainBinding binding;
    private AudioManager        audioManager;
    private SharedPreferences   prefs;
    private boolean             serviceRunning = false;

    /** Polls system volume every 500 ms and keeps SeekBar in sync */
    private final Handler  volumePollHandler = new Handler(Looper.getMainLooper());
    private final Runnable volumePollRunnable = new Runnable() {
        @Override public void run() {
            syncSeekBarToSystem();
            volumePollHandler.postDelayed(this, 500);
        }
    };

    /** Launcher for picking a custom MP3 file */
    private final ActivityResultLauncher<String[]> filePicker =
        registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    // Persist read permission across reboots
                    getContentResolver().takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    );
                    prefs.edit().putString(KEY_CUSTOM_URI, uri.toString()).apply();
                    showToast("✅ Custom sound selected!");
                    updateCustomSoundLabel(uri.toString());
                }
            }
        );

    // ─────────────────────────────── lifecycle ────────────────────────────────
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs        = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        setupVolumeSeekBar();
        setupClickListeners();
        requestRequiredPermissions();
        restoreCustomSoundLabel();

        // Auto-start service on first launch (plays for 10 s)
        if (!isServiceRunning()) {
            startPlaybackService();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        volumePollHandler.post(volumePollRunnable);
        refreshServiceState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        volumePollHandler.removeCallbacks(volumePollRunnable);
    }

    // ─────────────────────────────── setup ────────────────────────────────────
    private void setupVolumeSeekBar() {
        int maxVol     = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);

        binding.seekBarVolume.setMax(maxVol);
        binding.seekBarVolume.setProgress(currentVol);
        updateVolumeLabel(currentVol, maxVol);

        binding.seekBarVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                    updateVolumeLabel(progress, seekBar.getMax());
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { vibrate(); }
            @Override public void onStopTrackingTouch(SeekBar seekBar)  { }
        });
    }

    private void setupClickListeners() {
        // ── MAX VOLUME button ──────────────────────────────────────────────────
        binding.btnMaxVolume.setOnClickListener(v -> {
            animateButton(v);
            vibrate();
            setMaxVolume();
        });

        // ── START SERVICE button ───────────────────────────────────────────────
        binding.btnStartService.setOnClickListener(v -> {
            animateButton(v);
            vibrate();
            if (serviceRunning) {
                stopPlaybackService();
            } else {
                startPlaybackService();
            }
        });

        // ── SELECT SOUND button ────────────────────────────────────────────────
        binding.btnSelectSound.setOnClickListener(v -> {
            animateButton(v);
            pickCustomSound();
        });

        // ── RESET SOUND button ─────────────────────────────────────────────────
        binding.btnResetSound.setOnClickListener(v -> {
            animateButton(v);
            prefs.edit().remove(KEY_CUSTOM_URI).apply();
            updateCustomSoundLabel(null);
            showToast("🔄 Reset to default sound");
        });
    }

    // ─────────────────────────────── volume logic ────────────────────────────
    /**
     * Sets STREAM_MUSIC to hardware maximum.
     * On Android 6+ also requests Do-Not-Disturb bypass for full access.
     */
    private void setMaxVolume() {
        try {
            // Request DND / special volume access if available
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!audioManager.isVolumeFixed()) {
                    int flags = AudioManager.FLAG_SHOW_UI | AudioManager.FLAG_PLAY_SOUND;
                    int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, flags);
                }
            } else {
                int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol,
                    AudioManager.FLAG_SHOW_UI);
            }

            syncSeekBarToSystem();
            binding.btnMaxVolume.setText("🔊 MAX VOLUME SET!");
            new Handler(Looper.getMainLooper()).postDelayed(
                () -> binding.btnMaxVolume.setText("🔊 Maximize Volume"), 2000
            );
        } catch (SecurityException e) {
            showToast("⚠️ Need DND permission – opening settings…");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            }
        }
    }

    private void syncSeekBarToSystem() {
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max     = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        binding.seekBarVolume.setProgress(current);
        updateVolumeLabel(current, max);
    }

    private void updateVolumeLabel(int current, int max) {
        int percent = max > 0 ? (int) ((current / (float) max) * 100) : 0;
        binding.tvVolumePercent.setText(percent + "%");
        binding.tvVolumeLevel.setText(current + " / " + max);
    }

    // ─────────────────────────────── service control ─────────────────────────
    private void startPlaybackService() {
        Intent intent = new Intent(this, AudioPlaybackService.class);
        String customUri = prefs.getString(KEY_CUSTOM_URI, null);
        if (customUri != null) {
            intent.putExtra(AudioPlaybackService.EXTRA_CUSTOM_URI, customUri);
        }
        intent.setAction(AudioPlaybackService.ACTION_START);
        ContextCompat.startForegroundService(this, intent);
        serviceRunning = true;
        updateServiceButton();
        showToast("▶ Playback service started");
    }

    private void stopPlaybackService() {
        Intent intent = new Intent(this, AudioPlaybackService.class);
        intent.setAction(AudioPlaybackService.ACTION_STOP);
        startService(intent);
        serviceRunning = false;
        updateServiceButton();
        showToast("⏹ Playback service stopped");
    }

    private boolean isServiceRunning() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        for (ActivityManager.RunningServiceInfo svc : am.getRunningServices(Integer.MAX_VALUE)) {
            if (AudioPlaybackService.class.getName().equals(svc.service.getClassName())) {
                return true;
            }
        }
        return false;
    }

    private void refreshServiceState() {
        serviceRunning = isServiceRunning();
        updateServiceButton();
    }

    private void updateServiceButton() {
        if (serviceRunning) {
            binding.btnStartService.setText("⏹ Stop Service");
            binding.statusDot.setBackgroundResource(R.drawable.dot_active);
            binding.tvServiceStatus.setText("Service: RUNNING");
        } else {
            binding.btnStartService.setText("▶ Start Service");
            binding.statusDot.setBackgroundResource(R.drawable.dot_inactive);
            binding.tvServiceStatus.setText("Service: STOPPED");
        }
    }

    // ─────────────────────────────── sound picker ────────────────────────────
    private void pickCustomSound() {
        if (!checkStoragePermission()) {
            requestStoragePermission();
            return;
        }
        filePicker.launch(new String[]{"audio/*"});
    }

    private void updateCustomSoundLabel(String uri) {
        if (uri == null) {
            binding.tvCustomSound.setText("Using: Default sound (res/raw)");
        } else {
            String name = Uri.parse(uri).getLastPathSegment();
            binding.tvCustomSound.setText("Using: " + (name != null ? name : "Custom file"));
        }
    }

    private void restoreCustomSoundLabel() {
        updateCustomSoundLabel(prefs.getString(KEY_CUSTOM_URI, null));
    }

    // ─────────────────────────────── permissions ─────────────────────────────
    private void requestRequiredPermissions() {
        List<String> needed = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!isGranted(Manifest.permission.POST_NOTIFICATIONS))
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
            if (!isGranted(Manifest.permission.READ_MEDIA_AUDIO))
                needed.add(Manifest.permission.READ_MEDIA_AUDIO);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!isGranted(Manifest.permission.READ_EXTERNAL_STORAGE))
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }

        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                needed.toArray(new String[0]),
                PERM_REQUEST_CODE
            );
        }
    }

    private boolean checkStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return isGranted(Manifest.permission.READ_MEDIA_AUDIO);
        }
        return isGranted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.READ_MEDIA_AUDIO}, PERM_REQUEST_CODE);
        } else {
            ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, PERM_REQUEST_CODE);
        }
    }

    private boolean isGranted(String perm) {
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERM_REQUEST_CODE) {
            for (int i = 0; i < permissions.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    showToast("⚠️ Permission denied: " + permissions[i]);
                }
            }
        }
    }

    // ─────────────────────────────── helpers ─────────────────────────────────
    private void animateButton(View v) {
        v.startAnimation(AnimationUtils.loadAnimation(this, R.anim.button_press));
    }

    private void vibrate() {
        Vibrator vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vib == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createOneShot(VIBRATE_SHORT_MS,
                VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vib.vibrate(VIBRATE_SHORT_MS);
        }
    }

    private void showToast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
