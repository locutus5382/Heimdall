package com.locutus5382.heimdall.engine

import java.io.InputStream

/** Summary of logged observations. A CSV row need not correspond to one frame. */
data class PcLog(val samples: Int, val mean: Double, val low: Double, val high: Double) {
    companion object {
        fun read(input: InputStream): PcLog {
            val reader = input.bufferedReader(Charsets.UTF_8)
            val row = StringBuilder()
            var bytes = 0
            var lines = 0
            var index = -1
            var width = 0
            var n = 0
            var total = 0.0
            var low = Double.POSITIVE_INFINITY
            var high = 0.0
            while (true) {
                val ch = reader.read()
                require(++bytes <= 8_388_608) { "Choose a smaller log (under 8 million characters)." }
                if (ch >= 0 && ch != 10) {
                    require(row.length < 8192) { "CSV line too long." }
                    row.append(ch.toChar())
                    continue
                }
                val line = row.toString().trim().removePrefix("\uFEFF")
                row.setLength(0)
                lines++
                if (line.isNotEmpty()) {
                    val fields = line.split(',')
                    if (index < 0) {
                        val names = fields.map { it.trim().trim('"').lowercase() }
                        if ("fps" in names && "frametime" in names) {
                            require(names.count { it == "fps" } == 1) { "Ambiguous FPS column." }
                            index = names.indexOf("fps")
                            width = names.size
                        }
                    } else {
                        require(fields.size == width) { "Column count changed on line $lines." }
                        val fps = fields[index].trim().trim('"').toDoubleOrNull()
                        require(fps != null && fps in 0.0..10000.0) { "Invalid FPS on line $lines." }
                        total += fps
                        low = minOf(low, fps)
                        high = maxOf(high, fps)
                        n++
                    }
                }
                require(index >= 0 || lines < 12) { "Expected MangoHud CSV with fps and frametime columns." }
                if (ch < 0) break
            }
            require(n > 0) { "No FPS samples. Choose a MangoHud CSV log." }
            return PcLog(n, total / n, low, high)
        }
    }
}
