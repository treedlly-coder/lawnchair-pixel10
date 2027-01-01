package app.lawnchair.icons

import com.android.launcher3.graphics.ThemeManager
import dagger.Binds
import dagger.Module

@Module
interface ThemeManagerModule {
    @Binds
    fun bindThemeManager(manager: LawnchairThemeManager): ThemeManager
}
