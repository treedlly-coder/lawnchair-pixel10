package app.lawnchair.util

enum class FileAccessState { Full, Denied }
object FileAccessManager {
    fun getInstance(context: Any) = this
    fun refresh() {}
    val wallpaperAccessState get() = this
    val value = FileAccessState.Denied
}
