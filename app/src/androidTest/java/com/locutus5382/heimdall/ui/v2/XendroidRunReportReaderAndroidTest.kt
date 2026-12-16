package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class XendroidRunReportReaderAndroidTest {
    private fun zip(json: String, entry: String = "run-report.json"): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use {
            it.putNextEntry(ZipEntry(entry))
            it.write(json.toByteArray(Charsets.UTF_8))
            it.closeEntry()
        }
        return buffer.toByteArray()
    }

    private fun report(bins: String): String = """
        {"version":1,"run":{"titleId":"4d5307e6","state":"ENDED",
        "buildVersion":"v0.5.1","performance":{"version":1,
        "frameTimeHistogramMs":[$bins]}}}
    """.trimIndent()

    @Test fun onlyRunBoundariesCanSupplyClockEvidence() {
        val bins = List(17) { if (it == 16) "100" else "0" }.joinToString(",")
        val created = report(bins).replace("{\"version\":1,\"run\"", "{\"version\":1,\"createdAt\":1797000009999,\"run\"")
        fun read(raw: String) = XendroidRunReportReader.read(ByteArrayInputStream(zip(raw)))
        assertTrue(read(created).clock == null)
        val timed = created.replace("\"titleId\"", "\"startedAt\":1797000000000,\"endedAt\":1797000005000,\"titleId\"")
        assertEquals(1797000005000L,read(timed).clock?.end)
        assertTrue(read(timed.replace("1797000005000","1797000000000")).clock == null)
    }

    @Test fun importGuestMedianSeparatelyFromFrameTime() {
        val bins = List(17) { if (it == 16) "100" else "0" }.joinToString(",")
        val fps = List(61) { if (it == 60) "5" else "0" }.joinToString(",")
        val json = report(bins).replace("\"frameTimeHistogramMs\"", "\"fpsHistogram\":[$fps],\"frameTimeHistogramMs\"")
        val item = XendroidRunReportReader.read(ByteArrayInputStream(zip(json)))
        assertEquals("60 FPS", item.guest?.label)
        assertEquals(5L,item.guest?.seconds)
        assertEquals(100L,item.bounds.measuredGuestFrames)
    }

    @Test fun trimmedXendroidFrameHistogramIsImportedCorrectly() {
        val hist = List(17) { if (it == 16) "100" else "0" }.joinToString(",")
        val item = XendroidRunReportReader.read(ByteArrayInputStream(zip(report(hist))))
        assertEquals("4D5307E6", item.titleId)
        assertEquals("ENDED", item.runState)
        assertEquals("v0.5.1", item.upstreamBuild)
        assertEquals(100L, item.bounds.measuredGuestFrames)
        assertEquals(17, item.bounds.p99UpperMs)
    }

    @Test fun rejectsWrongEntryAndMissingFramesWithoutInventingZeros() {
        val hist = List(17) { if (it == 16) "100" else "0" }.joinToString(",")
        assertTrue(runCatching {
            XendroidRunReportReader.read(ByteArrayInputStream(zip(report(hist), "timeline.txt")))
        }.isFailure)
        assertTrue(runCatching {
            XendroidRunReportReader.read(ByteArrayInputStream(zip(report(""))))
        }.isFailure)
    }

    @Test fun rejectsCoercedSchemaVersions() {
        val valid = report("100")
        for (invalid in listOf("1.5", "\"1\"", "null", "true")) {
            val malformed = valid.replace("\"version\":1", "\"version\":$invalid")
            assertTrue(runCatching {
                XendroidRunReportReader.read(ByteArrayInputStream(zip(malformed)))
            }.isFailure)
        }
    }

    @Test fun nullMetadataRemainsUnavailable() {
        val json = report("100").replace("\"v0.5.1\"", "null")
        val item = XendroidRunReportReader.read(ByteArrayInputStream(zip(json)))
        assertEquals(null, item.upstreamBuild)
    }

    @Test fun boundedDecodeRejectsZipBombAndMalformedHistogram() {
        val huge = " ".repeat(550_000)
        assertTrue(runCatching {
            XendroidRunReportReader.read(ByteArrayInputStream(zip(huge)))
        }.isFailure)
        assertTrue(runCatching {
            XendroidRunReportReader.read(ByteArrayInputStream(zip(report("-1,100"))))
        }.isFailure)
    }
}
