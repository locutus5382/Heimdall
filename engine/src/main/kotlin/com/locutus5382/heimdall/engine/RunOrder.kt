package com.locutus5382.heimdall.engine

/** New recordings appear above the existing order. Stale keys are discarded. */
fun libraryOrder(current: List<String>, saved: List<String>): List<String> {
    val live = current.toSet()
    val known = saved.filterTo(linkedSetOf()) { it in live }
    return current.filterNot { it in known } + known
}

/** Move only the visible subset. Hidden rows keep their slots. */
fun moveInLibrary(all: List<String>, visible: List<String>, from: String, to: String): List<String> {
    val i = visible.indexOf(from)
    val j = visible.indexOf(to)
    if (i < 0 || j < 0 || i == j) return all
    val slots = visible.toSet()
    if (slots.size != visible.size || all.filter { it in slots } != visible) return all
    val moved = visible.toMutableList()
    moved.add(j,moved.removeAt(i))
    val iterator = moved.iterator()
    return all.map { if (it in slots) iterator.next() else it }
}
