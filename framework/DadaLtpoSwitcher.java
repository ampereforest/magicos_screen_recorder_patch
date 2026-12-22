package com.android.server.display;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.os.Handler;
import android.provider.Settings;
import android.util.Slog;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Chooses the panel timing for touch and idle. Runs only when DadaInteractionBoost reports a change.
 *
 * Dynamic: left to the system.
 * Medium and Standard: 90/60 Hz while touched, 1-120 Hz automatic timing when idle.
 * High: fixed 120 Hz while touched. Once the picture is still it walks down 90, 60, 40, 30 and 24 Hz and then
 * hands over to the automatic timing, which the panel lowers to 1 Hz. If the picture keeps moving (video, a game
 * without touch) it goes straight to the automatic timing, because a lower fixed rate would drop frames.
 */
public final class DadaLtpoSwitcher implements Runnable {
    private static final String TAG = "DadaLtpoSwitcher";
    private static final String MEASURED_FPS = "/sys/class/drm/card0-sde-crtc-0/measured_fps";
    private static final String RECORDING_PACE = "port_recording_fps";   // Written by the screen recorder.

    /** Values of highRate that are not a panel rate. */
    public static final float FIXED_120 = 0f;
    public static final float AUTOMATIC = 1f;

    private static final float[] STEPS = {90f, 60f, 40f, 30f, 24f, AUTOMATIC};
    private static final long STEP_MS = 150;
    private static final float STILL_FPS = 2f;
    private static final int STILL_CHECKS = 6;
    private static final long STILL_CHECK_MS = 400;

    private static final DadaLtpoSwitcher INSTANCE = new DadaLtpoSwitcher();

    public static volatile boolean sActive;
    public static volatile LocalDisplayAdapter.LocalDisplayDevice sDevice;
    private static volatile float highRate = FIXED_120;
    private static volatile int recordingFps;   // 0 = no recording with a fixed frame rate.
    private static ContentResolver resolver;

    private int step = -1;          // Position in STEPS, or -1 before the first step. Handler thread only.
    private int checksLeft;

    private DadaLtpoSwitcher() {
    }

    public static void setActive(boolean active) {
        if (sActive == active) {
            return;
        }
        sActive = active;
        LocalDisplayAdapter.LocalDisplayDevice device = sDevice;
        if (device == null) {
            return;
        }
        Handler handler = device.dadaHandler();
        handler.removeCallbacks(INSTANCE);
        handler.post(() -> INSTANCE.onInteraction(device));
    }

    /** For Medium and Standard: true keeps the fixed timing. A paced recording needs it without any touch. */
    public static boolean active() {
        return sActive || recordingFps != 0;
    }

    /** For High: FIXED_120, a panel rate below 120, or AUTOMATIC. */
    public static float highRate() {
        return highRate;
    }

    /** The panel rate a recording needs in every mode, or 0. 120 Hz already fits 120 and 60 fps evenly. */
    public static float recordingRate() {
        return recordingFps > 0 && 120 % recordingFps != 0 ? recordingFps : 0f;
    }

    private void onInteraction(LocalDisplayAdapter.LocalDisplayDevice device) {
        watchRecorder(device);
        device.dadaHandler().removeCallbacks(this);
        if (device.dadaIsDynamic()) {
            return;   // Stock Dynamic needs no help.
        }
        step = -1;
        checksLeft = STILL_CHECKS;
        if (sActive) {
            highRate = FIXED_120;
            apply(device);
            return;
        }
        if (device.dadaIsHigh()) {
            run();
        } else {
            apply(device);
        }
    }

    /** One step down for High. */
    @Override
    public void run() {
        LocalDisplayAdapter.LocalDisplayDevice device = sDevice;
        if (device == null || sActive) {
            return;
        }
        if (step < 0 && !isStill()) {
            if (checksLeft-- > 0) {
                device.dadaHandler().postDelayed(this, STILL_CHECK_MS);
                return;
            }
            step = STEPS.length - 2;   // Still moving: skip the fixed rates.
        }
        step++;
        highRate = STEPS[step];
        apply(device);
        if (step < STEPS.length - 1) {
            device.dadaHandler().postDelayed(this, STEP_MS);
        }
    }

    private static void apply(LocalDisplayAdapter.LocalDisplayDevice device) {
        try {
            device.dadaReapplyLtpo();
        } catch (RuntimeException e) {
            Slog.w(TAG, "LTPO reapply failed", e);
        }
    }

    /** The driver reports "fps: 0.0 duration:1000000 frame_count:0" over the last second. */
    private static boolean isStill() {
        try (BufferedReader reader = new BufferedReader(new FileReader(MEASURED_FPS))) {
            String line = reader.readLine();
            return line != null && Float.parseFloat(line.split("\\s+")[1]) <= STILL_FPS;
        } catch (IOException | RuntimeException e) {
            Slog.w(TAG, "Frame rate not readable", e);
            return false;
        }
    }

    private static void watchRecorder(LocalDisplayAdapter.LocalDisplayDevice device) {
        if (resolver != null) {
            return;
        }
        resolver = device.dadaContext().getContentResolver();
        ContentObserver observer = new ContentObserver(device.dadaHandler()) {
            @Override
            public void onChange(boolean self) {
                recordingFps = Settings.Global.getInt(resolver, RECORDING_PACE, 0);
                apply(device);
            }
        };
        resolver.registerContentObserver(Settings.Global.getUriFor(RECORDING_PACE), false, observer);
        recordingFps = Settings.Global.getInt(resolver, RECORDING_PACE, 0);
    }
}
