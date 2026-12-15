package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class LinkedFpsTest {
    private val a = LinkedFps(LinkedFps.Source.PEANUTS,"ABCDEF0123456789",100,59.0,41.0)
    private val x = LinkedFps(LinkedFps.Source.XENDROID,"ABCDEF01",90,42.0)
    @Test fun persistence() {
        for (f in listOf(a,x,x.copy(titleId=null,complete=false))) assertEquals(f,LinkedFps.decode(f.encode()))
        for (bad in listOf(null,"",a.encode().replace("59.0","NaN"),"bad|data")) assertNull(LinkedFps.decode(bad))
    }
    @Test fun withheld() {
        for (b in listOf(null,a.copy(titleId=null),a.copy(titleId="0000000000000000"),x,a.copy(seconds=0)))
            assertFalse(LinkedFps.difference(a,b).startsWith("B"))
        assertFalse(LinkedFps.difference(x,x.copy(fps=240.0)).startsWith("B"))
        assertFalse(LinkedFps.difference(x,x.copy(complete=false)).startsWith("B"))
        assertFalse(LinkedFps.difference(a,a,false).startsWith("B"))
    }
    @Test fun likeForLike() {
        assertEquals("B − A    Average +1.0 FPS   ·   1% low -2.0 FPS",LinkedFps.difference(a,a.copy(fps=60.0,low=39.0)))
        assertEquals("B − A    Guest median -42.0 FPS",LinkedFps.difference(x,x.copy(fps=0.0)))
        assertEquals("B − A    1% low +0.0 FPS",LinkedFps.difference(a,a.copy(fps=null)))
    }
}
