# Key Change

Long-press the volume buttons to open an app, go Home, open Recent apps or take a screenshot - without ever touching a normal press. Made for e-ink readers (built on a Hanvon/Boox Clear7, Android 11) but works on any Android 8+ device.

**How it works.** Key Change is an accessibility service that watches the two volume buttons. A short press goes straight through to whatever app is open, exactly as without Key Change (no double taps, no change to how KOReader or EinkBro page), unless you switch that button's short press off. It only times how long you hold a button; when the hold time (500 ms by default, adjustable) is reached it runs the action you chose for that button. No network access, no analytics.

## Use
1. Install and open Key Change.
2. Turn it on in Accessibility settings (the button on the first screen takes you there).
3. For Volume Down and Volume Up choose an action: Nothing, Open app, Home, Recent apps or Screenshot. Open app lists launcher apps first, then everything else alphabetically.
4. If your device has its own long-press setting for the volume buttons, set that to None.

Each button also has a "Short press" switch: set it to off and the button's normal function (volume, paging) does nothing in every app, while its long press keeps working (or the other way round: long press off, short press normal). Both can be set independently.

*Advanced > Troubleshooting* can show a short message each time a long press fires, to check the device passes the key to Key Change at all.

## Build
`.\gradlew.bat assembleRelease` (needs the Android SDK; the same setup as Tale Tally). The key-timing logic is plain Kotlin in `logic/` with unit tests (`.\gradlew.bat test`).

## Planned
Page Up/Down on a short press via Shizuku (fired on release), a per-app "leave alone" list, more actions.

GNU General Public License v3.0, see LICENSE.
