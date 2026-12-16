package io.github.oldmatex.keychange

import android.content.Context
import android.content.Intent

/** Sends the saved "full screen refresh" broadcast. An ordinary broadcast: it needs no Shizuku and no special permission. */
object RefreshSender {

    /**
     * Sends a broadcast with action [action].
     * @return false if [action] is blank or the system refused it (for example a protected action only the system may send)
     */
    fun send(context: Context, action: String): Boolean {
        if (action.isBlank()) return false
        return try {
            context.sendBroadcast(Intent(action.trim()))
            true
        } catch (e: Exception) {
            false
        }
    }
}
