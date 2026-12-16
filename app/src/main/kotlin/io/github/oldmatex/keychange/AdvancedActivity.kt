package io.github.oldmatex.keychange

import android.app.Activity
import android.graphics.Color
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Settings most people never need. */
class AdvancedActivity : Activity() {

    /** Converts density-independent pixels to real pixels. */
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Builds the whole (short, static) screen: the troubleshooting switch and the notification shortcuts. */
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
        column.addView(UiStyle.outline(this, Button(this)).apply {
            text = "Notification settings (sound, silent)"
            setOnClickListener {
                ShizukuReminder.ensureChannel(this@AdvancedActivity)
                startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ShizukuReminder.CHANNEL_ID),
                )
            }
        })
        column.addView(UiStyle.outline(this, Button(this)).apply {
            text = "Show the Shizuku reminder now (test)"
            setOnClickListener {
                // Shows the reminder for Shizuku's real state; when Shizuku is ready there is nothing to remind about,
                // so nothing appears (a made-up "not running" message would be wrong).
                ShizukuReminder.show(this@AdvancedActivity, ShizukuBridge.state(this@AdvancedActivity))
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
