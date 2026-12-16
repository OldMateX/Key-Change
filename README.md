# Key Change

Long-press the volume buttons to open an app, go Home, open Recent apps or take a screenshot - without ever touching a normal press. Made for e-ink readers (built on a Hanvon/Boox Clear7, Android 11) but works on any Android 8+ device.

**How it works.** Key Change is an accessibility service that watches the two volume buttons. A short press goes straight through to whatever app is open, exactly as without Key Change (no double taps, no change to how KOReader or EinkBro page), unless you switch that button's short press off. It only times how long you hold a button; when the hold time (500 ms by default, adjustable) is reached it runs the action you chose for that button. No network access, no analytics.

## Use
1. Install and open Key Change.
2. Turn it on in Accessibility settings (the button on the first screen takes you there).
3. For Volume Down and Volume Up choose an action: Nothing, Open app, Home, Recent apps or Screenshot. Open app lists launcher apps first, then everything else alphabetically.
4. If your device has its own long-press setting for the volume buttons, set that to None.

Each button has two independent settings. **Long press:** Nothing, Open app, Home, Recent apps, Screenshot, Refresh screen or Back. **Short press:** Normal, Does nothing, Refresh screen, Back, and - with Shizuku running - Page Up, Page Down, or "Normal, on release". "Refresh screen" is a full e-ink refresh: it sends one broadcast, which starts as the one the Hanvon Clear7's quick-settings Refresh tile sends. On other devices set your own under Advanced > Screen refresh (see below). It needs no Shizuku. The Shizuku options are crossed out (and say "needs Shizuku") until Shizuku is ready; until then the button simply works normally.

"Normal, on release" holds the button's normal press back and sends it when you let go, so a long press never also counts as a short one. Page Up/Down are sent the same way (on release). All of these swallow the physical key, so there is no volume change or double press.

*Advanced > Troubleshooting* can show a short message each time a long press fires, to check the device passes the key to Key Change at all.

## Build
`.\gradlew.bat assembleRelease` (needs the Android SDK; the same setup as Tale Tally). The key-timing logic is plain Kotlin in `logic/` with unit tests (`.\gradlew.bat test`).

## Both buttons together
A third input: press the second volume button within the hold time of the first (and before the first has become a long press) and the "Both buttons together" action runs at once, with the same list of actions as a long press. To keep the first button's normal press from leaking through before the second arrives, a button set to Normal is held back and sent on release while this is set - that needs Shizuku; without it the first press still goes through, and the screen says so.

## Shizuku
Install Shizuku and start it (on Android 11 without root, with wireless debugging; it must be started again after each reboot). Key Change asks Shizuku for permission (an "Allow" button on its screen) and starts a small helper that sends the key presses. Without Shizuku nothing breaks.

If a button is set to something that needs Shizuku and it is not ready when Key Change starts (after a reboot, say), a notification tells you and takes you to Shizuku; it disappears by itself once Shizuku connects. It has its own notification channel, so sound, vibration or silence is chosen in Android's notification settings for Key Change (Advanced > Notification settings).

## Apps that keep the normal volume buttons
A list of apps (KOReader and EinkBro to start with; add or remove on the main screen) where the volume buttons keep doing their normal job. In those apps a short press is always the normal volume / page-turn, whatever the Short press setting says. If the button also has a long-press action and Shizuku is running, the press is held back and sent when you let go, so a long press never also turns a page. Without Shizuku only the short press stays normal, and a long press still sends one normal press first. To know which app is in front the accessibility service listens for window changes and reads only the app's package name (it cannot read what is on screen). The system UI, system dialogs and keyboards are ignored, and until the first window change after the service starts the app in front is unknown, so the list takes effect once you switch apps.

## An extra button
Besides the two volume buttons, one more button can be given its own short and long press (for example the front button of a Boox Nova or Flow). On the main screen choose "Choose the button (press it)": Key Change shows the key code of whatever you press, and you tap "Use this button". The extra button then has the same Short press and Long press choosers as the volume buttons. A system key (Home, Back, Recent apps) is protected: its short press can be replaced but never set to "Does nothing", and Key Change warns that a long press would also send a normal press first (set Short press to Back, or Normal on release, to avoid that). If nothing shows when you press, the device is not passing that button to apps, and Key Change cannot see it. If the device's own settings also give the button a long-press action, set that to none so it does not compete. The two volume buttons together (the "both buttons" action) are unchanged and do not involve the extra button.

## Screen refresh on other devices
Advanced > Screen refresh holds the broadcast action the Refresh screen actions send. You can type it in, reset it to the Hanvon one, test it, or use **Learn refresh**: Key Change listens to the system log through Shizuku for 15 seconds while you trigger your device's own refresh, suggests the broadcast actions it saw, and saves the one you confirm. Shizuku is only needed for that one step; the saved broadcast is sent by the app itself and keeps working with Shizuku stopped. This only covers devices whose refresh is an ordinary broadcast. Onyx Boox devices use an ordinary broadcast too (`onyx.android.intent.action.REFRESH_SCREEN`, offered as "Use the Onyx Boox one"); Learn refresh also reads the system's broadcast history, because the Boox never writes it to the log. Devices that refresh some other way (a vendor service or SDK call) are not covered. Sending the F4 key (which also refreshes a Boox) would need Shizuku.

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
A per-app "leave alone" list, more actions.

GNU General Public License v3.0, see LICENSE.
