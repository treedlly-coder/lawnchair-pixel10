package app.lawnchair.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import androidx.core.content.ContextCompat
import com.android.launcher3.util.MainThreadInitializedObject
import com.android.launcher3.util.SafeCloseable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface FileAccessState {
    data object Full : FileAccessState
    data object Denied : FileAccessState
}

/** Only wallpaper backup, preview and blur can request these optional permissions. */
class FileAccessManager private constructor(private val context: Context) : SafeCloseable {
    private val storage = MutableStateFlow<FileAccessState>(FileAccessState.Denied)
    private val wallpaper = MutableStateFlow<FileAccessState>(FileAccessState.Denied)
    val allFilesAccessState: StateFlow<FileAccessState> = storage
    val wallpaperAccessState: StateFlow<FileAccessState> = wallpaper

    init {
        refresh()
    }

    fun refresh() {
        val fullAccess = Environment.isExternalStorageManager()
        storage.value = if (fullAccess) FileAccessState.Full else FileAccessState.Denied
        wallpaper.value = if (
            fullAccess && checkPermission(Manifest.permission.READ_MEDIA_IMAGES) &&
            checkPermission(Manifest.permission.READ_MEDIA_VIDEO)
        ) {
            FileAccessState.Full
        } else {
            FileAccessState.Denied
        }
    }

    private fun checkPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission,
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun close() {}

    companion object {
        @JvmField
        val INSTANCE = MainThreadInitializedObject(::FileAccessManager)

        @JvmStatic
        fun getInstance(context: Context) = INSTANCE.get(context)!!
    }
}
