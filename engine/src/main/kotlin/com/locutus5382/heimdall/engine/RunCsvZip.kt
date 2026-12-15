package com.locutus5382.heimdall.engine

import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One bounded stream per recording. A CSV writer may close its own entry stream. */
suspend fun writeRunCsvZip(ids: List<Long>, destination: OutputStream,
                           writeCsv: suspend (Long, OutputStream) -> Unit) {
    ZipOutputStream(destination.buffered()).use { zip ->
        require(ids.isNotEmpty() && ids.all { it > 0 })
        for (id in ids.distinct()) {
            currentCoroutineContext().ensureActive()
            zip.putNextEntry(ZipEntry("Heimdall-$id.csv"))
            writeCsv(id,object : FilterOutputStream(zip) {
                override fun write(bytes: ByteArray, off: Int, len: Int) = zip.write(bytes,off,len)
                override fun close() = flush()
            })
            zip.closeEntry()
        }
    }
}
