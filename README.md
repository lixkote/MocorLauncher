<p align="left"><img src="img/icon.png"></p>

# MocorLauncher

Launcher, music player and T9 keyboard for MocorDroid / Android 4.4 keypad phones (240x320, no touch). Made for the Brondi Energy 4G.

<img src="img/home.png" width="180"> <img src="img/apps.png" width="180"> <img src="img/quick.png" width="180"> <img src="img/player.png" width="180">

## Install

Get it from [Releases](https://github.com/lixkote/MocorLauncher/releases), then:

```
adb install -r MocorLauncher.apk
adb shell settings put secure enabled_notification_listeners pl.mocor.launcher/pl.mocor.launcher.NoticeService
```

Second line is for notifications and the media card. It replaces the whole list, so if other apps use it, turn it on in Launcher settings instead.

Keyboard (optional):

```
adb shell ime enable pl.mocor.launcher/.KeyboardService
adb shell ime set pl.mocor.launcher/.KeyboardService
```

## Keys

- Home: up/down pinned apps, OK open or app list, `1`-`9` quick launch, `*` quick settings, `#` app list
- App list: left soft key for options (pin, move, hide, uninstall)
- Player: OK pause, left/right skip (hold to seek), up/down volume, `*` shuffle, `#` repeat
- Keyboard: `#` case, hold `#` for PL/EN, `*` symbols, Back deletes

Soft keys do nothing? Launcher settings, set Left / Right soft key.

## Notes

- Airplane mode needs root, without it you get the system settings
- Muting the ringer doesn't touch the audio profile or the ringtone

## Build

`ANDROID_JAR=/path/to/android-19.jar ./build.sh`

Most Holo icons are from AOSP (Apache 2.0).

License: see [LICENSE](LICENSE).
