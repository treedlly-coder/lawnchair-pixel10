import app.lawnchair.data.folder.mergeFolderSelection

fun main() {
    // The same activity in multiple profiles must remain independently selectable.
    val main = "pkg/Activity#0"
    val work = "pkg/Activity#10"
    val private = "pkg/Activity#11"
    val other = "other/Activity#0"
    val stored = listOf(main, work, other, private)
    val listed = setOf(main, other)
    check(mergeFolderSelection(stored, listed, listOf(other, main)) == listOf(other, work, main, private))
    check(mergeFolderSelection(stored, listed, listOf(other)) == listOf(work, other, private))
    check(mergeFolderSelection(stored, listed, emptyList()) == listOf(work, private))
    check(mergeFolderSelection(stored, stored.toSet(), emptyList()).isEmpty())

    val inventory = stored + "new/Activity#0"
    fun subset(bits: Int) = inventory.filterIndexed { index, _ -> bits and (1 shl index) != 0 }
    var cases = 0
    for (visibleMask in 0 until (1 shl inventory.size)) {
        val visible = subset(visibleMask).toSet()
        for (chosenMask in 0 until (1 shl inventory.size)) {
            val selected = subset(chosenMask).filter { it in visible }.reversed()
            val result = mergeFolderSelection(stored, visible, selected)
            check(result.filter { it in visible } == selected)
            check(result.filterNot { it in visible } == stored.filterNot { it in visible })
            check(result == result.distinct())
            check(result == mergeFolderSelection(result, visible, selected))
            cases++
        }
    }
    println("PASS $cases folder selection combinations with unavailable profiles")
}
