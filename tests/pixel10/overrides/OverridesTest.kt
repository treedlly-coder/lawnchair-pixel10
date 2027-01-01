import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import app.lawnchair.data.AppDatabase
import app.lawnchair.data.iconoverride.IconOverride
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.icons.iconpack.IconPackProvider
import app.lawnchair.icons.iconpack.SystemIconPack
import app.lawnchair.icons.picker.IconPickerItem
import app.lawnchair.icons.picker.IconType
import com.android.launcher3.LauncherAppState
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
            val repo = IconOverrideRepository(Context())
            val homeApps = home to setOf(pkg, other.componentName.packageName)
            val workApp = work to setOf(pkg)
            val homeApp = home to setOf(pkg)
            expect(homeApps, workApp)
            check(repo.overridesMap == original && db.subscribers == 1)
            check(repo.getPackageOverrideState(pkg, home) == "A:pack/one/Normal;B:pack/alias/Normal")
            check(repo.getPackageOverrideState(pkg, work) == "A:pack/work/Normal")
            db.publish()
            expect()

            // Picker returns before the database notification. Its immediate map update
            // must not suppress the subsequent invalidation.
            repo.setOverride(first, icon("two"))
            check(repo.overridesMap[first] == icon("two"))
            expect()
            db.publish()
            expect(homeApp)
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
            expect()
            db.publish()
            expect(homeApp)
            check(repo.getPackageOverrideState(pkg, home) == "A:pack/two/Normal")

            repo.deleteAll()
            check(repo.overridesMap.isEmpty() && model.reloads == 1)
            db.publish()
            expect(homeApps)
            db.insert(IconOverride(first, icon("restored")))
            db.publish()
            expect(homeApp)
            check(repo.overridesMap.isNotEmpty())

            // Picker coroutines can outlive the repository. Hold both after the SQL
            // commits, queue a Room event, then close before any of them can resume.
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
            db.insert(IconOverride(managed, icon("late")))
            db.publish()
            expect()
            check(repo.overridesMap.isEmpty())
            println("PASS override restore, profile batching, both delivery orders, deletion and close during writes")
        }

        val packs = IconPackProvider(Context())
        val pack = checkNotNull(packs.getIconPack("pack"))
        check(packs.getIconPack("pack") === pack)
        check(packs.getIconPack("") == null && packs.getIconPackOrSystem("") is SystemIconPack)
        check(packs.getIconPack("missing") == null)
        check(packs.getDrawable(icon("one").toIconEntry(), 480, UserHandle(0)) === pack.image)
        packs.close()
        packs.close()
        check(checkNotNull(packs.getIconPack("pack")) !== pack)
        packs.close()
        println("PASS custom and system pack selection, missing pack and cache eviction on close")
    } finally {
        Dispatchers.resetMain()
    }
}
