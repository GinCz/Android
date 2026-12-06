package com.gincz.telegrambot.controller;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

/**
 * Native Camera1 API bridge for on-demand photo / video capture and torch control.
 *
 * Every capture session runs on its own HandlerThread with a Looper, because the
 * legacy Camera callbacks are delivered on the looper of the calling thread.
 * Capture is only ever triggered by an explicit, authorized Telegram command and
 * the foreground service notification reports the active capture state.
 */
public class RemoteCamera {
    private static final String TAG = "GIN-RemoteCamera";

    private static Camera torchCamera;
    private static boolean torchEnabled;
    private static boolean captureInProgress;

    private static synchronized boolean beginCapture() {
        if (captureInProgress) return false;
        captureInProgress = true;
        return true;
    }

    private static synchronized void endCapture() {
        captureInProgress = false;
    }

    /**
     * Opens a camera with retries. "Fail to connect to camera service" is common on
     * older MediaTek devices when the camera was just released (torch, previous clip)
     * or when another process still holds it, so we free our own handle first and
     * retry a few times with a growing delay.
     */
    private static Camera openCameraWithRetry(int preferredId) {
        Exception last = null;
        int[] order = buildCameraOrder(preferredId);
        for (int attempt = 0; attempt < 4; attempt++) {
            for (int cameraId : order) {
                try {
                    Camera camera = Camera.open(cameraId);
                    if (camera != null) return camera;
                } catch (Exception e) {
                    last = e;
                    Log.w(TAG, "Camera.open(" + cameraId + ") attempt " + (attempt + 1)
                            + " failed: " + e.getMessage());
                }
            }
            releaseAll();
            SystemClock.sleep(400L * (attempt + 1));
        }
        String reason = last != null ? last.getMessage() : "неизвестная ошибка";
        throw new RuntimeException(reason + ". Камера занята другим приложением " +
                "или не отвечает — закройте приложения с камерой и повторите");
    }

    private static int[] buildCameraOrder(int preferredId) {
        int count = 0;
        try {
            count = Camera.getNumberOfCameras();
        } catch (Exception ignored) {}
        if (count <= 0) {
            return preferredId >= 0 ? new int[]{preferredId} : new int[0];
        }
        int[] order = new int[count];
        int index = 0;
        if (preferredId >= 0 && preferredId < count) {
            order[index++] = preferredId;
        }
        for (int id = 0; id < count; id++) {
            if (id == preferredId) continue;
            order[index++] = id;
        }
        return order;
    }

    public interface PhotoCallback {
        void onPhoto(File file, String error);
    }

    public interface VideoCallback {
        void onVideo(File file, String error);
    }

    public static boolean isTorchEnabled() {
        return torchEnabled;
    }

    public static int findCameraId(boolean front) {
        try {
            int count = Camera.getNumberOfCameras();
            Camera.CameraInfo info = new Camera.CameraInfo();
            int wanted = front ? Camera.CameraInfo.CAMERA_FACING_FRONT
                    : Camera.CameraInfo.CAMERA_FACING_BACK;
            for (int i = 0; i < count; i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == wanted) return i;
            }
            return count > 0 ? 0 : -1;
        } catch (Exception e) {
            Log.e(TAG, "findCameraId failed: " + e.getMessage());
            return -1;
        }
    }

    private static File outputFile(Context context, String prefix, String suffix) {
        File dir = context.getExternalCacheDir();
        if (dir == null) dir = context.getCacheDir();
        File media = new File(dir, "capture");
        if (!media.exists()) media.mkdirs();
        return new File(media, prefix + System.currentTimeMillis() + suffix);
    }

    private static Camera.Size choosePhotoSize(List<Camera.Size> sizes) {
        if (sizes == null || sizes.isEmpty()) return null;
        Camera.Size best = null;
        for (Camera.Size s : sizes) {
            long px = (long) s.width * s.height;
            if (s.width <= 1600 && s.height <= 1200) {
                if (best == null || px > (long) best.width * best.height) best = s;
            }
        }
        if (best != null) return best;
        for (Camera.Size s : sizes) {
            if (best == null || (long) s.width * s.height < (long) best.width * best.height) {
                best = s;
            }
        }
        return best;
    }

    /** Captures a single JPEG frame. */
    public static void capturePhoto(final Context context, final boolean front,
                                    final PhotoCallback callback) {
        if (!beginCapture()) {
            callback.onPhoto(null, "Уже выполняется съёмка — дождитесь её завершения");
            return;
        }
        releaseAll();
        final HandlerThread thread = new HandlerThread("GIN-PhotoThread");
        thread.start();
        new Handler(thread.getLooper()).post(new Runnable() {
            @Override
            public void run() {
                Camera camera = null;
                SurfaceTexture dummy = null;
                final java.util.concurrent.atomic.AtomicBoolean finished =
                        new java.util.concurrent.atomic.AtomicBoolean(false);
                final Handler handler = new Handler(thread.getLooper());
                final Runnable watchdog = new Runnable() {
                    @Override
                    public void run() {
                        if (finished.compareAndSet(false, true)) {
                            releaseAll();
                            endCapture();
                            callback.onPhoto(null, "Камера не ответила за 12 секунд. " +
                                    "Закройте другие приложения, использующие камеру, и повторите");
                            thread.quitSafely();
                        }
                    }
                };
                try {
                    int cameraId = findCameraId(front);
                    if (cameraId < 0) throw new RuntimeException("Камера не найдена на устройстве");

                    camera = openCameraWithRetry(cameraId);
                    Camera.Parameters params = camera.getParameters();
                    params.setPictureFormat(ImageFormat.JPEG);
                    Camera.Size size = choosePhotoSize(params.getSupportedPictureSizes());
                    if (size != null) params.setPictureSize(size.width, size.height);
                    params.setJpegQuality(85);
                    try {
                        List<String> flashModes = params.getSupportedFlashModes();
                        if (flashModes != null && flashModes.contains(Camera.Parameters.FLASH_MODE_OFF)) {
                            params.setFlashMode(Camera.Parameters.FLASH_MODE_OFF);
                        }
                    } catch (Exception ignored) {}
                    camera.setParameters(params);

                    dummy = new SurfaceTexture(10);
                    camera.setPreviewTexture(dummy);
                    camera.startPreview();
                    SystemClock.sleep(900);

                    final Camera activeCamera = camera;
                    final SurfaceTexture activeDummy = dummy;
                    final HandlerThread activeThread = thread;

                    handler.postDelayed(watchdog, 12000L);
                    camera.takePicture(null, null, new Camera.PictureCallback() {
                        @Override
                        public void onPictureTaken(byte[] data, Camera cam) {
                            if (!finished.compareAndSet(false, true)) return;
                            handler.removeCallbacks(watchdog);
                            File file = null;
                            String error = null;
                            try {
                                file = outputFile(context, "photo_", ".jpg");
                                FileOutputStream fos = new FileOutputStream(file);
                                fos.write(data);
                                fos.flush();
                                fos.close();
                            } catch (Exception e) {
                                error = "Ошибка сохранения снимка: " + e.getMessage();
                                Log.e(TAG, error);
                            }
                            try { activeCamera.stopPreview(); } catch (Exception ignored) {}
                            try { activeCamera.release(); } catch (Exception ignored) {}
                            try { activeDummy.release(); } catch (Exception ignored) {}
                            endCapture();
                            callback.onPhoto(error == null ? file : null, error);
                            activeThread.quitSafely();
                        }
                    });
                } catch (final Exception e) {
                    Log.e(TAG, "capturePhoto failed: " + e.getMessage());
                    if (!finished.compareAndSet(false, true)) return;
                    handler.removeCallbacks(watchdog);
                    if (camera != null) {
                        try { camera.stopPreview(); } catch (Exception ignored) {}
                        try { camera.release(); } catch (Exception ignored) {}
                    }
                    if (dummy != null) {
                        try { dummy.release(); } catch (Exception ignored) {}
                    }
                    endCapture();
                    callback.onPhoto(null, "Не удалось сделать снимок: " + e.getMessage());
                    thread.quitSafely();
                }
            }
        });
    }

    /** Records a short MP4 clip with audio track. */
    public static void recordVideo(final Context context, final boolean front,
                                   final int seconds, final VideoCallback callback) {
        if (!beginCapture()) {
            callback.onVideo(null, "Уже выполняется съёмка — дождитесь её завершения");
            return;
        }
        releaseAll();
        final HandlerThread thread = new HandlerThread("GIN-VideoThread");
        thread.start();
        new Handler(thread.getLooper()).post(new Runnable() {
            @Override
            public void run() {
                Camera camera = null;
                MediaRecorder recorder = null;
                SurfaceTexture dummy = null;
                File output = null;
                String error = null;
                try {
                    int cameraId = findCameraId(front);
                    if (cameraId < 0) throw new RuntimeException("Камера не найдена на устройстве");

                    output = outputFile(context, "video_", ".mp4");
                    camera = openCameraWithRetry(cameraId);

                    Camera.Parameters params = camera.getParameters();
                    try {
                        params.setFlashMode(Camera.Parameters.FLASH_MODE_OFF);
                        camera.setParameters(params);
                    } catch (Exception ignored) {}

                    dummy = new SurfaceTexture(11);
                    camera.setPreviewTexture(dummy);
                    camera.startPreview();
                    SystemClock.sleep(600);

                    camera.unlock();

                    recorder = new MediaRecorder();
                    recorder.setCamera(camera);
                    recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                    recorder.setVideoSource(MediaRecorder.VideoSource.CAMERA);

                    boolean profileApplied = false;
                    try {
                        if (CamcorderProfile.hasProfile(cameraId, CamcorderProfile.QUALITY_LOW)) {
                            CamcorderProfile profile =
                                    CamcorderProfile.get(cameraId, CamcorderProfile.QUALITY_LOW);
                            recorder.setProfile(profile);
                            profileApplied = true;
                        }
                    } catch (Exception ignored) {}

                    if (!profileApplied) {
                        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                        recorder.setVideoFrameRate(20);
                        recorder.setVideoEncodingBitRate(900000);
                        recorder.setAudioEncodingBitRate(64000);
                        recorder.setAudioSamplingRate(44100);
                    }

                    recorder.setOutputFile(output.getAbsolutePath());
                    recorder.prepare();
                    recorder.start();

                    SystemClock.sleep(Math.max(1, seconds) * 1000L);

                    try {
                        recorder.stop();
                    } catch (Exception stopError) {
                        // Some devices throw when the clip is very short but still
                        // leave a valid file behind, so fall through to the size check.
                        Log.w(TAG, "recorder.stop() warning: " + stopError.getMessage());
                    }
                    try { recorder.reset(); } catch (Exception ignored) {}
                    try { recorder.release(); } catch (Exception ignored) {}
                    recorder = null;

                    camera.lock();
                    camera.stopPreview();
                    camera.release();
                    camera = null;

                    if (output == null || !output.exists() || output.length() < 1024) {
                        error = "Файл видео пуст (камера занята другим приложением?)";
                    }
                } catch (Exception e) {
                    error = "Ошибка видеозаписи: " + e.getMessage();
                    Log.e(TAG, "recordVideo failed: " + error);
                    if (recorder != null) {
                        try { recorder.reset(); } catch (Exception ignored) {}
                        try { recorder.release(); } catch (Exception ignored) {}
                    }
                    if (camera != null) {
                        try { camera.lock(); } catch (Exception ignored) {}
                        try { camera.stopPreview(); } catch (Exception ignored) {}
                        try { camera.release(); } catch (Exception ignored) {}
                    }
                } finally {
                    if (dummy != null) {
                        try { dummy.release(); } catch (Exception ignored) {}
                    }
                    endCapture();
                    callback.onVideo(error == null ? output : null, error);
                    thread.quitSafely();
                }
            }
        });
    }

    /** Turns the rear LED flashlight on or off. */
    public static synchronized boolean setTorch(boolean enabled) {
        try {
            if (enabled) {
                if (captureInProgress) return false;
                if (torchCamera != null) {
                    torchEnabled = true;
                    return true;
                }
                int cameraId = findCameraId(false);
                if (cameraId < 0) return false;
                Camera camera = openCameraWithRetry(cameraId);
                Camera.Parameters params = camera.getParameters();
                params.setFlashMode(Camera.Parameters.FLASH_MODE_TORCH);
                camera.setParameters(params);
                camera.startPreview();
                torchCamera = camera;
                torchEnabled = true;
                return true;
            } else {
                if (torchCamera != null) {
                    try { torchCamera.stopPreview(); } catch (Exception ignored) {}
                    try { torchCamera.release(); } catch (Exception ignored) {}
                    torchCamera = null;
                }
                torchEnabled = false;
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "setTorch failed: " + e.getMessage());
            torchEnabled = false;
            return false;
        }
    }

    /** Releases the torch camera if it is still held (called when the service stops). */
    public static synchronized void releaseAll() {
        if (torchCamera != null) {
            try { torchCamera.stopPreview(); } catch (Exception ignored) {}
            try { torchCamera.release(); } catch (Exception ignored) {}
            torchCamera = null;
        }
        torchEnabled = false;
    }
}
