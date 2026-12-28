# Remindly

An offline Android reminder app with exact alarms, full-screen alarm controls and unlimited snoozing. Built with Kotlin, Compose Material 3, Room, DataStore and coroutines. No account, network permission, ads or backend is included.

## Linux setup

Install a JDK 17 and the Android SDK command-line tools. The app needs Android SDK Platform 36 and Build Tools 35.0.0. Platform Tools provides adb. Download command-line tools from https://developer.android.com/studio#command-line-tools-only and extract their contents into `$ANDROID_HOME/cmdline-tools/latest`.

On the configured development machine, run `source local-env.sh` first. This file is local and ignored by Git. On a new machine, set your environment as follows.

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager --licenses
sdkmanager "platforms;android-36" "build-tools;35.0.0" "platform-tools"
```

The Gradle wrapper downloads Gradle 8.13. Network access is needed for the initial toolchain and dependency downloads. The installed app works offline.

## Build and install

```bash
./gradlew assembleDebug
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Enable USB debugging on your phone and accept its authorization prompt. Open Remindly, then use Settings → Alarm diagnostics and permissions to grant exact alarm access, notifications and full-screen intent access where available.

## Development and tests

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebugAndroidTest
# With an emulator or connected device
adb shell pm grant dev.remindly android.permission.POST_NOTIFICATIONS
adb shell appops set dev.remindly SCHEDULE_EXACT_ALARM allow
./gradlew connectedDebugAndroidTest
```

Gradle’s device runner may reinstall the app and reset exact-alarm access. To run without reinstalling after granting access, use the following commands.

```bash
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell appops set dev.remindly SCHEDULE_EXACT_ALARM allow
adb shell pm grant dev.remindly android.permission.POST_NOTIFICATIONS
adb shell am instrument -w dev.remindly.test/androidx.test.runner.AndroidJUnitRunner
```

The notification permission command applies to Android 13 and later. Grant exact alarms through system settings if appops is unavailable. Delivery instrumentation creates a real alarm, snoozes it, restores scheduling and completes it. Run on a test device because it produces an audible alarm and may open the lock-screen interface. Room persistence instrumentation closes and reopens a separate test database.

## Architecture

- `Timing` calculates recurrence in the saved time zone and validates creation. Monthly dates clamp to the last day of shorter months and return to the anchor day afterward. DST gaps move forward and overlaps use the earlier offset.
- `Transitions` validates delivery generations and handles ringing and snooze transitions.
- `ReminderRepository` serializes changes, persists them in Room and replaces the corresponding AlarmManager pending intent. Delivery checks the generation and state before ringing.
- `AlarmScheduler` owns AlarmManager pending intents. `RingingService` coordinates `AlarmPlayback` and `AlarmNotifications` for simultaneous reminders and automatic snoozes.
- `RestoreReceiver` restores schedules after boot, app updates and clock changes. Recurring wall-clock times follow the device time zone. Snoozes retain their absolute deadline.
- The Compose screens use `ReminderViewModel` and Room flows. Screen components delegate mutations to the ViewModel. Preferences are stored in DataStore.

Completing a recurring reminder records its completion and schedules the next occurrence after the current time. Completing a one-time reminder removes it from Upcoming and records it in History. Snoozes retain the original occurrence time.

## Permissions and limitations

| Permission | Purpose |
| --- | --- |
| SCHEDULE_EXACT_ALARM | User-controlled exact alarm access on Android 12+. |
| POST_NOTIFICATIONS | Runtime notification access on Android 13+. |
| USE_FULL_SCREEN_INTENT | Alarm notification full-screen presentation, subject to Android 14+ access controls. |
| RECEIVE_BOOT_COMPLETED | Restore alarms after reboot. |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK | Active alarm playback. |
| VIBRATE | Optional alarm vibration. |
| WAKE_LOCK | Keep the CPU awake during active playback. |

Exact alarm access may be denied by default on newer Android versions. Without it, reminders are saved but cannot be scheduled until access is granted and the app is opened again. No inexact scheduling is substituted. Revoking access can terminate the app and cancel its alarms. Diagnostics links to the relevant system settings.

Android decides whether to display a full-screen activity or a notification. An unlocked device may show a heads-up alert. Full-screen intent access, notification permission and channel importance can be changed by the user. Alarm volume, Do Not Disturb, system audio routing and manufacturer restrictions may affect audibility. Battery optimization exemption is optional and can be reviewed in diagnostics. Force-stopping the app prevents delivery until it is opened again. Reboot restoration requires the device to finish booting and unlock after a restart. Some manufacturers impose additional restrictions.

The debug APK is signed with the local debug key. For distribution, configure your own release signing and test on the intended devices.
