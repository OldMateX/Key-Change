# Key Change

Give your device's physical buttons (the two volume buttons, plus one more button of your choice) alternative **short press** and **long press** actions: open an app, go Home, open Recent apps, take a screenshot, go Back, send a full e-ink refresh, or turn pages. Made for e-ink readers (built on a Hanvon Clear7, Android 11 and tested on Onyx Boox Flow) but works on any Android 8+ device. Free software, no network access, no analytics.

## Why it exists

I got sick of having to compromise and take extra steps. Most button remappers act on the button the moment it goes down, so a long press also counts as a short one: making KOReader turn multiple pages before the Home action runs. Key Change never acts on the first press, but on the button release. It times how long you hold, and so will only ever trigger a long *or* a short press action, never both.

## What you can set
Each volume button has two independent settings.
- **Long press:** Nothing, Open app, Home, Recent apps, Screenshot, Refresh screen, Back, E-ink refresh.
- **Short press:** Normal (ie original behavour), Does nothing, Refresh screen, Back, and, with Shizuku running, Page Up, Page Down, or "Normal, on release".
- **Both volume buttons together:** a third input with the same list of actions as a long press.
- **Extra button:** one more button of your choice (for example a Boox's front button), chosen by pressing it, with the same two settings.
- **Apps that keep the normal volume buttons:** a list (KOReader and EinkBro to start with) of apps where the volume buttons always do their normal job.
- **Hold time:** 300 to 1500 ms (500 by default).

## Setup
1. Install and open Key Change.
2. Turn it on in Accessibility settings (the first screen takes you there).
3. Choose the actions you want for each button.
4. If your device has its own long-press setting for these buttons (for example Hanvon's or Boox's Button settings), set that to None so it does not compete.
5. Optional: install Shizuku (below) for Page Up/Down and "Normal, on release".

## How it works
Key Change is an accessibility service with the key-filter ability. Android shows it each button press before any app sees it, and it answers "let it through" or "swallow it".
- A button whose short press is **Normal** is never swallowed: the first press goes straight through, exactly as without Key Change, and Key Change only times the hold. When the hold time is reached, the action runs and the repeats the firmware would turn into its own long-press action are swallowed.
- A button set to anything else (Does nothing, Refresh, Back, Page keys, Normal on release) is swallowed completely, and what it should do is done when you let go, unless the press turned into a long press.
- At least 1.5 seconds must pass between two actions, so a loop (for example an app that reopens itself) cannot flicker the screen.
- Key presses Key Change itself sends carry a "virtual keyboard" device id, so it never handles its own.

## Shizuku (optional)
Install Shizuku and start it (on Android 11 without root, with wireless debugging; it must be started again after each reboot; on Android 9 or earlier start it from a PC over USB). Key Change asks Shizuku for permission (an "Allow" button on its screen) and starts a small helper that sends key presses with shell rights. Without Shizuku nothing breaks: options that need it are crossed out and the button simply works normally.

If a button needs Shizuku and it is not ready when Key Change starts (after a reboot, say), a notification tells you and takes you to Shizuku; it disappears by itself once Shizuku connects. It has its own notification channel, so sound, vibration or silence is chosen in Android's notification settings for Key Change (Advanced > Notification settings).

## Both volume buttons together
Press the second volume button within the hold time of the first (and before the first has become a long press) and the "Both buttons together" action runs at once. To stop the first button's normal press leaking through before the second arrives, a button set to Normal is held back and sent on release while this is set. That needs Shizuku; without it the first press still goes through, and the screen says so.

## An extra button
On the main screen choose "Choose the button (press it)": Key Change shows the key code of whatever you press, and you tap "Use this button". The extra button then has the same Short press and Long press settings as the volume buttons. A system key (Home, Back, Recent apps) is protected: its short press can be replaced but never set to "Does nothing", and Key Change warns that a long press would also send a normal press first (set Short press to Back, or Normal on release, to avoid that). If nothing shows when you press, the device is not passing that button to apps and Key Change cannot see it. The extra button is not part of the both-buttons input.

## Apps that keep the normal volume buttons
In listed apps a short press is always the normal volume / page-turn, whatever the Short press setting says. If the button also has a long-press action and Shizuku is running, the press is held back and sent when you let go, so a long press never also turns a page. Without Shizuku only the short press stays normal, and a long press still sends one normal press first. To know which app is in front, the accessibility service listens for window changes and reads only the app's package name (it cannot read what is on screen). The system UI, system dialogs and keyboards are ignored, and until the first window change after the service starts the app in front is unknown, so the list takes effect once you switch apps.

## Screen refresh
The Refresh screen actions send one broadcast, set under Advanced > Screen refresh. It starts as the Hanvon Clear7's (`hanvon.intent.fullrefrsh.user`); "Use the Onyx Boox one" sets `onyx.android.intent.action.REFRESH_SCREEN`. For another device you can type the action in or use **Learn refresh**: Key Change listens to the system log and the system's recent broadcast history through Shizuku for 15 seconds while you trigger your device's own refresh, suggests the broadcast actions it saw, and saves the one you confirm. Shizuku is needed only for that one step; the saved broadcast is sent by the app itself and keeps working with Shizuku stopped. Devices that refresh some other way (a vendor service or SDK call) are not covered; sending a key such as F4, which also refreshes a Boox, would need Shizuku.

## Privacy and permissions
- Accessibility service: to see the button presses and to learn which app is in front (package name only; it cannot read window contents).
- Notifications: only the Shizuku reminder.
- No network access, no analytics, nothing leaves the device. Shizuku, if used, is a separate app that you control.

## Devices and status
Built and tested on a Hanvon Clear7 (Android 11): long and short presses, Shizuku short-press actions and the keep-normal-volume-in-listed-apps list. Onyx Boox Flow (Android 9): the refresh broadcast works over adb; the extra button is being tried. Other devices are untested: please open an issue saying what worked.

## Build
`.\gradlew.bat assembleDebug` (Windows) or `./gradlew assembleDebug`; needs the Android SDK and Gradle 9.6 (the wrapper downloads it). Run the wrapper from the repository folder (`.\gradlew.bat`, with the `.\`, in PowerShell). The key-timing logic is plain Kotlin in `logic/` with unit tests (`.\gradlew.bat test`).

## Look
Strictly black and white for e-ink: white controls with a solid black outline that invert to black while pressed (`UiStyle.kt`).

## How the code is organised
All code is under `app/src/main/kotlin/io/github/oldmatex/keychange/`.

| File | Job |
| --- | --- |
| `logic/Config.kt` | The settings data (actions, short-press modes, hold-time limits). Plain Kotlin, no Android. |
| `logic/LongPressTracker.kt` | The timing rules: long press, short press, both buttons together, minimum gap. Plain Kotlin, unit-tested on a PC. |
| `logic/AppSort.kt` | Order of the "Open app" list (launchers first). Plain Kotlin, unit-tested. |
| `KeyChangeService.kt` | The accessibility service: receives the volume keys, feeds the tracker, runs the actions. |
| `Prefs.kt` | Saves and loads the settings. |
| `MainActivity.kt`, `AdvancedActivity.kt`, `UiStyle.kt` | The screens and the black-and-white look. |
| `DetectActivity.kt`, `KeyDetector.kt` | The "press the button" screen that finds an extra button's key code. |
| `AppLister.kt` | Finds the installed apps for "Open app". |
| `ShizukuBridge.kt`, `shizuku/InjectService.kt`, `aidl/.../IInjectService.aidl` | Shizuku connection and the helper that injects key presses with shell rights. |
| `RefreshSender.kt`, `logic/RefreshFinder.kt` | Sending the refresh broadcast; picking likely refresh actions out of a recorded log (unit-tested). |
| `ShizukuReminder.kt` | The "Shizuku needed" notification. |

Tests are in `app/src/test/`. They cover the plain-Kotlin logic; the Android parts are checked on a device.

## Planned
More actions; a list of several extra buttons.

## Credits and licence
Uses [Shizuku](https://shizuku.rikka.app/) (Apache-2.0) for the optional elevated key helper. Key Change is licensed under the GNU General Public License v3.0, see LICENSE.
