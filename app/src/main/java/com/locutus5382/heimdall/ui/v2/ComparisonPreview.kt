package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.locutus5382.heimdall.engine.duko.AbPrintData
import com.locutus5382.heimdall.recording.ComparisonPdf

@Composable
internal fun ComparisonPreview(data: AbPrintData) {
    var page by remember(data.pages) { mutableIntStateOf(1) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 1..data.pages) HorizonChoice(page == i, { page = i }, { Text("Page $i") })
    }
    Canvas(Modifier.widthIn(max = 595.dp).fillMaxWidth().aspectRatio(595f / 842f)) {
        val target = drawContext.canvas.nativeCanvas
        val checkpoint = target.save()
        try {
            target.scale(size.width / 595f, size.height / 842f)
            target.clipRect(0,0,595,842)
            ComparisonPdf(data).render(target,page)
        } finally { target.restoreToCount(checkpoint) }
    }
}
