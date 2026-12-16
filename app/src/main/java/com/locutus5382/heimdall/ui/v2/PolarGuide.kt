package com.locutus5382.heimdall.ui.v2

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.locutus5382.heimdall.engine.GuideTopic
import com.locutus5382.heimdall.engine.guideSearch

@Composable
internal fun polarNavigation(selected: Boolean): Modifier {
    val progress = animateFloatAsState(if (selected) 1f else 0f,tween(200),label="Navigation")
    return Modifier.drawBehind {
        val f = progress.value
        if (f <= 0f) return@drawBehind
        val radius = CornerRadius(minOf(size.height/2,20.dp.toPx()))
        drawRoundRect(V2Palette.electric.copy(alpha=.21f*f),cornerRadius=radius)
        val inset = 1.dp.toPx()
        val path = Path().apply {
            addRoundRect(RoundRect(Rect(inset,inset,size.width-inset,size.height-inset),radius))
        }
        val meter = PathMeasure().apply { setPath(path,true) }
        val edge = Path()
        meter.getSegment(0f,meter.length*f,edge,true)
        drawPath(edge,lerp(V2Palette.cyan,V2Palette.electric,f),style=Stroke(1.4.dp.toPx(),cap=StrokeCap.Round))
    }
}

@Composable
private fun Explanation(topic: GuideTopic) {
    Text(topic.meaning,color=V2Palette.text,lineHeight=21.sp,fontSize=14.sp)
    Text("How to read it",color=V2Palette.teal,fontWeight=FontWeight.Bold)
    Text(topic.example,color=V2Palette.text,lineHeight=21.sp,fontSize=14.sp)
    Text("Keep in mind",color=V2Palette.yellow,fontWeight=FontWeight.Bold)
    Text(topic.limit,color=V2Palette.muted,lineHeight=21.sp,fontSize=14.sp)
}

@Composable
internal fun MeasurementGuide(initial: GuideTopic = GuideTopic.START) {
    var search by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(initial.name) }
    val results = remember(search) { guideSearch(search) }
    OutlinedTextField(search,{ search=it.take(80) },Modifier.fillMaxWidth(),
        label={ Text("Search the measurement guide") },singleLine=true,
        trailingIcon=if (search.isEmpty()) null else { { HorizonAction({ search="" }) { Text("Clear") } } })
    if (results.isEmpty()) Text("No matches. Try FPS, P95 or RAM.",color=V2Palette.muted)
    results.forEach { topic ->
        key(topic) {
            val active = topic.name == selected
            Column(Modifier.fillMaxWidth().horizonCard().animateContentSize(tween(190)).padding(10.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().clickable { selected=if (active) "" else topic.name }.padding(vertical=9.dp)) {
                    Text(topic.title,Modifier.weight(1f),color=if (active) V2Palette.cyan else V2Palette.text,
                        fontWeight=FontWeight.SemiBold)
                    Text(if (active) "−" else "+",color=V2Palette.cyan)
                }
                if (active) Explanation(topic)
            }
        }
    }
}

@Composable
internal fun MetricInfo(topic: GuideTopic) {
    var open by rememberSaveable(topic.name) { mutableStateOf(false) }
    HorizonAction({ open=true },Modifier.semantics { contentDescription="About " + topic.title }) {
        Text("ⓘ",color=V2Palette.cyan,fontSize=17.sp)
    }
    if (!open) return
    Dialog(onDismissRequest={ open=false },properties=DialogProperties(usePlatformDefaultWidth=false)) {
        var all by rememberSaveable { mutableStateOf(false) }
        val slide = remember { Animatable(1f) }
        LaunchedEffect(Unit) { slide.animateTo(0f,tween(230)) }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().clickable { open=false })
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().widthIn(max=406.dp).fillMaxWidth()
                .offset { IntOffset((slide.value*410.dp.toPx()).toInt(),0) }
                .background(V2Palette.panel).clickable(enabled=false) {}.padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if (all) "Measurement guide" else topic.title,Modifier.weight(1f),
                        color=V2Palette.cyan,fontWeight=FontWeight.Bold,fontSize=18.sp)
                    HorizonAction({ open=false }) { Text("Close") }
                }
                key(all) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        if (all) MeasurementGuide(topic) else {
                            Explanation(topic)
                            HorizonAction({ all=true }) { Text("All measurements →") }
                        }
                    }
                }
            }
        }
    }
}

/** One short transition on explicit navigation. Live readings never restart it. */
@Composable
internal fun Modifier.polarReveal(key: Any): Modifier {
    val progress = remember(key) { Animatable(.72f) }
    LaunchedEffect(key) { progress.animateTo(1f,tween(160)) }
    return graphicsLayer { alpha=progress.value }
}
