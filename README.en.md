# MatePad Saat · v0.8

[Türkçe](README.md)

![MatePad Saat v0.8: World Clock and Stopwatch screens](docs/assets/matepad-saat-v08-kapak.png)

An offline clock app for Huawei MatePad, built with Kotlin and Jetpack Compose. It includes World Clock, Alarm, Stopwatch, and Timer. This is an independent project, not published by Huawei or Apple.

- World Clock: city list and a stylized world map.
- Alarm: repeating alarms, snooze, and stop.
- Stopwatch: lap times and stop/reset actions in the notification shade.
- Timer: multiple countdowns with completion notifications.

## Build and install

Requirements: JDK 17 or a compatible Android Studio JBR, Android SDK Platform 36, and Gradle 8.14. Set `ANDROID_HOME` or use your local Android Studio SDK configuration. This repository does not include the Gradle Wrapper; put `gradle` on your PATH. The first build may need internet access to resolve dependencies.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Package: `dev.matepad.saat`. The minimum Android API level is 26; this does not imply testing on every device. Install from Android Studio or run `adb install -r app/build/outputs/apk/debug/app-debug.apk` with USB debugging enabled. Updates require the same signing key as the installed app. Uninstalling removes local app data.

## Device tests and limitations

v0.8 was installed on a Huawei MatePad 11.5 (TXZ-W09, HarmonyOS 4.3.0). In earlier v0.5 device tests, the stopwatch **Stop** and **Reset** actions worked in the notification shade. The lock screen showed the live stopwatch card but did not show those two actions. Battery saver, reboot, and force stop are separate scenarios. Test on your own device before relying on the app for important alarms.

## License

The original software and documentation in this repository are available under the [MIT License](LICENSE). Third-party dependencies retain their own licenses. Promotional images (including the cover on this page) and third-party trademarks are not covered by this license.
