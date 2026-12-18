package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class PcLogTest {
    private fun parse(s: String) = PcLog.read(s.byteInputStream())
    @Test fun metadataAndNoFinalNewline() {
        assertEquals(PcLog(3,30.0,0.0,60.0),
            parse("os,cpu\nlinux,test\nframetime,FPS,elapsed\r\n16,60,1\n30,30,2\n0,0,3"))
    }
    @Test fun bomAndQuotedHeaders() {
        assertEquals(60.5,parse("\uFEFF\"fps\",frametime\n60.5,16\n").mean,0.0)
    }
    @Test fun rejectUnrelatedOrDamagedLogs() {
        for (s in listOf("fps\n60","fps,frametime\n","fps,frametime\nNaN,0",
            "fps,frametime\n-1,10","fps,fps,frametime\n1,2,3","fps,frametime\n60,16\n30",
            "x".repeat(8193))) assertTrue(runCatching { parse(s) }.isFailure)
    }
}
