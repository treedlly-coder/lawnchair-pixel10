package app.lawnchair.data.folder

/**
 * A locked or inaccessible profile has no rows in the editor. Keep its stored component keys
 * among the reordered rows at save time, without resolving them into labels or icons.
 */
internal fun mergeFolderSelection(
    stored: List<String>,
    listed: Set<String>,
    selected: List<String>,
): List<String> {
    val chosen = selected.toHashSet()
    val order = selected.iterator()
    return buildList {
        for (key in stored.distinct()) {
            when {
                key !in listed -> add(key)
                key in chosen -> add(order.next())
            }
        }
        order.forEach { add(it) }
    }
}
