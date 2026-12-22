package com.hihonor.screenrecorder.options;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.media.MediaCodecInfo.EncoderCapabilities;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import com.hihonor.screenrecorder.r;

/**
 * Applies the two options to a recording.
 *
 * The recorder captures a frame whenever the screen is composed. "Dynamic" keeps that: the file follows the
 * content, up to the panel's 120 Hz. For a fixed rate the panel is asked for a matching refresh rate and one
 * hidden corner pixel is redrawn on every vsync, so a still screen is captured at the chosen rate as well.
 */
public final class VideoPace extends View implements Choreographer.FrameCallback {
    private static final String TAG = "VideoPace";
    private static final int PANEL_MAX_FPS = 120;
    private static final int MEGABIT = 1_000_000;
    private static final int DYNAMIC_TARGET_MBPS = 32;
    /** Tells the display service to keep the matching panel timing while nobody touches the screen; 0 = none. */
    private static final String SETTING_PACE = "port_recording_fps";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static VideoPace active;   // Only used on the main thread.

    private int color = 0x01000000;

    private VideoPace(Context context) {
        super(context);
    }

    /** Called with the recorder's finished video format, before the encoder is configured. */
    public static void configure(MediaFormat format, Context context) {
        int fps = RecordOption.FRAME_RATE.value(context);
        int mbps = RecordOption.BITRATE.value(context);
        int limit = fps == RecordOption.DYNAMIC ? PANEL_MAX_FPS : fps;
        format.setInteger(MediaFormat.KEY_FRAME_RATE, limit);
        format.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, limit);
        if (mbps == RecordOption.DYNAMIC) {
            format.setInteger(MediaFormat.KEY_BIT_RATE, DYNAMIC_TARGET_MBPS * MEGABIT);
            format.setInteger(MediaFormat.KEY_BITRATE_MODE, EncoderCapabilities.BITRATE_MODE_VBR);
        } else {
            format.setInteger(MediaFormat.KEY_BIT_RATE, mbps * MEGABIT);
            format.setInteger(MediaFormat.KEY_BITRATE_MODE, EncoderCapabilities.BITRATE_MODE_CBR);
            format.removeKey(MediaFormat.KEY_VIDEO_QP_MIN);   // Quantizer limits would override the chosen rate.
            format.removeKey(MediaFormat.KEY_VIDEO_QP_MAX);
        }
        Log.i(TAG, "Recording at " + RecordOption.FRAME_RATE.label(RecordOption.FRAME_RATE.selected(context))
                + ", " + RecordOption.BITRATE.label(RecordOption.BITRATE.selected(context)));
    }

    /** Called when the recorder process starts, so a killed recording cannot leave the panel timing held. */
    public static void reset(Context context) {
        if (Settings.Global.getInt(context.getContentResolver(), SETTING_PACE, 0) != 0) {
            hold(context, 0);
        }
    }

    private static void hold(Context context, int fps) {
        Settings.Global.putInt(context.getContentResolver(), SETTING_PACE, fps);
    }

    public static void start() {
        MAIN.post(() -> {
            stopActive();
            Context context = r.E().r;
            int fps = RecordOption.FRAME_RATE.value(context);
            if (fps != RecordOption.DYNAMIC) {
                show(context, fps);
            }
        });
    }

    public static void stop() {
        MAIN.post(VideoPace::stopActive);
    }

    private static void show(Context context, int fps) {
        WindowManager.LayoutParams window = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.LEFT;   // Behind the panel's rounded corner.
        window.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        window.preferredRefreshRate = PANEL_MAX_FPS % fps == 0 ? PANEL_MAX_FPS : fps;
        window.setTitle(TAG);
        VideoPace pace = new VideoPace(context);
        try {
            context.getSystemService(WindowManager.class).addView(pace, window);
        } catch (WindowManager.BadTokenException e) {
            Log.e(TAG, "Fixed rate not available, following the content", e);
            return;
        }
        active = pace;
        hold(context, fps);
        Choreographer.getInstance().postFrameCallback(pace);
    }

    private static void stopActive() {
        if (active != null) {
            VideoPace pace = active;
            active = null;
            hold(pace.getContext(), 0);
            Choreographer.getInstance().removeFrameCallback(pace);
            pace.getContext().getSystemService(WindowManager.class).removeViewImmediate(pace);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (active != this) {
            return;
        }
        if (!r.E().b.get()) {   // Nothing is captured while the recording is paused.
            color ^= 0x00010101;
            invalidate();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(color);
    }
}
