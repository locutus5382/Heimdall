package com.locutus5382.heimdall.engine

import com.locutus5382.heimdall.engine.duko.PrintPolls
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RunCsvZipTest {
    @Test fun multiRunWritersCanCloseTheirOwnStream() = runBlocking {
        val output = ByteArrayOutputStream()
        writeRunCsvZip(listOf(8L,3L,8L),output) { id, stream ->
            stream.bufferedWriter().use { it.write("id,temperature\n$id,37°C\n") }
        }
        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            for (id in listOf(8,3)) {
                assertEquals("Heimdall-$id.csv",zip.nextEntry.name)
                assertEquals("id,temperature\n$id,37°C\n",zip.readBytes().decodeToString())
            }
            assertNull(zip.nextEntry)
        }
    }
    @Test fun writerFailureIsNotReportedAsSuccess() = runBlocking {
        val result = runCatching {
            writeRunCsvZip(listOf(1L,2L),ByteArrayOutputStream()) { id,_ -> check(id != 2L) }
        }
        assertTrue(result.isFailure)
    }
    @Test fun pdfDoesNotStretchLastPollPastGaps() {
        assertEquals(60000L,PrintPolls("a",listOf(5000L to 30.0),60000L).axisEndMs)
        assertEquals(5000L,PrintPolls("b",listOf(5000L to 30.0),100L).axisEndMs)
    }
}
