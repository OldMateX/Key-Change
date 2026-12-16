package io.github.oldmatex.keychange

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.Config
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.Limits
import io.github.oldmatex.keychange.logic.NO_KEY
import io.github.oldmatex.keychange.logic.ShortPress

/** One plain screen: on/off, each button's short- and long-press action, Shizuku status, and the hold time. */
class MainActivity : Activity() {

    /** The saved settings (read afresh whenever the screen is drawn). */
    private lateinit var prefs: Prefs

    /** The vertical list every control is added to; [render] empties and refills it. */
    private lateinit var column: LinearLayout

    /** Converts density-independent pixels to real pixels. */
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Builds the empty scrolling column, starts the Shizuku connection and sets up notifications. The content itself is drawn by [render]. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        setContentView(ScrollView(this).apply { addView(column) })
        ShizukuBridge.start(this)
        ShizukuReminder.ensureChannel(this)
        // Android 13 and later need the user's permission before any notification can be shown (older versions don't ask).
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    /** Shizuku's state changed (it started, stopped, was allowed ...): redraw so the status line and buttons are right. */
    private val shizukuChanged: () -> Unit = { runOnUiThread { render() } }

    /** Redraws (the user may have changed settings elsewhere), listens for Shizuku changes and shows any needed reminder. */
    override fun onResume() {
        super.onResume()
        ShizukuBridge.addListener(shizukuChanged)
        render()
        maybePrompt()
    }

    /** Stops listening for Shizuku changes while the screen is not showing. */
    override fun onPause() {
        ShizukuBridge.removeListener(shizukuChanged)
        super.onPause()
    }

    /** A black text line; [size] is in sp and [bold] makes it a heading or a warning. */
    private fun label(text: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.BLACK)
    }

    /** A black-outlined white button (see [UiStyle]). */
    private fun button(text: String, onClick: () -> Unit): Button =
        UiStyle.outline(this, Button(this)).apply {
            this.text = text
            setOnClickListener { onClick() }
        }

    /** An empty space [h] dp tall between sections. */
    private fun gap(h: Int = 12) = View(this).apply { minimumHeight = dp(h) }

    /** Whether the user has switched Key Change's accessibility service on (read from the system's list of enabled services). */
    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(this, KeyChangeService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** Draws the whole screen from the current settings. Called after every change, so the screen never goes stale. */
    private fun render() {
        column.removeAllViews()
        val cfg = prefs.load()

        column.addView(label("Key Change", 28f, true))
        column.addView(label("Give each volume button a short-press and a long-press action.", 14f))
        column.addView(gap())

        val on = serviceEnabled()
        column.addView(label(if (on) "Accessibility service: on" else "Accessibility service: OFF - Key Change cannot see the buttons until you turn it on.", bold = !on))
        column.addView(button(if (on) "Accessibility settings" else "Turn on in Accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        column.addView(gap())

        column.addView(CheckBox(this).apply {
            text = "Key Change on"
            isChecked = cfg.enabled
            setTextColor(Color.BLACK)
            setOnCheckedChangeListener { _, checked -> prefs.setEnabled(checked) }
        })
        column.addView(gap())

        addKeySection(Key.VOLUME_DOWN, "Volume Down", cfg.volumeDown)
        addKeySection(Key.VOLUME_UP, "Volume Up", cfg.volumeUp)
        addExtraSection(cfg)
        addChordSection(cfg)
        addNormalAppsSection(cfg)
        addShizukuSection(cfg.usesShizuku)

        column.addView(label("Hold time", 18f, true))
        column.addView(label("${cfg.holdMs} ms", 16f))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        // Side by side, sharing the width equally (the default button layout is full width).
        val half = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, dp(4), dp(8), dp(4)) }
        row.addView(button("Shorter") { prefs.setHoldMs(prefs.load().holdMs - Limits.HOLD_STEP); render() }.apply { layoutParams = half })
        row.addView(button("Longer") { prefs.setHoldMs(prefs.load().holdMs + Limits.HOLD_STEP); render() }.apply { layoutParams = half })
        column.addView(row)
        column.addView(gap())

        column.addView(label(
            "If the device has its own long-press setting for the volume buttons (for example Hanvon's Buttons settings), set that to None so it does not compete.",
            13f,
        ))
        column.addView(gap())
        column.addView(button("Advanced") { startActivity(Intent(this, AdvancedActivity::class.java)) })
    }

    /** One button's block: title, short-press and long-press choosers, the app chooser if needed, and any warnings. */
    private fun addKeySection(key: Key, title: String, keyCfg: KeyConfig) {
        column.addView(label(title, 18f, true))
        column.addView(button("Short press: ${keyCfg.short.label}") { chooseShort(key) })
        if (keyCfg.short.needsShizuku && !ShizukuBridge.isReady()) {
            column.addView(label("Shizuku is not ready, so this button works normally for now.", 13f, true))
        } else if (keyCfg.short != ShortPress.NORMAL) {
            column.addView(label("The button's normal function is replaced in every app.", 13f))
        } else if (key == Key.EXTRA_BUTTON && prefs.load().extraIsEssential && keyCfg.active) {
            // A system key such as Back is sent the moment it goes down, so a long press would also act as a short one first.
            column.addView(label("A long press also sends a normal press first. To avoid that, set Short press to Back (or Normal, on release).", 13f, true))
        }
        column.addView(button("Long press: ${keyCfg.action.label}") { chooseAction(key) })
        if (keyCfg.action == ActionType.OPEN_APP) {
            column.addView(button("App: ${AppLister.labelFor(this, keyCfg.appPackage)}") { chooseApp(key) })
        }
        column.addView(gap())
    }

    /**
     * The extra button block: a way to choose the button by pressing it and, once chosen, the same short- and long-press
     * choosers as the volume buttons plus a way to remove it.
     */
    private fun addExtraSection(cfg: Config) {
        if (cfg.extraKeyCode == NO_KEY) {
            column.addView(label("Extra button", 18f, true))
            column.addView(label("Another button on your device (for example a Boox's front button) can have its own short and long press. Choose it by pressing it.", 13f))
            column.addView(button("Choose the button (press it)") { startActivity(Intent(this, DetectActivity::class.java)) })
            column.addView(gap())
            return
        }
        addKeySection(Key.EXTRA_BUTTON, "Extra button: ${KeyDetector.name(cfg.extraKeyCode)}", cfg.extra)
        column.addView(button("Choose a different button") { startActivity(Intent(this, DetectActivity::class.java)) })
        column.addView(button("Remove the extra button") { prefs.setExtraKeyCode(NO_KEY); render() })
        column.addView(gap())
    }

    /**
     * The "keep normal volume buttons" block: the apps where the volume keys do their normal job, each with a Remove
     * button, and an Add button.
     */
    private fun addNormalAppsSection(cfg: Config) {
        column.addView(label("Apps that keep the normal volume buttons", 18f, true))
        column.addView(label(
            "In these apps (a reader, say) a short press is always the normal volume / page-turn. With Shizuku running it is sent when you let go, so a long press never also turns a page. Without Shizuku only the short press stays normal.",
            13f,
        ))
        for (pkg in cfg.normalApps.sorted()) {
            column.addView(button("Remove: ${AppLister.labelFor(this, pkg)}") {
                prefs.setNormalApps(prefs.load().normalApps - pkg)
                render()
            })
        }
        column.addView(button("Add an app") { chooseNormalApp() })
        column.addView(gap())
    }

    /** Lists the installed apps not already on the list and adds the chosen one. */
    private fun chooseNormalApp() {
        val have = prefs.load().normalApps
        val apps = AppLister.list(this).filter { it.packageName !in have }
        AlertDialog.Builder(this)
            .setTitle("Keep normal volume buttons in...")
            .setItems(apps.map { it.label }.toTypedArray()) { _, i ->
                prefs.setNormalApps(prefs.load().normalApps + apps[i].packageName)
                render()
            }
            .show()
    }

    /** The settings for a button, or (key = null) for "both buttons together". */
    private fun cfgOf(key: Key?): KeyConfig = if (key == null) prefs.load().chord else prefs.load().forKey(key)

    /** Saves the settings for a button, or (key = null) for "both buttons together". */
    private fun saveCfg(key: Key?, cfg: KeyConfig) {
        if (key == null) prefs.setChord(cfg) else prefs.setKey(key, cfg)
    }

    /** Lists the long-press actions (or the both-buttons action when key is null) in a dialog; choosing "Open app" goes on to pick the app. */
    private fun chooseAction(key: Key?) {
        val actions = ActionType.values()
        AlertDialog.Builder(this)
            .setTitle(if (key == null) "Both buttons together" else "Long press")
            .setItems(actions.map { it.label }.toTypedArray()) { _, i ->
                val old = cfgOf(key)
                saveCfg(key, old.copy(action = actions[i]))
                render()
                if (actions[i] == ActionType.OPEN_APP && old.appPackage.isNullOrBlank()) chooseApp(key)
            }
            .show()
    }

    /** Lists installed apps (launchers first, see [AppSort][io.github.oldmatex.keychange.logic.AppSort]) and saves the chosen one. */
    private fun chooseApp(key: Key?) {
        val apps = AppLister.list(this)
        AlertDialog.Builder(this)
            .setTitle("Open app (launchers first)")
            .setItems(apps.map { if (it.isHome) "[Launcher] ${it.label}" else it.label }.toTypedArray()) { _, i ->
                saveCfg(key, cfgOf(key).copy(appPackage = apps[i].packageName))
                render()
            }
            .show()
    }

    /** The third input: both volume buttons pressed together, within the hold time of each other. */
    private fun addChordSection(cfg: Config) {
        column.addView(label("Both buttons together", 18f, true))
        column.addView(label("Press the second volume button within ${cfg.holdMs} ms of the first.", 13f))
        column.addView(button("Action: ${cfg.chord.action.label}") { chooseAction(null) })
        if (cfg.chord.action == ActionType.OPEN_APP) {
            column.addView(button("App: ${AppLister.labelFor(this, cfg.chord.appPackage)}") { chooseApp(null) })
        }
        val leaks = cfg.chord.active && !ShizukuBridge.isReady() &&
            (cfg.volumeDown.short == ShortPress.NORMAL || cfg.volumeUp.short == ShortPress.NORMAL)
        if (leaks) {
            column.addView(label(
                "Without Shizuku, the first button's normal press still goes through when you press both. Set its short press to something other than Normal, or start Shizuku.",
                13f, true,
            ))
        }
        column.addView(gap())
    }

    /**
     * Short press options. The ones that need Shizuku are crossed out, say so, and cannot be picked until it is ready
     * (the screen is strictly black and white, so grey is not used to mean "unavailable").
     */
    private fun chooseShort(key: Key) {
        val modes = ShortPress.values()
        val ready = ShizukuBridge.isReady()
        // "Does nothing" is not allowed for a system key (Home, Back, Recent apps) chosen as the extra button.
        val blocked = { mode: ShortPress -> mode == ShortPress.NOTHING && key == Key.EXTRA_BUTTON && prefs.load().extraIsEssential }
        val labels = modes.map {
            when {
                it.needsShizuku && !ready -> "${it.label} - needs Shizuku"
                blocked(it) -> "${it.label} - not allowed for this button"
                else -> it.label
            }
        }
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun areAllItemsEnabled(): Boolean = false
            override fun isEnabled(position: Int): Boolean = (ready || !modes[position].needsShizuku) && !blocked(modes[position])
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent)
                (v as? TextView)?.apply {
                    setTextColor(Color.BLACK)
                    // Crossed out = not available yet.
                    paintFlags = if (isEnabled(position)) paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv() else paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                }
                return v
            }
        }
        val title = if (ready) "Short press" else "Short press\nCrossed-out options need Shizuku: ${ShizukuBridge.state(this).text}."
        AlertDialog.Builder(this)
            .setTitle(title)
            .setAdapter(adapter) { _, i ->
                prefs.setKey(key, prefs.load().forKey(key).copy(short = modes[i]))
                render()
            }
            .show()
    }

    /** The Shizuku block: its state in words plus the one button that moves it to the next step (get, open, allow). */
    private fun addShizukuSection(needed: Boolean) {
        val state = ShizukuBridge.state(this)
        column.addView(label("Shizuku", 18f, true))
        column.addView(label("${state.text}.", bold = needed && state != ShizukuBridge.State.READY))
        column.addView(label("Shizuku is only needed for Page Up, Page Down and \"Normal, on release\".", 13f))
        when (state) {
            ShizukuBridge.State.NOT_INSTALLED -> column.addView(button("Get Shizuku") { getShizuku() })
            ShizukuBridge.State.NOT_RUNNING -> column.addView(button("Open Shizuku") { openShizuku() })
            ShizukuBridge.State.NO_PERMISSION -> column.addView(button("Allow Key Change in Shizuku") { ShizukuBridge.requestPermission() })
            ShizukuBridge.State.CONNECTING, ShizukuBridge.State.READY -> Unit
        }
        column.addView(gap())
    }

    /** Opens Shizuku's download page in the browser. */
    private fun getShizuku() {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }
    }

    /** Opens the Shizuku app so the user can start it. */
    private fun openShizuku() {
        packageManager.getLaunchIntentForPackage(ShizukuBridge.PACKAGE)?.let { runCatching { startActivity(it) } }
    }

    /**
     * Reminders when the screen opens, once each per run of the app: turn the accessibility service on, and (only if a
     * button is set to something that needs it) get Shizuku going. Plain "Not now" always works.
     */
    private fun maybePrompt() {
        if (!serviceEnabled()) {
            if (shown.add("accessibility")) {
                AlertDialog.Builder(this)
                    .setTitle("Turn on Key Change")
                    .setMessage("Key Change needs its Accessibility service to see the volume buttons. Turn it on in Accessibility settings.")
                    .setPositiveButton("Accessibility settings") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .setNegativeButton("Not now", null)
                    .show()
            }
            return
        }
        if (!prefs.load().usesShizuku) return
        val state = ShizukuBridge.state(this)
        if (state == ShizukuBridge.State.READY || state == ShizukuBridge.State.CONNECTING) return
        if (!shown.add("shizuku-${state.name}")) return
        val builder = AlertDialog.Builder(this)
            .setTitle("Shizuku needed")
            .setMessage("${state.text}. Page Up, Page Down and \"Normal, on release\" only work while it is running, so those buttons work normally until then.")
            .setNegativeButton("Not now", null)
        when (state) {
            ShizukuBridge.State.NOT_INSTALLED -> builder.setPositiveButton("Get Shizuku") { _, _ -> getShizuku() }
            ShizukuBridge.State.NOT_RUNNING -> builder.setPositiveButton("Open Shizuku") { _, _ -> openShizuku() }
            ShizukuBridge.State.NO_PERMISSION -> builder.setPositiveButton("Allow") { _, _ -> ShizukuBridge.requestPermission() }
            else -> Unit
        }
        builder.show()
    }

    private companion object {
        /** Which reminders have been shown since the app process started. */
        val shown = mutableSetOf<String>()
    }
}
