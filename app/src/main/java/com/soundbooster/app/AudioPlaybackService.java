package com.soundbooster.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.IOException;

/**
 * AudioPlaybackService – Foreground service that plays audio.
 *
 * Behaviour:
 *  • Starts as a foreground service with a persistent notification.
 *  • Plays the bundled /res/raw/default_sound.mp3 (or a user-selected URI).
 *  • Automatically stops after PLAY_DURATION_MS (10 000 ms) and restarts if
 *    ACTION_START is sent again.
 *  • stopWithTask=false in the manifest means Android will NOT kill this
 *    service when the user swipes the app away.
 *  • Uses WakeLock so the CPU stays alive during playback.
 *  • Requests audio focus before playing; abandons it on stop.
 */
public class AudioPlaybackService extends Service {

    // ─────────────────────── public constants ────────────────────────────────
    public static final String ACTION_START      = "com.soundbooster.ACTION_START";
    public static final String ACTION_STOP       = "com.soundbooster.ACTION_STOP";
    public static final String EXTRA_CUSTOM_URI  = "extra_custom_uri";

    // ─────────────────────── private constants ────────────────────────────────
    private static final String TAG              = "AudioPlaybackService";
    private static final String CHANNEL_ID       = "sound_booster_channel";
    private static final int    NOTIFICATION_ID  = 1001;
    private static final long   PLAY_DURATION_MS = 10_000L; // 10 seconds

    // ─────────────────────── fields ──────────────────────────────────────────
    private MediaPlayer         mediaPlayer;
    private AudioManager        audioManager;
    private PowerManager.WakeLock wakeLock;
    private AudioFocusRequest   focusRequest;          // API 26+
    private boolean             hasFocus     = false;
    private String              customUriStr = null;

    private final Handler  stopHandler    = new Handler(Looper.getMainLooper());
    private final Runnable stopRunnable   = this::stopSelf;          // auto-stop after 10 s

    // ─────────────────────── AudioManager focus listener ─────────────────────
    private final AudioManager.OnAudioFocusChangeListener focusListener = focusChange -> {
        switch (focusChange) {
            case AudioManager.AUDIOFOCUS_LOSS:
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                pausePlayback();
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                resumePlayback();
                break;
        }
    };

    // ─────────────────────── lifecycle ───────────────────────────────────────
    @Override
    public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        acquireWakeLock();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            // Restarted by system after process death → resume playback
            startForegroundNotification();
            startPlayback(customUriStr);
            return START_STICKY;
        }

        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Default: ACTION_START
        customUriStr = intent.getStringExtra(EXTRA_CUSTOM_URI);
        startForegroundNotification();
        startPlayback(customUriStr);

        // Schedule automatic stop after PLAY_DURATION_MS
        stopHandler.removeCallbacks(stopRunnable);
        stopHandler.postDelayed(stopRunnable, PLAY_DURATION_MS);

        return START_STICKY; // survive kills; re-deliver last intent
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopHandler.removeCallbacks(stopRunnable);
        releaseMediaPlayer();
        abandonAudioFocus();
        releaseWakeLock();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // Not a bound service
    }

    // ─────────────────────── playback helpers ────────────────────────────────
    private void startPlayback(String uriStr) {
        releaseMediaPlayer();

        if (!requestAudioFocus()) {
            Log.w(TAG, "Could not get audio focus; aborting playback");
            return;
        }

        // Boost to max volume before playing
        int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0);

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            );

            if (uriStr != null) {
                mediaPlayer.setDataSource(getApplicationContext(), Uri.parse(uriStr));
            } else {
                // Use bundled default sound from /res/raw/default_sound
                Uri rawUri = Uri.parse(
                    "android.resource://" + getPackageName() + "/" + R.raw.default_sound
                );
                mediaPlayer.setDataSource(getApplicationContext(), rawUri);
            }

            mediaPlayer.setLooping(false);
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "MediaPlayer error: what=" + what + " extra=" + extra);
                stopSelf();
                return true;
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                Log.d(TAG, "Playback complete");
                stopSelf();
            });

            mediaPlayer.prepareAsync();
            mediaPlayer.setOnPreparedListener(MediaPlayer::start);

        } catch (IOException | IllegalArgumentException e) {
            Log.e(TAG, "Failed to set data source", e);
            stopSelf();
        }
    }

    private void pausePlayback() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
        }
    }

    private void resumePlayback() {
        if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
            mediaPlayer.start();
        }
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
            } catch (IllegalStateException ignored) { }
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    // ─────────────────────── audio focus ─────────────────────────────────────
    private boolean requestAudioFocus() {
        int result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .setAcceptsDelayedFocusGain(true)
                .build();
            result = audioManager.requestAudioFocus(focusRequest);
        } else {
            //noinspection deprecation
            result = audioManager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            );
        }
        hasFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        return hasFocus;
    }

    private void abandonAudioFocus() {
        if (!hasFocus) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
        } else {
            //noinspection deprecation
            audioManager.abandonAudioFocus(focusListener);
        }
        hasFocus = false;
    }

    // ─────────────────────── WakeLock ─────────────────────────────────────────
    private void acquireWakeLock() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SoundBooster::PlaybackLock");
        wakeLock.acquire(PLAY_DURATION_MS + 5_000L); // auto-release after play + buffer
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
            wakeLock = null;
        }
    }

    // ─────────────────────── notification ────────────────────────────────────
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Sound Booster Playback",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Controls audio playback in the background");
            channel.setSound(null, null);
            channel.enableVibration(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private void startForegroundNotification() {
        PendingIntent openApp = PendingIntent.getActivity(
            this, 0,
            new Intent(this, MainActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        // Stop action inside notification
        PendingIntent stopIntent = PendingIntent.getService(
            this, 1,
            new Intent(this, AudioPlaybackService.class).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🔊 Sound Booster")
            .setContentText("Playing audio in background…")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp)
            .addAction(R.drawable.ic_stop, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build();

        startForeground(NOTIFICATION_ID, notification);
    }
}
