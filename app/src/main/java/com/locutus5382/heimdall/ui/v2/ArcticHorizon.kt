package com.locutus5382.heimdall.ui.v2

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.engine.duko.*
import com.locutus5382.heimdall.recording.*
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import kotlin.math.*

/** Static contours. Only the small Live header owns this artwork. */
internal fun Modifier.arcticSky() = drawWithCache {
    val w = size.width
    val h = size.height
    val center = Offset(w*.76f, h*.61f)
    val aura = Brush.radialGradient(listOf(Color(0xff19569a),Color(0xff0c2343),Color.Transparent),
        center, max(w*.32f, h*.8f))
    val fade = Brush.horizontalGradient(listOf(V2Palette.background, V2Palette.background.copy(alpha=.96f),
        Color.Transparent), endX=w*.74f)
    val contours = Array(3) { k ->
        Path().apply {
            for (i in 0..15) {
                for (j in 0..110) {
                    val x = .3f+j*.0064f
                    val z = x + i*.002f
                    val y = .49f + k*.088f + i*.014f + .085f*sin(z*18+k*.7f) +
                        .057f*cos(z*29-k*.4f) - max(z-.77f,0f)*.85f
                    if (j==0) moveTo(x*w,y*h) else lineTo(x*w,y*h)
                }
            }
        }
    }
    val inks = listOf(Color(0xff457be3),Color(0xff298aff),Color(0xff83e5ff))
    onDrawBehind {
        drawRect(aura)
        drawCircle(V2Palette.cyan.copy(.24f),h*.48f,center,style=Stroke(1f))
        contours.forEachIndexed { index,path -> drawPath(path,inks[index].copy(.64f),style=Stroke(.6.dp.toPx())) }
        drawRect(fade)
    }
}

@Composable
internal fun recordingDraft(): DukoSessionContext {
    val app = LocalContext.current.applicationContext
    val store = remember { DukoSessionContextStore(app) }
    var value by remember { mutableStateOf(store.readDraft()) }
    DisposableEffect(store) {
        val prefs = app.getSharedPreferences("duko_next_session_v1",Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> value = store.readDraft() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        value = store.readDraft()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

@Composable
internal fun TagStrip(draft: DukoSessionContext, lastId: Long) {
    val app = LocalContext.current.applicationContext
    val store = remember { DukoSessionContextStore(app) }
    val prefs = remember { app.getSharedPreferences("horizon_tags",Context.MODE_PRIVATE) }
    var recent by remember { mutableStateOf(emptyList<SavedSession>()) }
    var open by remember { mutableStateOf<TagField?>(null) }
    var custom by remember { mutableStateOf<TagField?>(null) }
    var repeat by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    fun editable(): Boolean = when (RecorderStatusHub.state.value) {
        RecorderStatus.Idle, is RecorderStatus.Finished -> true
        else -> false
    }
    LaunchedEffect(lastId) {
        try {
            recent = SessionArchive(app).recent(40).filter {
                it.samples>0 && it.reason=="COMPLETED" && it.runName(emptyMap()).isNotBlank()
            }.distinctBy { listOf(it.game,it.emulator,it.driver,it.tuning) }.take(6)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { recent = emptyList() }
    }
    fun saved(field: TagField): List<String> {
        val array = runCatching { JSONArray(prefs.getString(field.name,"[]")) }.getOrNull() ?: return emptyList()
        return List(array.length()) { array.optString(it) }.filter { it.isNotBlank() }
    }
    fun save(field: TagField, value: String) {
        if (!editable()) return
        val before = store.readDraft()
        var next = field.applyTo(before,value)
        if (field == TagField.EMULATOR && next.emulator != before.emulator) {
            next = next.copy(graphicsDriver = prefs.getString("driver/"+next.emulator,"").orEmpty())
        }
        val clean = field.value(next)
        val edit = prefs.edit()
        if (clean.isNotBlank()) edit.putString(field.name,
            JSONArray((listOf(clean)+saved(field)).distinctBy { it.lowercase() }.take(60)).toString())
        if (field == TagField.DRIVER && next.emulator.isNotBlank())
            edit.putString("driver/"+next.emulator,next.graphicsDriver)
        edit.apply()
        store.saveDraft(next)
        revision++
        open = null
    }
    Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Quick setup",Modifier.weight(1f),color=V2Palette.text,fontWeight=FontWeight.Bold)
        if (recent.isNotEmpty()) Box {
            HorizonAction({repeat=true}) { Text("Recent setups  ▾",color=V2Palette.cyan) }
            DropdownMenu(expanded=repeat,onDismissRequest={repeat=false}) {
                recent.forEachIndexed { index,run ->
                    DropdownMenuItem(text={ Text((if(index==0) "Last  ·  " else "")+run.runName(emptyMap())) },
                        onClick={
                            repeat=false
                            if(editable()) {
                                val next = TagField.TUNING.applyTo(store.readDraft().copy(game=run.game,
                                    emulator=run.emulator,graphicsDriver=run.driver,clusterTuneProfile="Unknown"),run.tuning)
                                store.saveDraft(next)
                            }
                        })
                }
            }
        }
        ProfileEntry()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if(maxWidth >= 540.dp) 4 else 2
        Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
            TagField.entries.chunked(columns).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    group.forEach { field ->
                        val v = field.value(draft)
                        val emptyGame = field==TagField.GAME && v.isEmpty()
                        Box(Modifier.weight(if(emptyGame && columns==4) .72f else 1f)) {
                            val touch = remember(field) { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Row(Modifier.fillMaxWidth().then(pressFeedback(touch)).heightIn(min=64.dp)
                                .background(if(emptyGame) Color.Transparent else Color(0xff132339), RoundedCornerShape(14.dp))
                                .border(1.dp,if(open==field) V2Palette.cyan else V2Palette.divider.copy(.4f),RoundedCornerShape(14.dp))
                                .v2FocusOutline().clickable(touch,null) { open=field }.padding(horizontal=12.dp,vertical=7.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    if(!emptyGame) Text(field.title,color=V2Palette.muted,fontSize=12.sp)
                                    Text(if(emptyGame) "+ Add game" else v.ifBlank { "Choose" },
                                        color=if(v.isBlank()) V2Palette.cyan else V2Palette.text,
                                        fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                }
                                if(!emptyGame) Text("⌄",color=V2Palette.cyan)
                            }
                            if(open==field) {
                                val items = remember(field,revision,v) {
                                    (saved(field)+listOf(v)+field.presets).filter(String::isNotBlank).distinctBy { it.lowercase() }
                                }
                                DropdownMenu(expanded=true,onDismissRequest={open=null},modifier=Modifier.width(310.dp).heightIn(max=340.dp)) {
                                    DropdownMenuItem(text={Text("+ Custom "+field.title.lowercase(),color=V2Palette.cyan)},onClick={
                                        text="";custom=field;open=null
                                    })
                                    if(v.isNotBlank()) DropdownMenuItem(text={Text("Clear selection")},onClick={save(field,"")})
                                    items.forEach { item ->
                                        DropdownMenuItem(text={Text((if(item==v) "✓  " else "")+item,color=if(item==v) V2Palette.cyan else V2Palette.text)},
                                            onClick={save(field,item)}, trailingIcon=if(item in field.presets) null else ({
                                                TextButton(onClick={
                                                    prefs.edit().putString(field.name,JSONArray(saved(field)-item).toString()).apply()
                                                    if(field==TagField.DRIVER && draft.emulator.isNotEmpty() &&
                                                        prefs.getString("driver/"+draft.emulator,null)==item)
                                                        prefs.edit().remove("driver/"+draft.emulator).apply()
                                                    if(item==v) save(field,"")
                                                    revision++
                                                }) { Text("Remove") }
                                            }))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    custom?.let { field ->
        AlertDialog(onDismissRequest={custom=null},title={Text("Add "+field.title.lowercase())},
            text={ OutlinedTextField(text,{text=it.take(if(field==TagField.TUNING) 80 else 120)},
                singleLine=true,label={Text("Name or version")},supportingText={Text("Recording label only. Device settings stay unchanged.")}) },
            confirmButton={TextButton(enabled=text.isNotBlank(),onClick={save(field,text);custom=null}){Text("Add & select")}},
            dismissButton={TextButton(onClick={custom=null}){Text("Cancel")}})
    }
}
