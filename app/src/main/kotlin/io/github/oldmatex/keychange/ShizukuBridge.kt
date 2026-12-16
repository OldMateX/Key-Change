package io.github.oldmatex.keychange

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import io.github.oldmatex.keychange.shizuku.IInjectService
import io.github.oldmatex.keychange.shizuku.InjectService
import rikka.shizuku.Shizuku

/**
 * The app's side of Shizuku: finds out whether Shizuku is installed, running and allowed, connects to the small
 * user service that injects key presses, and offers [pressKey]. Everything is optional: when Shizuku is not ready
 * [isReady] is false and Key Change leaves the keys alone.
 */
object ShizukuBridge {

    /** Shizuku's package name (used to detect it and to open it). */
    const val PACKAGE = "moe.shizuku.privileged.api"
    /** Identifies our permission request when Shizuku answers. */
    private const val REQUEST_CODE = 1

    /** How far along Shizuku is, in the order a user has to fix it. [text] is shown on screen and in the notification. */
    enum class State(val text: String) {
        NOT_INSTALLED("Shizuku is not installed"),
        NOT_RUNNING("Shizuku is installed but not running"),
        NO_PERMISSION("Shizuku is running; Key Change is not allowed yet"),
        CONNECTING("Shizuku is running; connecting..."),
        READY("Shizuku is ready"),
    }

    /** The connection to the key-injecting helper; null until it is bound. Read from the key-event path, hence @Volatile. */
    @Volatile private var service: IInjectService? = null

    /** [start] has already run. */
    private var started = false

    /** A bind request is in flight (stops duplicate requests). */
    private var binding = false

    /** Who wants to hear when the state changes (the screen, the service). */
    private var listeners = mutableListOf<() -> Unit>()

    /** Hears when the helper process connects or goes away. */
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = IInjectService.Stub.asInterface(binder)
            binding = false
            notifyChanged()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
            binding = false
            notifyChanged()
        }
    }

    /** How Shizuku should start the helper: our [InjectService] class, in its own process, not kept alive when we stop. */
    private val args by lazy(LazyThreadSafetyMode.NONE) {
        // Context is only needed for the package name; the application context is passed in by start().
        Shizuku.UserServiceArgs(ComponentName(appPackage, InjectService::class.java.name))
            .daemon(false)
            .processNameSuffix("inject")
            .version(1)
    }
    /** Our own package name, remembered by [start]. */
    private lateinit var appPackage: String

    /** Safe to call as often as you like (from the service and from the screen). */
    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        appPackage = context.applicationContext.packageName
        Shizuku.addBinderReceivedListenerSticky { tryBind() }
        Shizuku.addBinderDeadListener {
            service = null
            binding = false
            notifyChanged()
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            if (result == PackageManager.PERMISSION_GRANTED) tryBind()
            notifyChanged()
        }
    }

    /** Called when the state may have changed (the screen redraws its status line). */
    fun addListener(l: () -> Unit) { listeners.add(l) }
    /** Stops telling [l] about changes (call when its screen or service goes away). */
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    /** Tells every listener that the state may have changed. Works on a copy, so a listener may remove itself. */
    private fun notifyChanged() = listeners.toList().forEach { it() }

    /** Starts the helper if Shizuku is running and we are allowed; does nothing otherwise (called again when that changes). */
    @Synchronized
    private fun tryBind() {
        if (service != null || binding) return
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return
        binding = true
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            binding = false
        }
    }

    /** Works out the current [State]. May also start connecting, so the next call can say READY. */
    fun state(context: Context): State {
        if (service?.asBinder()?.pingBinder() == true) return State.READY
        if (!Shizuku.pingBinder()) {
            val installed = try {
                context.packageManager.getPackageInfo(PACKAGE, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
            return if (installed) State.NOT_RUNNING else State.NOT_INSTALLED
        }
        if (Shizuku.isPreV11() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return State.NO_PERMISSION
        tryBind()
        return State.CONNECTING
    }

    /** True when key presses can be injected right now. Cheap: called on every key-down. */
    fun isReady(): Boolean = service?.asBinder()?.pingBinder() == true

    /** Asks Shizuku (it shows its own dialog) to allow Key Change. */
    fun requestPermission() {
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) tryBind()
        else Shizuku.requestPermission(REQUEST_CODE)
    }

    /**
     * Records the system log for [seconds] through Shizuku and returns the refresh-related lines (null if Shizuku is not
     * ready or the call failed). Blocks for the whole time, so call it from a background thread.
     */
    fun captureLog(seconds: Int): String? = try {
        service?.captureLog(seconds)
    } catch (e: Exception) {
        null
    }

    /**
     * The system's recent broadcast history, reduced to refresh-related lines (null if Shizuku is not ready or the call
     * failed). Taken before and after "Learn refresh" records, so only broadcasts sent in between count.
     */
    fun broadcastHistory(): String? = try {
        service?.broadcastHistory()
    } catch (e: Exception) {
        null
    }

    /** Sends one press of [keyCode] to the system. False if Shizuku is not ready or the system refused it. */
    fun pressKey(keyCode: Int): Boolean = try {
        service?.pressKey(keyCode) ?: false
    } catch (e: Exception) {
        false
    }
}
