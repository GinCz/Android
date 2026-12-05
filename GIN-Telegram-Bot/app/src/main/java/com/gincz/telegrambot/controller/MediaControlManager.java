package com.gincz.telegrambot.controller;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.KeyEvent;

/**
 * Native hardware media & volume controller.
 * Dispatches standard Android media key events to active players (YouTube, Spotify, System Player)
 * and controls system music stream volume without external libraries.
 */
public class MediaControlManager {
    private static MediaControlManager instance;
    private final Context context;
    private final AudioManager audioManager;

    private MediaControlManager(Context context) {
        this.context = context.getApplicationContext();
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public static synchronized MediaControlManager getInstance(Context context) {
        if (instance == null) {
            instance = new MediaControlManager(context);
        }
        return instance;
    }

    public boolean dispatchMediaKey(int keyCode) {
        if (audioManager == null) return false;
        long eventTime = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0);
        audioManager.dispatchMediaKeyEvent(down);
        KeyEvent up = new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0);
        audioManager.dispatchMediaKeyEvent(up);
        return true;
    }

    public boolean play() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
    }

    public boolean pause() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
    }

    public boolean togglePlayPause() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    public boolean next() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    public boolean previous() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    public boolean stop() {
        return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_STOP);
    }

    public int volumeUp() {
        if (audioManager == null) return 0;
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
        return getCurrentVolumePercent();
    }

    public int volumeDown() {
        if (audioManager == null) return 0;
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
        return getCurrentVolumePercent();
    }

    public int setVolumePercent(int percent) {
        if (audioManager == null) return 0;
        if (percent < 0) percent = 0;
        if (percent > 100) percent = 100;
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int index = Math.round((percent / 100.0f) * max);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, AudioManager.FLAG_SHOW_UI);
        return getCurrentVolumePercent();
    }

    public int getCurrentVolumePercent() {
        if (audioManager == null) return 0;
        int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) return 0;
        return (int) Math.round(((double) cur / max) * 100);
    }

    public String getVolumeStatus() {
        if (audioManager == null) return "Недоступно";
        int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int pct = getCurrentVolumePercent();
        return pct + "% (" + cur + "/" + max + ")";
    }

    /**
     * Plays a short audible alarm tone so the owner can locate the device nearby.
     */
    public void playFindPhoneBeep() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                ToneGenerator tg = null;
                try {
                    tg = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
                    for (int i = 0; i < 4; i++) {
                        tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400);
                        SystemClock.sleep(550);
                    }
                } catch (Exception ignored) {
                } finally {
                    if (tg != null) {
                        try {
                            tg.release();
                        } catch (Exception ignored) {}
                    }
                }
            }
        }).start();
    }
}
