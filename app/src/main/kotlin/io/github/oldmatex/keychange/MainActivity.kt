package io.github.oldmatex.keychange

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.Limits

/** One plain screen: on/off, the two buttons' long-press actions, and the hold time. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var column: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun label(text: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.BLACK)
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        setAllCaps(false)
        setOnClickListener { onClick() }
    }

    private fun gap(h: Int = 12) = View(this).apply { minimumHeight = dp(h) }

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(this, KeyChangeService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun render() {
        column.removeAllViews()
        val cfg = prefs.load()

        column.addView(label("Key Change", 28f, true))
        column.addView(label("Give each volume button a long-press action, and choose whether its normal (short press) function stays on.", 14f))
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

        column.addView(label("Hold time", 18f, true))
        column.addView(label("${cfg.holdMs} ms", 16f))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Shorter") { prefs.setHoldMs(prefs.load().holdMs - Limits.HOLD_STEP); render() })
        row.addView(button("Longer") { prefs.setHoldMs(prefs.load().holdMs + Limits.HOLD_STEP); render() })
        column.addView(row)
        column.addView(gap())

        column.addView(label(
            "If the device has its own long-press setting for the volume buttons (for example Hanvon's Buttons settings), set that to None so it does not compete.",
            13f,
        ))
        column.addView(gap())
        column.addView(button("Advanced") { startActivity(Intent(this, AdvancedActivity::class.java)) })
    }

    private fun addKeySection(key: Key, title: String, keyCfg: KeyConfig) {
        column.addView(label(title, 18f, true))
        column.addView(button("Short press: ${if (keyCfg.blockShort) "off (does nothing)" else "normal"}") {
            prefs.setKey(key, prefs.load().forKey(key).let { it.copy(blockShort = !it.blockShort) })
            render()
        })
        if (keyCfg.blockShort) {
            column.addView(label("The button's normal function is off in every app: no volume change, no paging.", 13f))
        }
        column.addView(button("Long press: ${keyCfg.action.label}") { chooseAction(key) })
        if (keyCfg.action == ActionType.OPEN_APP) {
            column.addView(button("App: ${AppLister.labelFor(this, keyCfg.appPackage)}") { chooseApp(key) })
        }
        column.addView(gap())
    }

    private fun chooseAction(key: Key) {
        val actions = ActionType.values()
        AlertDialog.Builder(this)
            .setTitle("Long press")
            .setItems(actions.map { it.label }.toTypedArray()) { _, i ->
                val old = prefs.load().forKey(key)
                prefs.setKey(key, old.copy(action = actions[i]))
                render()
                if (actions[i] == ActionType.OPEN_APP && old.appPackage.isNullOrBlank()) chooseApp(key)
            }
            .show()
    }

    private fun chooseApp(key: Key) {
        val apps = AppLister.list(this)
        AlertDialog.Builder(this)
            .setTitle("Open app (launchers first)")
            .setItems(apps.map { if (it.isHome) "[Launcher] ${it.label}" else it.label }.toTypedArray()) { _, i ->
                prefs.setKey(key, prefs.load().forKey(key).copy(appPackage = apps[i].packageName))
                render()
            }
            .show()
    }
}
