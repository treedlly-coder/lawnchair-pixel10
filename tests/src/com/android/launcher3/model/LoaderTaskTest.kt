package com.android.launcher3.model

import android.appwidget.AppWidgetManager
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import android.os.UserHandle
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.dx.mockito.inline.extended.ExtendedMockito.spyOn
import com.android.launcher3.Flags
import com.android.launcher3.LauncherModel
import com.android.launcher3.LauncherModel.LoaderTransaction
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_APP_PAIR
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_FOLDER
import com.android.launcher3.LauncherSettings.Favorites.TABLE_NAME
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.icons.IconCache
import com.android.launcher3.icons.cache.CachingLogic
import com.android.launcher3.icons.cache.IconCacheUpdateHandler
import com.android.launcher3.model.LoaderTask.LoaderTaskFactory
import com.android.launcher3.model.data.AppsListData.Companion.FLAG_PRIVATE_PROFILE_QUIET_MODE_ENABLED
import com.android.launcher3.model.data.AppsListData.Companion.FLAG_QUIET_MODE_ENABLED
import com.android.launcher3.model.data.AppsListData.Companion.FLAG_WORK_PROFILE_QUIET_MODE_ENABLED
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.AllModulesForTest
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import com.android.launcher3.util.LooperIdleLock
import com.android.launcher3.util.ModelTestExtensions
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.UserIconInfo
import com.android.launcher3.util.ui.TestViewHelpers
import com.google.common.truth.Truth.assertThat
import dagger.BindsInstance
import dagger.Component
import java.util.concurrent.CountDownLatch
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.times
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

private const val INSERTION_STATEMENT_FILE = "databases/workspace_items.sql"

@SmallTest
@RunWith(AndroidJUnit4::class)
class LoaderTaskTest {
    @get:Rule val context = SandboxApplication()
    @Mock private lateinit var bgAllAppsList: AllAppsList
    @Mock private lateinit var modelDelegate: ModelDelegate
    @Mock private lateinit var launcherModel: LauncherModel
    @Mock private lateinit var iconCache: IconCache
    @Mock private lateinit var userCache: UserCache
    @Mock private lateinit var modelDbController: ModelDbController

    @Mock private lateinit var launcherBinder: BaseLauncherBinder
    @Mock private lateinit var transaction: LoaderTransaction
    @Mock private lateinit var idleLock: LooperIdleLock
    @Mock private lateinit var iconCacheUpdateHandler: IconCacheUpdateHandler

    @Spy private var userManagerState: UserManagerState = UserManagerState()

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val testComponent: TestComponent
        get() = context.appComponent as TestComponent

    private val bgDataModel: BgDataModel
        get() = testComponent.getDataModel()

    private val inMemoryDb: SQLiteDatabase by lazy {
        ModelTestExtensions.createInMemoryDb(INSERTION_STATEMENT_FILE)
    }

    @Before
    fun setup() {
        MockitoAnnotations.initMocks(this)
        doReturn(TestViewHelpers.findWidgetProvider(false))
            .`when`(context.spyService(AppWidgetManager::class.java))
            .getAppWidgetInfo(any())

        `when`(launcherModel.beginLoader(any())).thenReturn(transaction)

        `when`(launcherModel.modelDbController).thenReturn(modelDbController)
        doAnswer {}.whenever(modelDbController).loadDefaultFavoritesIfNecessary()
        doAnswer { i ->
                inMemoryDb.query(
                    TABLE_NAME,
                    i.getArgument(0),
                    i.getArgument(1),
                    i.getArgument(2),
                    null,
                    null,
                    i.getArgument(3),
                )
            }
            .whenever(modelDbController)
            .query(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())

        `when`(launcherModel.modelDelegate).thenReturn(modelDelegate)
        `when`(launcherBinder.newIdleLock(any())).thenReturn(idleLock)
        `when`(idleLock.awaitLocked(1000)).thenReturn(false)
        `when`(iconCache.getUpdateHandler()).thenReturn(iconCacheUpdateHandler)

        context.initDaggerComponent(
            DaggerLoaderTaskTest_TestComponent.builder()
                .bindUserCache(userCache)
                .bindIconCache(iconCache)
                .bindLauncherModel(launcherModel)
                .bindAllAppsList(bgAllAppsList)
        )
        context.appComponent.idp.apply {
            numRows = 5
            numColumns = 6
            numDatabaseHotseatIcons = 5
        }
    }

    @After
    fun tearDown() {
        inMemoryDb.close()
    }

    @Test
    fun loadsDataProperly() =
        with(bgDataModel) {
            val MAIN_HANDLE = Process.myUserHandle()
            val mockUserHandles = arrayListOf<UserHandle>(MAIN_HANDLE)
            `when`(userCache.userProfiles).thenReturn(mockUserHandles)
            `when`(userCache.getUserInfo(MAIN_HANDLE)).thenReturn(UserIconInfo(MAIN_HANDLE, 1))
            testComponent
                .getLoaderTaskFactory()
                .newLoaderTask(launcherBinder, userManagerState)
                .runSyncOnBackgroundThread()
            assertThat(
                    itemsIdMap
                        .filter {
                            it.container == CONTAINER_DESKTOP || it.container == CONTAINER_HOTSEAT
                        }
                        .size
                )
                .isAtLeast(32)
            assertThat(itemsIdMap.filter { ModelUtils.WIDGET_FILTER.test(it) }.size).isAtLeast(7)
            assertThat(
                    itemsIdMap
                        .filter {
                            it.itemType == ITEM_TYPE_FOLDER || it.itemType == ITEM_TYPE_APP_PAIR
                        }
                        .size
                )
                .isAtLeast(8)
            assertThat(itemsIdMap.count()).isAtLeast(40)
        }

    @Test
    fun bindsLoadedDataCorrectly() {
        testComponent
            .getLoaderTaskFactory()
            .newLoaderTask(launcherBinder, userManagerState)
            .runSyncOnBackgroundThread()

        verify(launcherBinder).bindWorkspace(true, false)
        verify(modelDelegate).workspaceLoadComplete()
        verify(modelDelegate).loadAndAddExtraModelItems(any())
        verify(launcherBinder).bindAllApps()
        verify(iconCacheUpdateHandler, times(4)).updateIcons(any(), any<CachingLogic<Any>>(), any())
        verify(launcherBinder).bindDeepShortcuts()
        verify(launcherBinder).bindWidgets()
        verify(iconCacheUpdateHandler).finish()
        verify(modelDelegate).modelLoadComplete()
        verify(transaction).commit()
    }

    @Test
    fun setsQuietModeFlagCorrectlyForWorkProfile() =
        with(bgDataModel) {
            setFlagsRule.enableFlags(Flags.FLAG_ENABLE_PRIVATE_SPACE)
            val MAIN_HANDLE = Process.myUserHandle()
            val mockUserHandles = arrayListOf<UserHandle>(MAIN_HANDLE)
            `when`(userCache.userProfiles).thenReturn(mockUserHandles)
            `when`(userManagerState?.isUserQuiet(MAIN_HANDLE)).thenReturn(true)
            `when`(userCache.getUserInfo(MAIN_HANDLE)).thenReturn(UserIconInfo(MAIN_HANDLE, 1))

            testComponent
                .getLoaderTaskFactory()
                .newLoaderTask(launcherBinder, userManagerState)
                .runSyncOnBackgroundThread()

            verify(bgAllAppsList).setFlags(FLAG_WORK_PROFILE_QUIET_MODE_ENABLED, true)
            verify(bgAllAppsList).setFlags(FLAG_PRIVATE_PROFILE_QUIET_MODE_ENABLED, false)
            verify(bgAllAppsList, Mockito.never()).setFlags(FLAG_QUIET_MODE_ENABLED, true)
        }

    @Test
    fun setsQuietModeFlagCorrectlyForPrivateProfile() =
        with(bgDataModel) {
            setFlagsRule.enableFlags(Flags.FLAG_ENABLE_PRIVATE_SPACE)
            val MAIN_HANDLE = Process.myUserHandle()
            val mockUserHandles = arrayListOf<UserHandle>(MAIN_HANDLE)
            `when`(userCache.userProfiles).thenReturn(mockUserHandles)
            `when`(userManagerState?.isUserQuiet(MAIN_HANDLE)).thenReturn(true)
            `when`(userCache.getUserInfo(MAIN_HANDLE)).thenReturn(UserIconInfo(MAIN_HANDLE, 3))

            testComponent
                .getLoaderTaskFactory()
                .newLoaderTask(launcherBinder, userManagerState)
                .runSyncOnBackgroundThread()

            verify(bgAllAppsList).setFlags(FLAG_WORK_PROFILE_QUIET_MODE_ENABLED, false)
            verify(bgAllAppsList).setFlags(FLAG_PRIVATE_PROFILE_QUIET_MODE_ENABLED, true)
            verify(bgAllAppsList, Mockito.never()).setFlags(FLAG_QUIET_MODE_ENABLED, true)
        }

    @Test
    fun noActiveInstallsDoesNotSendInstalledItemBroadcast() {
        spyOn(context)
        testComponent
            .getLoaderTaskFactory()
            .newLoaderTask(launcherBinder, userManagerState)
            .runSyncOnBackgroundThread()

        verify(context, times(0)).sendBroadcast(any())
    }

    @LauncherAppSingleton
    @Component(modules = [AllModulesForTest::class])
    interface TestComponent : LauncherAppComponent {

        fun getLoaderTaskFactory(): LoaderTaskFactory

        fun getDataModel(): BgDataModel

        @Component.Builder
        interface Builder : LauncherAppComponent.Builder {
            @BindsInstance fun bindUserCache(userCache: UserCache): Builder

            @BindsInstance fun bindLauncherModel(model: LauncherModel): Builder

            @BindsInstance fun bindIconCache(iconCache: IconCache): Builder

            @BindsInstance fun bindAllAppsList(list: AllAppsList): Builder

            override fun build(): TestComponent
        }
    }
}

private fun LoaderTask.runSyncOnBackgroundThread() {
    val latch = CountDownLatch(1)
    MODEL_EXECUTOR.execute {
        run()
        latch.countDown()
    }
    latch.await()
}
