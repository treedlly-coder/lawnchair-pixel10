package app.lawnchair.icons

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.util.Log
import com.android.launcher3.util.SafeCloseable

/** Own the two independent system-only registrations and retire stale pack callbacks. */
internal class IconBroadcasts(
    private val context: Context,
    private val handler: Handler,
    platform: () -> SafeCloseable,
    subscribe: (Runnable) -> SafeCloseable,
    packageChanged: (String) -> Boolean,
    private val clockListener: () -> ((String) -> Unit)?,
    private val clearArtwork: () -> Unit,
) : SafeCloseable {
    @Volatile private var closed = false
    private var clock: SafeCloseable? = null
    private val base = attempt("platform registration", platform)
    private val packages: SafeCloseable?
    private val preference: SafeCloseable?

    init {
        val filter = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply {
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        packages = listen(filter) { intent ->
            val data = intent.data ?: return@listen
            if (data.scheme != "package") return@listen
            val pkg = data.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return@listen
            // A replacement sends PACKAGE_ADDED with the new resources immediately afterward.
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) return@listen
            if (packageChanged(pkg)) resetClock()
        }
        preference = attempt("preference subscription") { subscribe(Runnable { resetClock() }) }
        resetClock()
    }

    @Synchronized
    private fun resetClock() {
        if (closed) return
        clock?.close()
        clock = null
        val listener = attempt("icon pack lookup", clockListener) ?: return
        val filter = IntentFilter(Intent.ACTION_TIMEZONE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        clock = listen(filter) { intent -> intent.action?.let(listener) }
    }

    private fun listen(filter: IntentFilter, receive: (Intent) -> Unit): SafeCloseable? {
        val receiver = object : BroadcastReceiver() {
            @Volatile var active = false

            override fun onReceive(context: Context, intent: Intent) {
                val action = intent.action ?: return
                if (active && !closed && filter.hasAction(action)) receive(intent)
            }
        }
        return attempt("system broadcast registration") {
            // These protected actions originate in system_server. Profile fan-out is
            // performed by the launcher model, not by accepting third-party broadcasts.
            context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED)
            receiver.active = true
            SafeCloseable {
                receiver.active = false
                attempt("system broadcast removal") { context.unregisterReceiver(receiver) }
            }
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        attempt("preference removal") { preference?.close() }
        clock?.close()
        clock = null
        packages?.close()
        attempt("platform removal") { base?.close() }
        clearArtwork()
    }

    private fun <T> attempt(operation: String, block: () -> T): T? = try {
        block()
    } catch (e: RuntimeException) {
        Log.w("IconBroadcasts", "Failed $operation", e)
        null
    }
}
