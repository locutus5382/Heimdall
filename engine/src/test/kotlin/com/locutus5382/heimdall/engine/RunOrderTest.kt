package com.locutus5382.heimdall.engine

import org.junit.Test
import org.junit.Assert.assertEquals

class RunOrderTest {
    private val keys = listOf("a","b","c","d")
    @Test fun newAndDeleted() = assertEquals(listOf("a","c","d","b"),
        libraryOrder(keys,listOf("d","gone","b","b")))
    @Test fun filteredDrag() = assertEquals(listOf("c","b","d","a"),
        moveInLibrary(keys,listOf("a","c","d"),"a","d"))
    @Test fun reverseDrag() = assertEquals(listOf("d","a","b","c"),moveInLibrary(keys,keys,"d","a"))
    @Test fun staleSelection() = assertEquals(keys,moveInLibrary(keys,listOf("a","gone"),"gone","a"))
}
