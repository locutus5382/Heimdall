package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.GameProfile
import com.locutus5382.heimdall.recording.GameProfileStore
import com.locutus5382.heimdall.recording.RecorderStatusHub
import kotlinx.coroutines.CancellationException

@Composable
internal fun ProfileEntry(history: ((String)->Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    HorizonAction({ open = true }) { Text("Game profiles") }
    if (open) ProfilesDialog(history=history) { open = false }
}

@Composable
internal fun ProfilesDialog(fromRun: Long? = null, history: ((String)->Unit)? = null, close: ()->Unit) {
    val app = LocalContext.current.applicationContext
    val store = remember(app) { GameProfileStore(app) }
    val state by RecorderStatusHub.state.collectAsStateWithLifecycle()
    val canUse = state is RecorderStatus.Idle || state is RecorderStatus.Finished
    var revision by remember { mutableIntStateOf(0) }
    val profiles = remember(revision) { store.all() }
    var editing by rememberSaveable(fromRun) { mutableStateOf(if (fromRun != null) "copy" else "") }
    var remove by remember { mutableStateOf<Pair<String,GameProfile>?>(null) }
    var status by remember { mutableStateOf("") }
    var seed by remember(fromRun) { mutableStateOf<DukoSessionContext?>(null) }
    var readError by remember(fromRun) { mutableStateOf(false) }
    LaunchedEffect(fromRun) {
        if (fromRun != null) try { seed = store.tags.get(fromRun) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { readError = true }
    }
    fun back() {
        if (editing.isEmpty() || editing == "copy") close() else editing = ""
    }
    Dialog(onDismissRequest = { back() },properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnClickOutside=false)) {
        Column(Modifier.fillMaxSize().background(V2Palette.background).imePadding().padding(14.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(when (editing) {
                    "" -> "Game profiles"
                    "copy" -> "Copy setup from run #$fromRun"
                    "new" -> "New profile"
                    else -> "Edit profile"
                },Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Bold,color=V2Palette.text)
                if (editing.isEmpty()) HorizonAction({ editing="new"; status="" }) { Text("+ New") }
                HorizonAction({ back() }) { Text(if (editing.isEmpty()) "Close" else "Cancel") }
            }
            if (status.isNotEmpty()) Text(status,color=V2Palette.cyan,fontSize=12.sp)
            if (editing.isNotEmpty()) {
                val existing = profiles.firstOrNull { it.first == editing }
                val start = when (editing) {
                    "copy" -> seed
                    "new" -> store.tags.readDraft()
                    else -> existing?.second?.tags
                }
                if (start == null) Text(if (readError) "Could not read run" else "Loading setup…",color=V2Palette.muted)
                else key(editing) {
                    ProfileEditor(store,existing?.second,start,profiles.filter { it.first != editing }.map { it.second.name }) { profile ->
                        store.save(existing?.first,profile)
                        revision++
                        editing = ""
                        status = "Saved · " + profile.name
                    }
                }
            } else {
                Text("Use once for the next run or keep the setup for future runs. These labels do not change device settings.",
                    color=V2Palette.muted,fontSize=12.sp)
                if (profiles.isEmpty()) Text("Create a profile here or copy a setup from Runs. Saved readings stay unchanged.",
                    color=V2Palette.text)
                if (!canUse) Text("Finish recording before applying a profile.",color=V2Palette.yellow)
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(profiles,key={ it.first }) { entry ->
                        val (id,p) = entry
                        V2Surface {
                            Text(p.name,color=V2Palette.text,fontWeight=FontWeight.Bold,fontSize=16.sp)
                            Text(listOf(p.tags.game,p.tags.emulator,p.tags.graphicsDriver,p.tags.tuningTool,p.tags.performanceMode,
                                p.tags.fanProfile).filter { it.isNotBlank() }.joinToString(" · "),color=V2Palette.cyan)
                            if (p.appearance != null) Text("Applies HUD appearance until you change it.",color=V2Palette.muted,fontSize=11.sp)
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                for (once in listOf(true,false)) HorizonAction({
                                    try {
                                        store.use(p,once)
                                        android.widget.Toast.makeText(app, if (once) "Next run · " + p.name else "Using " + p.name,
                                            android.widget.Toast.LENGTH_SHORT).show()
                                        close()
                                    } catch (_: IllegalStateException) { status = "Recording is active" }
                                    catch (_: IllegalArgumentException) { status = "Edit the stored HUD appearance before applying" }
                                },enabled=canUse) { Text(if (once) "Use once" else "Keep using") }
                                if (history != null && p.tags.game.isNotBlank()) HorizonAction({ history(p.tags.game); close() }) { Text("Game history") }
                                HorizonAction({ editing=id; status="" }) { Text("Edit") }
                                HorizonAction({ remove=entry }) { Text("Delete",color=V2Palette.coral) }
                            }
                        }
                    }
                }
                if (canUse && store.tags.readDraft().origin == com.locutus5382.heimdall.engine.duko.MeasurementOrigin.USER_DECLARED) {
                    HorizonAction({
                        store.tags.clearDraft()
                        close()
                    }) { Text("Clear setup for future runs") }
                }
            }
        }
        remove?.let { entry ->
            AlertDialog(onDismissRequest={ remove=null },title={ Text("Delete " + entry.second.name + "?") },
                text={ Text("Recordings and the current setup will stay intact.") },
                dismissButton={ HorizonAction({ remove=null }) { Text("Cancel") } },
                confirmButton={ HorizonAction({
                    store.remove(entry.first)
                    revision++
                    remove=null
                    status="Profile deleted"
                }) { Text("Delete") } })
        }
    }
}

@Composable
private fun ProfileEditor(store: GameProfileStore,original: GameProfile?,tags: DukoSessionContext,
                          names: List<String>,save: (GameProfile)->Unit) {
    var name by rememberSaveable { mutableStateOf(original?.name ?: listOf(tags.game,tags.emulator)
        .filter { it.isNotBlank() }.joinToString(" · ").take(64)) }
    var game by rememberSaveable { mutableStateOf(tags.game) }
    var runtime by rememberSaveable { mutableStateOf(tags.emulator) }
    var driver by rememberSaveable { mutableStateOf(tags.graphicsDriver) }
    var performance by rememberSaveable { mutableStateOf(tags.performanceMode) }
    var fan by rememberSaveable { mutableStateOf(tags.fanProfile) }
    var tool by rememberSaveable { mutableStateOf(tags.tuningTool) }
    var cluster by rememberSaveable { mutableStateOf(tags.clusterTuneEnabled) }
    var preset by rememberSaveable { mutableStateOf(tags.clusterTuneProfile) }
    var notes by rememberSaveable { mutableStateOf(tags.notes) }
    var appearance by rememberSaveable { mutableStateOf(original?.appearance) }
    val duplicate = names.any { it.equals(name.trim(),true) }
    val valid = !duplicate && name.isNotBlank() && runtime.isNotBlank()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Field("Profile name",name,64,Modifier.weight(1f)) { name=it }
            HorizonAction({
                save(GameProfile(name,tags.copy(game=game,emulator=runtime,graphicsDriver=driver,
                    performanceMode=performance,fanProfile=fan,tuningTool=tool,clusterTuneEnabled=cluster,
                    clusterTuneProfile=if (cluster == true) preset else "Unknown",notes=notes),appearance))
            },enabled=valid) { Text("Save profile") }
        }
        if (!valid) Text(if (duplicate) "Choose a unique profile name." else "Choose a profile name and runtime.",
            color=V2Palette.yellow,fontSize=12.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Field("Game (optional)",game,120,Modifier.weight(1f)) { game=it }
            Field("Emulator or runtime",runtime,120,Modifier.weight(1f)) { runtime=it }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            for (label in listOf("Eden","Peanuts Native","Xendroid+","Dolphin","PC emulation","Native Android"))
                HorizonChoice(runtime == label,{ runtime=label },{ Text(label) })
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Field("Driver",driver,120,Modifier.weight(1f)) { driver=it }
            Field("Performance mode",performance,80,Modifier.weight(1f)) { performance=it }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Field("Fan profile",fan,80,Modifier.weight(1f)) { fan=it }
            Field("Tuning tool",tool,80,Modifier.weight(1f)) { tool=it }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("ClusterTune",color=V2Palette.text)
            for ((value,label) in listOf(null to "Unknown",true to "On",false to "Off"))
                HorizonChoice(cluster == value,{ cluster=value },{ Text(label) })
            if (cluster == true) Field("Preset",preset,80,Modifier.width(180.dp)) { preset=it }
        }
        Field("Notes · resolution, frame cap, test scene",notes,1000,Modifier.fillMaxWidth()) { notes=it }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            HorizonAction({ appearance=store.capture() }) { Text(if (appearance == null) "Attach current HUD" else "Refresh HUD snapshot") }
            if (appearance != null) HorizonAction({ appearance=null }) { Text("Remove HUD") }
        }
        Text("The snapshot stores appearance and visible metrics. Lock, position, renderer and FPS access stay unchanged.",
            color=V2Palette.muted,fontSize=12.sp)
    }
}

@Composable
private fun Field(label: String,value: String,limit: Int,modifier: Modifier,change: (String)->Unit) {
    OutlinedTextField(value,{ change(it.take(limit)) },modifier,label={ Text(label) },singleLine=limit<1000,maxLines=if (limit<1000) 1 else 3)
}
