package com.gincz.telegrambot.controller;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;

/**
 * Short on-demand audio recorder (AAC in MP4 container).
 * Used only for explicit, authorized Telegram commands; the foreground
 * service notification reflects the recording state while active.
 */
public class AudioRecorder {
    private static final String TAG = "GIN-AudioRecorder";

    public static File record(Context context, int seconds) throws Exception {
        File dir = context.getExternalCacheDir();
        if (dir == null) dir = context.getCacheDir();
        File media = new File(dir, "capture");
        if (!media.exists()) media.mkdirs();
        File output = new File(media, "audio_" + System.currentTimeMillis() + ".m4a");

        MediaRecorder recorder = new MediaRecorder();
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(64000);
            recorder.setAudioSamplingRate(44100);
            recorder.setOutputFile(output.getAbsolutePath());
            recorder.prepare();
            recorder.start();

            SystemClock.sleep(Math.max(1, seconds) * 1000L);

            recorder.stop();
            recorder.reset();
        } finally {
            try { recorder.release(); } catch (Exception ignored) {}
        }

        if (!output.exists() || output.length() < 512) {
            throw new RuntimeException("Файл записи пуст (микрофон занят другим приложением?)");
        }
        Log.i(TAG, "Audio recorded: " + output.getAbsolutePath() + " (" + output.length() + " bytes)");
        return output;
    }
}
