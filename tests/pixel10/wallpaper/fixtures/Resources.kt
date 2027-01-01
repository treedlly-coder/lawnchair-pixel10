package android.content.res

class Resources {
    val displayMetrics get() = this
    val density = 2f
    fun getIdentifier(name: String, type: String, pkg: String) = 0
    fun getFloat(id: Int) = 1f
    companion object {
        fun getSystem() = Resources()
    }
}
