package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PeanutsRunReportReaderAndroidTest {
    private val sample = """{"report":1,"title_id":"0100000000010000","name":"Example","played_s":600,"fps_avg":58.4,"fps_low1":-1,"stutters":0,"watts_avg":-1,"wh_used":0,"soc_peak":68,"fps":[60,null,42]}"""
    private fun parse(text: String) = PeanutsRunReportReader.read(text.byteInputStream())
    @Test fun preservesMissingAndHistoryOrder() {
        val r = parse(sample)
        assertEquals(58.4, r.fpsAverage!!, 0.001)
        assertNull(r.reportedLow1)
        assertNull(r.wattsAverage)
        assertEquals(listOf(60.0, null, 42.0), r.fpsHistory)
        assertEquals(0L, r.stutters!!)
    }
    @Test fun rejectsMalformedAndOversizedInputs() {
        listOf(sample.replace("\"report\":1", "\"report\":2"),
            sample.replace("58.4", "\"58.4\""), sample + "{}",
            sample.replace("[60,null,42]", "[" + List(121) { "60" }.joinToString(",") + "]"),
            sample.dropLast(1) + ",\"nested\":" + "[".repeat(200) + "0" + "]".repeat(200) + "}",
            " ".repeat(65537)).forEach {
            try { parse(it); fail("accepted invalid report") } catch (_: IllegalArgumentException) {}
        }
    }
}
