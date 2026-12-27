package com.example.ui.components

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.data.StudioProjectEntity
import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.FaceExpression
import com.example.model.StudioUiState
import com.example.model.TimelineEvent
import com.example.model.WhisperModelOption
import com.example.ui.theme.BoyBlue
import com.example.ui.theme.GirlPink
import com.example.ui.theme.RecordRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.SunYellow
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThirdMint
import java.io.File
import java.util.Locale

@Composable
fun SubtitleManagerDialog(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onPickSrt: () -> Unit,
    onApplyVadLines: (String) -> Unit,
    onAddManualCue: (String) -> Unit,
    onShiftAll: (Long) -> Unit,
    onUpdateCue: (Long, String) -> Unit,
    onCycleSpeaker: (Long) -> Unit,
    onDeleteCue: (Long) -> Unit,
    onPlayDialogue: () -> Unit,
    onExportSrt: () -> Unit,
    onOpenWhisper: () -> Unit
) {
    var rawLines by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("🎬 সাবটাইটেল ও ডায়ালগ স্টুডিও", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    StudioChip("📂 SRT আপলোড", true, BoyBlue, onPickSrt)
                    StudioChip("🧠 Whisper বড় মডেল", state.whisperState.isModelCached, ThirdMint, onOpenWhisper)
                    if (state.subtitles.isNotEmpty()) {
                        StudioChip("⏪ -০.৫ সে.", false, SunYellow, { onShiftAll(-500L) })
                        StudioChip("⏩ +০.৫ সে.", false, SunYellow, { onShiftAll(500L) })
                        StudioChip("📤 SRT সেভ", false, BoyBlue, onExportSrt)
                    }
                }

                OutlinedTextField(
                    value = rawLines,
                    onValueChange = { rawLines = it },
                    label = { Text("ডায়ালগ লিখুন (প্রতি লাইনে একটি)") },
                    supportingText = {
                        Text(
                            "যেমন: \"মেয়ে: কেমন আছো?\" বা \"ছেলে: ভালো আছি!\" — অডিও ছাড়াও চলবে।",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("dialogue_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (rawLines.isNotBlank()) { onApplyVadLines(rawLines); rawLines = "" }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GirlPink),
                        modifier = Modifier.weight(1.3f).testTag("apply_vad_button")
                    ) { Text("🎙 ডায়ালগ বসাও", fontWeight = FontWeight.Bold, maxLines = 1) }
                    Button(
                        onClick = {
                            if (rawLines.isNotBlank()) { onAddManualCue(rawLines.lines().first()); rawLines = "" }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ThirdMint),
                        modifier = Modifier.weight(1f).testTag("add_manual_cue_button")
                    ) { Text("+ লাইন যোগ", color = Color.Black, fontWeight = FontWeight.Bold, maxLines = 1) }
                }

                if (state.subtitles.isNotEmpty()) {
                    Button(
                        onClick = onPlayDialogue,
                        colors = ButtonDefaults.buttonColors(containerColor = SunYellow),
                        modifier = Modifier.fillMaxWidth().testTag("play_dialogue_button")
                    ) {
                        Text("▶ ডায়ালগ চালাও (অটো অভিনয়)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }

                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.subtitles, key = { it.id }) { cue ->
                        var edit by remember(cue.id, cue.text) { mutableStateOf(cue.text) }
                        val (speakerLabel, speakerColor) = when (cue.speaker) {
                            CharacterId.GIRL -> "👧 মেয়ে" to GirlPink
                            CharacterId.BOY -> "👦 ছেলে" to BoyBlue
                            CharacterId.THIRD -> "🎭 তৃতীয়" to ThirdMint
                            null -> "🔄 অটো" to SunYellow
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(StudioSurfaceHigh).padding(6.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    String.format(Locale.US, "%.1fs", cue.startMs / 1000f),
                                    fontSize = 10.sp, color = SunYellow, fontWeight = FontWeight.Bold
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onCycleSpeaker(cue.id) }
                                        .testTag("cue_speaker_chip_${cue.id}")
                                ) {
                                    Text(
                                        speakerLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (cue.speaker == null) Color.Black else Color.White,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(speakerColor)
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = edit,
                                onValueChange = { edit = it; onUpdateCue(cue.id, it) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onDeleteCue(cue.id) }
                                    .testTag("cue_delete_${cue.id}")
                            ) {
                                Text("🗑", fontSize = 14.sp)
                            }
                        }
                    }
                }

                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("বন্ধ করুন") }
            }
        }
    }
}

@Composable
fun WhisperModelDialog(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onSelectModel: (WhisperModelOption) -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteCache: () -> Unit,
    onTranscribe: () -> Unit
) {
    val ws = state.whisperState
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("whisper.cpp বড় বাংলা মডেল", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    text = if (ws.isNativeEngineReady) "✅ NDK whisper.cpp ইঞ্জিন সক্রিয়"
                    else "ℹ️ NDK (libwhisper_jni.so) বিল্ডে যুক্ত হলে অফলাইনে চলবে। মডেল একবার ডাউনলোড করলেই স্থায়ীভাবে ক্যাশে থাকে।",
                    fontSize = 12.sp,
                    color = if (ws.isNativeEngineReady) ThirdMint else SunYellow
                )

                WhisperModelOption.entries.forEach { opt ->
                    val selected = ws.selectedModel == opt
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) BoyBlue.copy(alpha = 0.25f) else StudioSurfaceHigh)
                            .clickable { onSelectModel(opt) }
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opt.displayNameBn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            val cachedTxt = if (selected && ws.isModelCached && ws.modelCacheSizeMb > 0f) {
                                " · ক্যাশ: %.0f MB".format(ws.modelCacheSizeMb)
                            } else ""
                            Text("আকার: ~${opt.approxSizeMb} MB$cachedTxt", fontSize = 11.sp, color = TextSecondary)
                        }
                        if (selected) {
                            Text(if (ws.isModelCached) "✅ ক্যাশে আছে" else "নির্বাচিত", fontSize = 11.sp, color = ThirdMint, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (ws.isDownloading) {
                    LinearProgressIndicator(progress = { ws.downloadPercent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                if (ws.isTranscribing) {
                    LinearProgressIndicator(progress = { ws.transcribePercent / 100f }, color = ThirdMint, modifier = Modifier.fillMaxWidth())
                }
                if (ws.statusMessageBn.isNotBlank()) {
                    Text(ws.statusMessageBn, fontSize = 12.sp, color = SunYellow)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    when {
                        ws.isDownloading -> {
                            Button(
                                onClick = onCancelDownload,
                                colors = ButtonDefaults.buttonColors(containerColor = RecordRed),
                                modifier = Modifier.weight(1f)
                            ) { Text("⏹ থামান", fontWeight = FontWeight.Bold) }
                        }
                        !ws.isModelCached -> {
                            Button(
                                onClick = onDownload,
                                colors = ButtonDefaults.buttonColors(containerColor = BoyBlue),
                                modifier = Modifier.weight(1f)
                            ) { Text("⬇ ডাউনলোড (Wi-Fi)", fontWeight = FontWeight.Bold) }
                        }
                        else -> {
                            Button(
                                onClick = onTranscribe,
                                enabled = !ws.isTranscribing,
                                colors = ButtonDefaults.buttonColors(containerColor = ThirdMint),
                                modifier = Modifier.weight(1f)
                            ) { Text("⚡ অটো সাবটাইটেল", color = Color.Black, fontWeight = FontWeight.Bold) }
                            OutlinedButton(onClick = onDeleteCache) { Text("মুছুন", color = RecordRed) }
                        }
                    }
                }

                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("বন্ধ করুন") }
            }
        }
    }
}

@Composable
fun TimelineEditorDialog(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onAddEvent: (TimelineEvent) -> Unit,
    onRemoveEvent: (Long) -> Unit,
    onUndoLast: () -> Unit
) {
    var timeSec by remember { mutableStateOf("0") }
    var durationSec by remember { mutableStateOf("2") }
    var target by remember { mutableStateOf(CharacterId.GIRL) }
    var action by remember { mutableStateOf(CharacterAction.WAVE_RIGHT) }
    var face by remember { mutableStateOf(FaceExpression.HAPPY) }
    var bubble by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("টাইমলাইন স্ক্রিপ্ট এডিটর", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    if (state.timelineEvents.isNotEmpty()) {
                        StudioChip("↩ আনডু", false, SunYellow, onUndoLast)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = timeSec, onValueChange = { timeSec = it.filter(Char::isDigit) }, label = { Text("শুরু (সে.)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = durationSec, onValueChange = { durationSec = it.filter(Char::isDigit) }, label = { Text("সময় (সে.)") }, modifier = Modifier.weight(1f), singleLine = true)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    CharacterId.entries.forEach { id -> StudioChip(id.labelBn, target == id, GirlPink, { target = id }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    CharacterAction.entries.forEach { act -> StudioChip(act.labelBn, action == act, BoyBlue, { action = act }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FaceExpression.entries.forEach { f -> StudioChip("${f.emoji} ${f.labelBn}", face == f, SunYellow, { face = f }) }
                }
                OutlinedTextField(value = bubble, onValueChange = { bubble = it }, label = { Text("বাবল লেখা (ঐচ্ছিক)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Button(
                    onClick = {
                        val sMs = (timeSec.toLongOrNull() ?: 0L) * 1000L
                        val dMs = ((durationSec.toLongOrNull() ?: 2L).coerceAtLeast(1L)) * 1000L
                        onAddEvent(TimelineEvent(System.currentTimeMillis(), sMs, dMs, target, action, face, null, bubble.trim()))
                        bubble = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ThirdMint),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ সারি যোগ করুন", color = Color.Black, fontWeight = FontWeight.Bold) }

                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(state.timelineEvents, key = { it.id }) { ev ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(StudioSurfaceHigh).padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("${ev.startMs / 1000}s · ${ev.target.labelBn} · ${ev.action.labelBn} ${ev.expression?.emoji ?: ""}", fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                            Text("🗑", modifier = Modifier.clickable { onRemoveEvent(ev.id) }.padding(4.dp))
                        }
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("বন্ধ করুন") }
            }
        }
    }
}

@Composable
fun ProjectsDialog(
    currentName: String,
    projects: List<StudioProjectEntity>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onLoad: (StudioProjectEntity) -> Unit,
    onDelete: (Long) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("প্রজেক্ট সেভ / খুলুন", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("প্রজেক্টের নাম") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { onSave(name) }, colors = ButtonDefaults.buttonColors(containerColor = ThirdMint)) {
                        Text("সেভ", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (projects.isEmpty()) {
                        item { Text("কোনো সংরক্ষিত প্রজেক্ট নেই।", fontSize = 13.sp, color = TextSecondary) }
                    }
                    items(projects, key = { it.id }) { proj ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StudioSurfaceHigh).clickable { onLoad(proj) }.padding(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                Text(proj.builtInScene + (if (proj.audioDisplayName.isNotBlank()) " · 🎵 ${proj.audioDisplayName}" else ""), fontSize = 11.sp, color = TextSecondary)
                            }
                            Text("🗑", modifier = Modifier.clickable { onDelete(proj.id) }.padding(6.dp))
                        }
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("বন্ধ করুন") }
            }
        }
    }
}

@Composable
fun VideoPreviewDialog(
    videoPath: String,
    resolutionLabel: String,
    onDismiss: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit
) {
    val fileSizeMb = remember(videoPath) {
        val f = File(videoPath)
        if (f.exists()) f.length() / (1024f * 1024f) else 0f
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎉 প্রো ভিডিও প্রিভিউ", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    String.format(Locale.US, "%s · 30fps MP4 · %.2f MB", resolutionLabel, fileSizeMb),
                    fontSize = 12.sp,
                    color = ThirdMint,
                    fontWeight = FontWeight.SemiBold
                )
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoPath(File(videoPath).absolutePath)
                            setOnPreparedListener { it.isLooping = true; start() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(14.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onSaveToGallery, colors = ButtonDefaults.buttonColors(containerColor = ThirdMint), modifier = Modifier.weight(1f)) {
                        Text("গ্যালারিতে সেভ", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onShare, colors = ButtonDefaults.buttonColors(containerColor = GirlPink), modifier = Modifier.weight(1f)) {
                        Text("শেয়ার করুন", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("বন্ধ করুন") }
            }
        }
    }
}
