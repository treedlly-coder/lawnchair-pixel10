import android.content.Context
import android.content.Data
import android.content.Intent
import android.os.Handler
import app.lawnchair.icons.IconBroadcasts
import com.android.launcher3.util.SafeCloseable

fun checkIconBroadcasts() {
    val context = Context()
    val packageActions = setOf(Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_CHANGED, Intent.ACTION_PACKAGE_REMOVED)
    val clockActions = setOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED)
    var platformCloses = 0
    var preferenceCloses = 0
    var cacheClears = 0
    val changes = mutableListOf<String>()
    lateinit var changePack: Runnable
    var enabled = true
    fun open() = IconBroadcasts(
        context, Handler(),
        platform = { SafeCloseable { platformCloses++ } },
        subscribe = { refresh ->
            changePack = refresh
            SafeCloseable { preferenceCloses++; throw IllegalArgumentException("Already closed") }
        },
        packageChanged = { changes += it; it == "pack" },
        clockListener = { if (enabled) { action -> changes += action } else null },
        clearArtwork = { cacheClears++ },
    )
    val listeners = open()
    val pkg = context.listeners.entries.single { it.value.actions == packageActions }.key
    fun clock() = context.listeners.entries.single { it.value.actions == clockActions }.key
    val old = clock()
    check(context.listeners.getValue(pkg).scheme == "package")
    pkg.onReceive(context, Intent("wrong", Data("package", "pack")))
    pkg.onReceive(context, Intent(Intent.ACTION_PACKAGE_CHANGED, Data("file", "pack")))
    pkg.onReceive(context, Intent(Intent.ACTION_PACKAGE_REMOVED, Data("package", "pack"), replacing = true))
    check(changes.isEmpty())
    pkg.onReceive(context, Intent(Intent.ACTION_PACKAGE_ADDED, Data("package", "pack")))
    check(old !== clock())
    old.onReceive(context, Intent(Intent.ACTION_TIME_TICK))
    clock().onReceive(context, Intent(Intent.ACTION_DATE_CHANGED))
    check(changes == listOf("pack", Intent.ACTION_DATE_CHANGED))
    context.failRemoval = clock()
    enabled = false
    changePack.run()
    check(context.listeners.keys == setOf(pkg))
    enabled = true
    context.failRegistration = Intent.ACTION_TIME_TICK
    changePack.run()
    pkg.onReceive(context, Intent(Intent.ACTION_PACKAGE_CHANGED, Data("package", "another")))
    check(changes.last() == "another" && context.listeners.keys == setOf(pkg))
    context.failRegistration = null
    changePack.run()
    check(context.listeners.size == 2)
    val count = changes.size
    context.failRemoval = pkg
    listeners.close()
    listeners.close()
    changePack.run()
    pkg.onReceive(context, Intent(Intent.ACTION_PACKAGE_CHANGED, Data("package", "pack")))
    check(changes.size == count && context.listeners.isEmpty() && context.removals == 4)
    check(platformCloses == 1 && preferenceCloses == 1 && cacheClears == 1)
    context.failRegistration = Intent.ACTION_PACKAGE_ADDED
    val timeOnly = open()
    check(context.listeners.size == 1)
    clock().onReceive(context, Intent(Intent.ACTION_TIME_TICK))
    check(changes.last() == Intent.ACTION_TIME_TICK)
    timeOnly.close()
    check(context.listeners.isEmpty() && context.removals == 5)
    println("PASS icon broadcast filters, export flags, isolated failures, pack switch, late callbacks and idempotent close")
}
