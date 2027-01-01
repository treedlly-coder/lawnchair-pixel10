import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.BitmapDrawable
import android.os.UserHandle
import app.lawnchair.data.AppDatabase
import app.lawnchair.data.iconoverride.IconOverride
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.icons.PixelArtworkCache
import app.lawnchair.icons.refreshCustomIcons
import app.lawnchair.icons.iconpack.CustomIconPack
import app.lawnchair.icons.iconpack.IconPackProvider
import app.lawnchair.icons.picker.IconEntry
import app.lawnchair.icons.iconpack.SystemIconPack
import app.lawnchair.icons.picker.IconPickerItem
import app.lawnchair.icons.picker.IconType
import com.android.launcher3.LauncherAppState
import com.android.launcher3.icons.IconProvider
import com.android.launcher3.icons.cache.AppInfoCachingLogic
import com.android.launcher3.icons.cache.BaseIconCache
import com.android.launcher3.util.ComponentKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private fun icon(name: String) = IconPickerItem("pack", name, name, IconType.Normal)

@OptIn(ExperimentalCoroutinesApi::class)
fun main() {
    checkIconBroadcasts()
    Dispatchers.setMain(StandardTestDispatcher())
    try {
        runTest {
            val db = AppDatabase.INSTANCE
            val model = LauncherAppState.INSTANCE.model
            val home = UserHandle(0)
            val work = UserHandle(10)
            val pkg = "com.spotify.music"
            val first = ComponentKey(ComponentName(pkg, "A"), home)
            val alias = ComponentKey(ComponentName(pkg, "B"), home)
            val other = ComponentKey(ComponentName("org.telegram.messenger", "Main"), home)
            val managed = ComponentKey(first.componentName, work)
            val original = mapOf(
                alias to icon("alias"), managed to icon("work"), first to icon("one"), other to icon("chat"),
            )

            fun expect(vararg events: Pair<UserHandle, Set<String>>) {
                runCurrent()
                val actual = model.notifications
                check(actual.size == events.size && actual.toSet() == events.toSet()) {
                    "Expected ${events.toList()}, received $actual"
                }
                actual.clear()
            }

            // Restore saved overrides before the repository starts collecting from Room.
            original.forEach { (key, item) -> db.insert(IconOverride(key, item)) }
            db.publish()
            val context = Context()
            val repo = IconOverrideRepository(context)
            val homeApps = home to setOf(pkg, other.componentName.packageName)
            val workApp = work to setOf(pkg)
            val homeApp = home to setOf(pkg)
            expect(homeApps, workApp)
            check(repo.overridesMap == original && db.subscribers == 1)
            check(model.refreshed.size == 3 && model.refreshed.distinct().size == 3)
            model.refreshed.clear()
            // A pack update is queued while all profiles are visible. The actual user
            // check must happen later, when the model task runs on its worker thread.
            val unavailable = listOf(10, 12, 99).map { ComponentKey(first.componentName, UserHandle(it)) }
            model.deferred = true
            refreshCustomIcons(context, unavailable + listOf(first, alias))
            context.users.quiet = setOf(10)
            context.users.locked = setOf(12)
            model.queue.removeAt(0).invoke()
            model.deferred = false
            expect(homeApp)
            check(model.refreshed.single() == home to pkg)
            model.refreshed.clear()
            context.users.denied = true
            refreshCustomIcons(context, original.keys)
            expect()
            check(model.refreshed.isEmpty())
            context.users.denied = false
            context.users.locked = emptySet()
            context.users.quiet = emptySet()
            context.users.deniedProfile = 10
            model.deniedUser = 0
            // A dynamic clock event hits every accessible profile. Denial in the
            // cache itself must not interrupt other profiles or remove any items.
            refreshCustomIcons(context) { hashSetOf(pkg) }
            expect(UserHandle(12) to setOf(pkg))
            check(model.refreshed.single() == UserHandle(12) to pkg)
            context.users.deniedProfile = -1
            model.deniedUser = -1
            check(repo.overridesMap == original)
            println("PASS cache-only refresh skips removed, locked and quiet profiles and isolates late denial")
            check(repo.getPackageOverrideState(pkg, home) == "A:pack/one/Normal;B:pack/alias/Normal")
            check(repo.getPackageOverrideState(pkg, work) == "A:pack/work/Normal")
            db.publish()
            expect()

            // The picker refreshes before returning. A delayed Room event must not
            // undo the update or duplicate its model notification.
            repo.setOverride(first, icon("two"))
            check(repo.overridesMap[first] == icon("two"))
            expect(homeApp)
            db.publish()
            expect()
            check(repo.overridesMap[managed] == icon("work"))

            // Room notifies while the writer is suspended after committing.
            suspend fun notifyBeforeReturn(write: suspend () -> Unit, verify: () -> Unit) {
                val gate = CompletableDeferred<Unit>()
                db.writerGate = gate
                val job = launch { write() }
                runCurrent()
                check(job.isActive)
                db.publish()
                expect(workApp)
                verify()
                db.writerGate = null
                gate.complete(Unit)
                runCurrent()
                check(job.isCompleted && !job.isCancelled)
                verify()
                db.publish()
                expect()
            }
            notifyBeforeReturn({ repo.setOverride(managed, icon("new")) }) {
                check(repo.overridesMap[managed] == icon("new"))
            }
            notifyBeforeReturn({ repo.deleteOverride(managed) }) {
                check(managed !in repo.overridesMap && repo.getPackageOverrideState(pkg, work).isEmpty())
            }
            repo.deleteOverride(alias)
            check(alias !in repo.overridesMap && repo.overridesMap[first] == icon("two"))
            expect(homeApp)
            db.publish()
            expect()
            check(repo.getPackageOverrideState(pkg, home) == "A:pack/two/Normal")

            repo.deleteAll()
            check(repo.overridesMap.isEmpty() && model.reloads == 1)
            db.publish()
            expect(homeApps)
            db.insert(IconOverride(first, icon("restored")))
            db.publish()
            expect(homeApp)
            check(repo.overridesMap.isNotEmpty())

            check(repo.hasOverride(pkg, home) && !repo.hasOverride(pkg, work))
            check(repo.getPackageOverrideState(pkg, home) { "revision" } == "A:pack/restored/Normal@revision")

            // A second write to the same target must wait for the original commit to return.
            val gate = CompletableDeferred<Unit>()
            db.writerGate = gate
            val a = launch { repo.setOverride(first, icon("first")) }
            runCurrent()
            db.writerGate = null
            val b = launch { repo.setOverride(first, icon("second")) }
            runCurrent()
            check(a.isActive && b.isActive)
            check(db.readAll().single().iconPickerItem == icon("first"))
            db.publish()
            expect(homeApp)
            gate.complete(Unit)
            expect(homeApp)
            check(a.isCompleted && b.isCompleted)
            check(repo.overridesMap[first] == icon("second"))
            check(db.readAll().single().iconPickerItem == icon("second"))
            db.publish()
            expect()

            // A Room read started before deletion cannot publish stale rows after
            // the deletion has returned, even if it was suspended mid-query.
            val oldRead = CompletableDeferred<Unit>()
            db.readerGate = oldRead
            db.publish()
            runCurrent()
            val deletion = launch { repo.deleteOverride(first) }
            runCurrent()
            check(deletion.isActive)
            db.readerGate = null
            oldRead.complete(Unit)
            expect(homeApp)
            check(deletion.isCompleted && repo.overridesMap.isEmpty())
            db.publish()
            expect()
            println("PASS same-target writes, delayed reads, package fingerprints and per-user indexing")

            // Picker coroutines can outlive the repository. Hold one writer after SQL
            // commit, queue another and a Room event, then close before any can resume.
            val lateInsert = CompletableDeferred<Unit>()
            db.writerGate = lateInsert
            val inserting = launch { repo.setOverride(first, icon("during-close")) }
            runCurrent()
            val lateClear = CompletableDeferred<Unit>()
            db.writerGate = lateClear
            val clearing = launch { repo.deleteAll() }
            runCurrent()
            check(inserting.isActive && clearing.isActive)
            db.publish()
            repo.close()
            repo.close()
            expect()
            check(db.subscribers == 0 && repo.overridesMap.isEmpty())
            lateInsert.complete(Unit)
            expect()
            check(inserting.isCompleted && repo.overridesMap.isEmpty()) { "Closed repository repopulated" }
            lateClear.complete(Unit)
            expect()
            check(clearing.isCompleted && model.reloads == 1) { "Closed repository reloaded launcher" }
            db.writerGate = null
            check(db.readAll().single().iconPickerItem == icon("during-close"))
            db.insert(IconOverride(managed, icon("late")))
            db.publish()
            expect()
            check(repo.overridesMap.isEmpty())
            println("PASS override restore, profile batching, both delivery orders, deletion and close during writes")
        }

        val pm = PackageManager()
        val cache = BaseIconCache(IconProvider(pm.placeholder))
        val logic = AppInfoCachingLogic(pm, { false })
        val info = ApplicationInfo("com.spotify.music", 1012345)
        val placeholder = logic.loadIcon(Context(), cache, info)
        check(placeholder === cache.getDefaultIcon(UserHandle(10)))
        check(placeholder !== cache.getDefaultIcon(UserHandle(0)))
        cache.iconProvider.image = android.graphics.drawable.Drawable()
        check(logic.loadIcon(Context(), cache, info) !== placeholder)
        println("PASS default application icon shares per-profile placeholder and recovers on reload")

        val packs = IconPackProvider(Context())
        val pack = checkNotNull(packs.getIconPack("pack"))
        check(packs.getIconPack("pack") === pack)
        check(packs.getIconPack("") == null && packs.getIconPackOrSystem("") is SystemIconPack)
        check(packs.getIconPack("missing") == null)
        check(packs.getDrawable(icon("one").toIconEntry(), 480, UserHandle(0)) === pack.image)
        val component = ComponentName("com.spotify.music", "Main")
        fun selected(entry: IconEntry?, global: String = "pack") =
            packs.preferredDrawable(component, entry, global, 480, UserHandle(0)) { 18 }
        val manual = IconEntry("manual", "choice", IconType.Normal)
        val custom = checkNotNull(packs.getIconPack("manual"))
        check(selected(manual) === custom.image)
        custom.ready = false
        check(selected(manual) === pack.image)
        custom.ready = true
        check(selected(manual.copy(name = "removed")) === pack.image)
        CustomIconPack.installed = false
        packs.invalidate("manual")
        check(packs.sourceId("manual").isEmpty())
        check(selected(manual) === pack.image && pack.lastName == "regular")
        check(selected(manual, "") == null)
        pack.calendar = "date"
        check(selected(manual) === pack.image && pack.lastName == "date19")
        pack.calendar = "removed"
        check(selected(manual) === pack.image && pack.lastName == "regular")
        CustomIconPack.installed = true
        packs.invalidate("manual")
        check(selected(manual) === checkNotNull(packs.getIconPack("manual")).image)
        check(packs.sourceId("manual") == "source-manual")
        println("PASS missing resource / removed pack -> calendar / regular / bundled fallback and reinstall")

        val resources = Resources()
        val art = PixelArtworkCache(resources)
        val first = art.load(1) as BitmapDrawable
        repeat(100) {
            val copy = art.load(1) as BitmapDrawable
            check(copy !== first && copy.bitmap === first.bitmap)
        }
        check(resources.decodes == 1)
        art.load(2)
        art.load(3)
        art.load(1)
        art.load(4)
        art.load(1)
        check(resources.decodes == 4)
        art.load(2)
        check(resources.decodes == 5) // resource 2 was least recently used
        art.clear()
        check((art.load(1) as BitmapDrawable).bitmap !== first.bitmap)
        println("PASS artwork LRU, 101 isolated drawables using one decode, eviction and shutdown")

        packs.close()
        packs.close()
        check(checkNotNull(packs.getIconPack("pack")) !== pack)
        packs.close()
        println("PASS custom and system pack selection, missing pack and cache eviction on close")
    } finally {
        Dispatchers.resetMain()
    }
}
