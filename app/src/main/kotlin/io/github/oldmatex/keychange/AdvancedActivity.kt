package io.github.oldmatex.keychange

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Settings most people never need. */
class AdvancedActivity : Activity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        column.addView(TextView(this).apply {
            text = "Advanced"
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
        })
        column.addView(TextView(this).apply {
            text = "Troubleshooting"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setPadding(0, dp(16), 0, 0)
        })
        column.addView(CheckBox(this).apply {
            text = "Show a short message when a long press fires"
            isChecked = prefs.load().showMessage
            setTextColor(Color.BLACK)
            setOnCheckedChangeListener { _, checked -> prefs.setShowMessage(checked) }
        })
        column.addView(TextView(this).apply {
            text = "Useful for seeing whether the device passes the key to Key Change at all. Off by default."
            textSize = 13f
            setTextColor(Color.BLACK)
        })
        column.addView(TextView(this).apply {
            text = "Notifications"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setPadding(0, dp(24), 0, 0)
        })
        column.addView(TextView(this).apply {
            text = "When a button needs Shizuku and it is not running, Key Change shows a notification (it goes away by itself once Shizuku starts). Whether it makes a sound or vibrates is decided in Android's own settings for it."
            textSize = 13f
            setTextColor(Color.BLACK)
        })
        column.addView(Button(this).apply {
            text = "Notification settings (sound, silent)"
            setAllCaps(false)
            setOnClickListener {
                ShizukuReminder.ensureChannel(this@AdvancedActivity)
                startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ShizukuReminder.CHANNEL_ID),
                )
            }
        })
        column.addView(Button(this).apply {
            text = "Show the Shizuku reminder now (test)"
            setAllCaps(false)
            setOnClickListener {
                val state = ShizukuBridge.state(this@AdvancedActivity)
                // For a test, show it even when Shizuku is ready (as "not running" text would be wrong): only when not ready.
                ShizukuReminder.show(this@AdvancedActivity, state)
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
