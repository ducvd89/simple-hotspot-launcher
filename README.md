# Simple Hotspot

A simple home screen for the Samsung Galaxy 5G Mobile Wi-Fi (SCR01), a pocket hotspot that runs Android 11.

- **Slide to turn on 5 GHz**, **slide to turn on 2.4 GHz** and **slide to turn off Wi-Fi**. Taps and part-way drags do nothing.
- **Auto-off timer** that turns Wi-Fi off after a set time, even while the hotspot is locked.
- **Battery** percentage, temperature and time left, or time to full while charging.
- **Internet** used this month against a 500 GB limit.
- **USB tethering** button, available while the hotspot is plugged into a computer or similar device.
- **Wi-Fi stays off after a restart** until you slide it on.
- Upright and landscape layouts, with a Rotate button because the hotspot has no motion sensor.

It has only been tried on an SCR01 from KDDI (au). It relies on Samsung's own hotspot app, so it won't switch bands on other devices.

## Build

You need the Android SDK (platform 36 and build-tools 36.0.0), JDK 17 and a debug keystore at `~/.android/debug.keystore`. The script's default paths are for macOS; set `ANDROID_HOME` and `JAVA_HOME` if yours differ.

```bash
./build.sh
```

## Install

Use these options. On the SCR01, adb's default incremental install crashed Android and restarted it.

```bash
adb install --no-incremental --no-streaming -r simple-hotspot.apk
```

Then choose Simple Hotspot as the home app and allow:

| Permission | Used for |
|---|---|
| Accessibility service "Wi-Fi band switch" | Switching the band, and making the Home button open this launcher |
| Usage access | Reading the monthly data total |
| Modify system settings | Turning Wi-Fi and USB tethering on and off, and the auto-off timer |

The app has no internet permission.

## How it works

Android only lets system apps change the hotspot band. The accessibility service presses the buttons in Samsung's Wi-Fi settings instead, while a picture of the launcher stays on top. It is limited to Samsung's hotspot app and the system bar.

Samsung turns Wi-Fi on by itself after a restart. The launcher turns it off again, also before the first unlock. If the hotspot was last on 5 GHz, Samsung may still ask where it will be used.

USB tethering uses RNDIS, the only USB network type this hotspot's kernel supports. macOS has no built-in driver for it.

When you pick 5 GHz, the app answers "Indoors" to Samsung's question about where the hotspot is used. Use 2.4 GHz outdoors.

To change the data limit, edit `LIMIT_BYTES` in `DataUsage.java`. The month starts on the day set in Samsung's data usage screen.

## Remove

```bash
adb uninstall com.simplehotspot.launcher
```

This is not a Samsung or KDDI product.
