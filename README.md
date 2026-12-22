# MagicOS 11 screen recorder patch

Adds **Frame rate** and **Bitrate** to the settings of Honor's screen recorder (`HnScreenRecorder.apk` 18.0.0.33,
MagicOS 11, Android 17). The rows sit in the same card as "Video quality" and open the same drop-down.

| Option | Values | What it does |
|---|---|---|
| Frame rate | Dynamic | follows the screen, up to 120 fps; a still screen adds few frames |
| | 120 / 90 / 60 fps | a constant rate, also while the screen is still |
| Bitrate | Dynamic | variable, aims at 32 Mbps and drops with simple content |
| | 2 / 4 / 8 / 16 / 32 mbps | constant-bitrate encoding at that target |

The stock app records at a nominal 30 fps and 12 Mbps.

Measured from real recordings with `ffprobe` (1200x2670 H.264, about 10 s, half still and half scrolling):

| Frame rate | Average | Frame gap (median) |
|---|---|---|
| Dynamic | 71 fps, from 17 to 117 by the second | 8.3 ms while moving |
| 120 fps | 118.1 fps | 8.25 ms |
| 90 fps | 88.3 fps | 11.07 ms |
| 60 fps | 59.9 fps | 16.49 ms |

| Bitrate (60 fps, fast scrolling through pictures) | Average | Busiest second |
|---|---|---|
| 2 mbps | 2.25 Mbps | 3.2 Mbps |
| 4 mbps | 4.10 Mbps | 6.5 Mbps |
| 8 mbps | 6.95 Mbps | 15.4 Mbps |
| 16 mbps | 12.51 Mbps | 27.7 Mbps |
| 32 mbps | 18.39 Mbps | 40.6 Mbps |
| Dynamic (at Dynamic frame rate) | 10.23 Mbps | 31.0 Mbps, still screen 0.2 Mbps |

The bitrate is a target, not a guarantee. A screen often has too little detail to use it up, so the higher settings
average below their number.

## How it works

- `RecordOption` holds the two options, `OptionRows` adds the rows, `VideoPace` applies them to the encoder.
- The recorder captures a frame when the screen is redrawn, so a fixed rate needs a steady redraw. While a fixed-rate
  recording runs, a 1-pixel window behind the rounded corner is redrawn on every display refresh. It is removed with
  the recording.
- 90 fps does not divide 120 Hz evenly. `framework/DadaLtpoSwitcher.java` therefore sets the panel to 90 Hz during a
  90 fps recording. Without it the file still averages 90 fps, but with uneven gaps.
- The same class gives the `High` refresh-rate setting a stepped idle: 120, 90, 60, 40, 30, 24 Hz, then the panel's
  automatic mode down to 1 Hz. If the picture keeps moving it skips the steps.

## Build

You need Python 3, a JDK, the Android SDK (platform 36 or newer), baksmali, smali and a signing key.

```bash
export ANDROID_SDK=... BAKSMALI=baksmali.jar SMALI=smali.jar
export KEYSTORE=... KEY_ALIAS=... KEYSTORE_PASS=... KEY_PASS=...
python3 build.py STOCK_HnScreenRecorder.apk HnScreenRecorder.apk
```

The build stops if an anchor is not found exactly once, or if the added code uses a class, field or method that the app
does not have.

## Install into a ROM image

1. Replace `system/priv-app/HnScreenRecorder/HnScreenRecorder.apk`. Delete its `oat` folder and `.apk.prof`.
2. The stock app is signed with Honor's platform key. With your key it needs two changes in `services.jar`:
   - `framework/DadaSignerTrust.java` keeps its signature permissions. It accepts only three listed preinstalled apps
     with the port's own key, never after an update.
   - `SELinuxMMAC` must keep giving it the `platform` seinfo, so that it stays in the `platform_app` domain and can read
     its existing data.
3. `DadaLtpoSwitcher` is specific to the Xiaomi 15 panel and to this port's `LocalDisplayAdapter`. Without it everything
   except even 90 fps pacing works.

Without step 2 the Magic Capsule timer and the recording itself lose their permissions. This cannot be installed as a
normal app update.

## Tested on

Xiaomi 15 (`dada`, SM8750, `c2.qti.avc.encoder`) with a MagicOS 11.0.0.125 port.
