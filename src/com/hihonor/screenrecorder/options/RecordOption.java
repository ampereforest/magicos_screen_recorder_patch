package com.hihonor.screenrecorder.options;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/** One row of the settings page: its preference and the values on offer. Value 0 means "Dynamic". */
enum RecordOption {
    FRAME_RATE("Frame rate", "port_frame_rate", "fps", 120, 90, 60),
    BITRATE("Bitrate", "port_bitrate_mbps", "mbps", 2, 4, 8, 16, 32);

    static final int DYNAMIC = 0;

    final String title;
    private final String key;
    private final String unit;
    private final int[] values;

    RecordOption(String title, String key, String unit, int... values) {
        this.title = title;
        this.key = key;
        this.unit = unit;
        this.values = new int[values.length + 1];
        System.arraycopy(values, 0, this.values, 1, values.length);
    }

    int count() {
        return values.length;
    }

    String label(int position) {
        return values[position] == DYNAMIC ? "Dynamic" : values[position] + unit;
    }

    int value(Context context) {
        return values[selected(context)];
    }

    int selected(Context context) {
        int saved = preferences(context).getInt(key, DYNAMIC);
        for (int position = 0; position < values.length; position++) {
            if (values[position] == saved) {
                return position;
            }
        }
        return 0;
    }

    void select(Context context, int position) {
        preferences(context).edit().putInt(key, values[position]).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
