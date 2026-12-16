# Key Change

Long-press the volume buttons to open an app, go Home, open Recent apps or take a screenshot - without ever touching a normal press. Made for e-ink readers (built on a Hanvon/Boox Clear7, Android 11) but works on any Android 8+ device.

**How it works.** Key Change is an accessibility service that watches the two volume buttons. A short press goes straight through to whatever app is open, exactly as without Key Change (no double taps, no change to how KOReader or EinkBro page), unless you switch that button's short press off. It only times how long you hold a button; when the hold time (500 ms by default, adjustable) is reached it runs the action you chose for that button. No network access, no analytics.

## Use
1. Install and open Key Change.
2. Turn it on in Accessibility settings (the button on the first screen takes you there).
3. For Volume Down and Volume Up choose an action: Nothing, Open app, Home, Recent apps or Screenshot. Open app lists launcher apps first, then everything else alphabetically.
4. If your device has its own long-press setting for the volume buttons, set that to None.

Each button has two independent settings. **Long press:** Nothing, Open app, Home, Recent apps, Screenshot or Refresh screen. **Short press:** Normal, Does nothing, Refresh screen, and - with Shizuku running - Page Up, Page Down, or "Normal, on release". "Refresh screen" is a full e-ink refresh (it sends the broadcast the Hanvon Clear7's quick-settings Refresh tile sends; it does nothing on other devices and needs no Shizuku). The Shizuku options are greyed out until Shizuku is ready; until then the button simply works normally.

"Normal, on release" holds the button's normal press back and sends it when you let go, so a long press never also counts as a short one. Page Up/Down are sent the same way (on release). All of these swallow the physical key, so there is no volume change or double press.

*Advanced > Troubleshooting* can show a short message each time a long press fires, to check the device passes the key to Key Change at all.

## Build
`.\gradlew.bat assembleRelease` (needs the Android SDK; the same setup as Tale Tally). The key-timing logic is plain Kotlin in `logic/` with unit tests (`.\gradlew.bat test`).

## Shizuku
Install Shizuku and start it (on Android 11 without root, with wireless debugging; it must be started again after each reboot). Key Change asks Shizuku for permission (an "Allow" button on its screen) and starts a small helper that sends the key presses. Without Shizuku nothing breaks.

## Planned
A per-app "leave alone" list, more actions.

GNU General Public License v3.0, see LICENSE.
