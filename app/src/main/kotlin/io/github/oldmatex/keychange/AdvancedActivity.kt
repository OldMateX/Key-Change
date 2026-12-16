package io.github.oldmatex.keychange

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.oldmatex.keychange.logic.DEFAULT_REFRESH_ACTION
import io.github.oldmatex.keychange.logic.ONYX_REFRESH_ACTION
import io.github.oldmatex.keychange.logic.RefreshCandidate
import io.github.oldmatex.keychange.logic.RefreshFinder

/** Settings most people never need. */
class AdvancedActivity : Activity() {

    /** The saved settings. */
    private lateinit var prefs: Prefs

    /** Shows the refresh broadcast currently saved; redrawn after every change. */
    private lateinit var refreshValue: TextView

    /** Converts density-independent pixels to real pixels. */
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Builds the whole (short, static) screen: the troubleshooting switch and the notification shortcuts. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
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
        addRefreshSection(column)
        setContentView(ScrollView(this).apply { addView(column) })
    }

    /** A black-outlined button (see [UiStyle]). */
    private fun outlined(label: String, onClick: () -> Unit): Button =
        UiStyle.outline(this, Button(this)).apply {
            text = label
            setOnClickListener { onClick() }
        }

    /** Text for [refreshValue]: the saved action, or a note that refresh is switched off. */
    private fun refreshSummary(): String {
        val action = prefs.load().refreshAction
        return "Refresh broadcast: " + action.ifBlank { "(none - the Refresh screen actions do nothing)" }
    }

    /**
     * The "Screen refresh" block: what the Refresh screen actions send, with buttons to edit it, reset it, test it and
     * have Key Change learn it (using Shizuku, once). The saved broadcast is sent by the app itself, so it keeps working
     * with Shizuku stopped.
     */
    private fun addRefreshSection(column: LinearLayout) {
        column.addView(TextView(this).apply {
            text = "Screen refresh"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setPadding(0, dp(24), 0, 0)
        })
        column.addView(TextView(this).apply {
            text = "The \"Refresh screen\" actions send one broadcast to the system. The starting value is the one the Hanvon Clear7 uses. On another device, use \"Learn refresh\" (needs Shizuku once; afterwards it works without it) or type the action in."
            textSize = 13f
            setTextColor(Color.BLACK)
        })
        refreshValue = TextView(this).apply {
            text = refreshSummary()
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(0, dp(8), 0, dp(4))
        }
        column.addView(refreshValue)
        column.addView(outlined("Test refresh now") { testRefresh(prefs.load().refreshAction) })
        column.addView(outlined("Learn refresh (needs Shizuku)") { learnRefresh() })
        column.addView(outlined("Type the broadcast in by hand") { editRefresh() })
        column.addView(outlined("Use the Hanvon one (the default)") {
            prefs.setRefreshAction(DEFAULT_REFRESH_ACTION)
            refreshValue.text = refreshSummary()
        })
        column.addView(outlined("Use the Onyx Boox one") {
            prefs.setRefreshAction(ONYX_REFRESH_ACTION)
            refreshValue.text = refreshSummary()
        })
    }

    /** Sends [action] now and says whether the system accepted it. Whether the screen really refreshed is for the user to see. */
    private fun testRefresh(action: String) {
        val ok = RefreshSender.send(this, action)
        Toast.makeText(
            this,
            if (ok) "Sent. Did the screen do a full refresh?" else "Not sent: blank, or the system refused it (a protected action).",
            Toast.LENGTH_LONG,
        ).show()
    }

    /** A box to type or paste the broadcast action into. Saving a blank switches refresh off. */
    private fun editRefresh() {
        val box = EditText(this).apply {
            setText(prefs.load().refreshAction)
            hint = "e.g. hanvon.intent.fullrefrsh.user"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(Color.BLACK)
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle("Refresh broadcast")
            .setMessage("The action name, with no spaces.")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                prefs.setRefreshAction(box.text.toString().replace(Regex("\\s"), ""))
                refreshValue.text = refreshSummary()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Step 1 of learning: explain, then record the log for a few seconds while the user triggers their device's own refresh. */
    private fun learnRefresh() {
        if (!ShizukuBridge.isReady()) {
            AlertDialog.Builder(this)
                .setTitle("Shizuku is not ready")
                .setMessage("${ShizukuBridge.state(this).text}. Learning needs Shizuku once, to read the system log. Start it and allow Key Change, or type the broadcast in by hand.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Learn refresh")
            .setMessage("Key Change will listen to the system log for $LEARN_SECONDS seconds. After you tap Start, trigger your device's own full refresh (its quick-settings tile or refresh button) once or twice.")
            .setPositiveButton("Start") { _, _ -> record() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Step 2: records in the background (the call blocks) with a plain "recording" box on screen, then shows what was found. */
    private fun record() {
        val waiting = AlertDialog.Builder(this)
            .setTitle("Recording")
            .setMessage("Trigger your device's own refresh now. This takes about $LEARN_SECONDS seconds.")
            .setCancelable(false)
            .show()
        Thread {
            // Some devices (Onyx Boox) never log their refresh broadcast but do appear in the system's broadcast history,
            // so look at the history before and after as well as at the log.
            val historyBefore = ShizukuBridge.broadcastHistory().orEmpty()
            val log = ShizukuBridge.captureLog(LEARN_SECONDS)
            val historyAfter = ShizukuBridge.broadcastHistory().orEmpty()
            runOnUiThread {
                waiting.dismiss()
                if (isFinishing) return@runOnUiThread
                if (log == null) {
                    Toast.makeText(this, "Could not read the log through Shizuku.", Toast.LENGTH_LONG).show()
                } else {
                    showCandidates(RefreshFinder.candidates(log + "\n" + RefreshFinder.addedLines(historyBefore, historyAfter)))
                }
            }
        }.start()
    }

    /** Step 3: the suggestions. Tapping one sends it and asks whether the screen refreshed. */
    private fun showCandidates(found: List<RefreshCandidate>) {
        if (found.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Nothing found")
                .setMessage("No refresh-looking broadcast appeared. Try again (trigger the device's refresh just after tapping Start). If it still finds nothing, this device may not refresh with a broadcast; you can also type one in by hand.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Tap one to test it")
            .setItems(found.map { "${it.action}  (seen ${it.count}x)" }.toTypedArray()) { _, i -> tryCandidate(found, i) }
            .setNegativeButton("Close", null)
            .show()
    }

    /** Step 4: sends the chosen suggestion and asks. "Yes" saves it; "No" goes back to the list. */
    private fun tryCandidate(found: List<RefreshCandidate>, index: Int) {
        val candidate = found[index]
        val sent = RefreshSender.send(this, candidate.action)
        AlertDialog.Builder(this)
            .setTitle(if (sent) "Did the screen fully refresh?" else "The system refused that one")
            .setMessage("${candidate.action}\n\n${candidate.sample}")
            .setPositiveButton("Yes, save it") { _, _ ->
                prefs.setRefreshAction(candidate.action)
                refreshValue.text = refreshSummary()
            }
            .setNegativeButton("No") { _, _ -> showCandidates(found) }
            .show()
    }

    private companion object {
        /** How long "Learn refresh" listens to the log, in seconds. */
        const val LEARN_SECONDS = 15
    }
}
