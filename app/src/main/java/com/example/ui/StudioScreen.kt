package com.example.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.StudioViewModel
import com.example.export.MediaExportHelper
import com.example.model.LipSyncPreset
import com.example.model.ThirdCharacterType
import com.example.renderer.StageRenderer
import com.example.ui.components.CharacterGameController
import com.example.ui.components.ProjectsDialog
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioTabsPanel
import com.example.ui.components.SubtitleManagerDialog
import com.example.ui.components.ThirdMiniController
import com.example.ui.components.TimelineEditorDialog
import com.example.ui.components.VideoPreviewDialog
import com.example.ui.components.WhisperModelDialog
import com.example.ui.theme.BoyBlue
import com.example.ui.theme.GirlPink
import com.example.ui.theme.RecordRed
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.SunYellow
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThirdMint
import java.io.File
import java.util.Locale

@Composable
fun StudioScreen(viewModel: StudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusToastBn) {
        val msg = state.statusToastBn ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    // Zero-permission Photo Picker for background image
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importBackgroundImage(uri)
    }

    // SAF Document Picker for audio (mp3/m4a/wav)
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            var name = "অডিও.mp3"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (col >= 0 && cursor.moveToFirst()) name = cursor.getString(col) ?: name
            }
            viewModel.importAudio(uri, name)
        }
    }

    // SAF Document Picker for SRT file
    val srtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importSrt(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Compact Top Bar: Audio, Background, Subtitle, Play, Record, Projects
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                TopActionPill("🎵 অডিও", BoyBlue, "top_audio") {
                    audioPicker.launch(arrayOf("audio/*"))
                }
                TopActionPill("🖼 ছবি", GirlPink, "top_bg") {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                TopActionPill("CC", SunYellow, "top_sub") {
                    viewModel.setShowSubtitleDialog(true)
                }
                TopActionPill(
                    label = if (state.isPlaying) "⏸ থামাও" else "▶ চালাও",
                    accent = ThirdMint,
                    tag = "top_play"
                ) { viewModel.togglePlayPause() }
                TopActionPill(
                    label = if (state.isRecording) "⏹ ${formatMs(state.recordingElapsedMs)}" else "⏺ রেকর্ড",
                    accent = RecordRed,
                    tag = "top_record"
                ) { viewModel.toggleRecord() }
                TopActionPill("↺", StudioSurfaceHigh, "top_reset") {
                    viewModel.resetStagePositions()
                }
                TopActionPill("📂", StudioSurfaceHigh, "top_projects") {
                    viewModel.setShowProjectsDialog(true)
                }
            }

            // Preset Character Row ("মেয়ে একা / ছেলে একা / দুজনেই") + Auto Dialogue Toggles + Time
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14192C))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                LipSyncPreset.entries.forEach { preset ->
                    StudioChip(
                        label = preset.labelBn,
                        selected = state.lipSyncPreset == preset,
                        accent = when (preset) {
                            LipSyncPreset.GIRL_ONLY -> GirlPink
                            LipSyncPreset.BOY_ONLY -> BoyBlue
                            LipSyncPreset.BOTH -> ThirdMint
                        },
                        onClick = { viewModel.setLipSyncPreset(preset) },
                        tag = "preset_${preset.name.lowercase()}"
                    )
                }
                StudioChip(
                    label = "🎭 অটো অ্যাক্ট",
                    selected = state.autoDialogueActing,
                    accent = SunYellow,
                    onClick = viewModel::toggleAutoDialogueActing,
                    tag = "toggle_auto_act"
                )
                StudioChip(
                    label = "🚶 অটো চলা",
                    selected = state.autoDialogueMovement,
                    accent = ThirdMint,
                    onClick = viewModel::toggleAutoDialogueMovement,
                    tag = "toggle_auto_move"
                )
                val displayTotalMs = maxOf(state.audioDurationMs, state.subtitles.maxOfOrNull { it.endMs } ?: 0L)
                if (displayTotalMs > 0L) {
                    Text(
                        "${formatMs(state.playbackPositionMs)} / ${formatMs(displayTotalMs)}",
                        color = SunYellow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp)
                    )
                }
            }

            if (state.audioDurationMs > 0L) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF121627))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    if (state.audioWaveform.isNotEmpty()) {
                        val progress = (state.playbackPositionMs.toFloat() / state.audioDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .pointerInput(state.audioDurationMs) {
                                    detectTapGestures { offset ->
                                        val pct = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        viewModel.seekTo((pct * state.audioDurationMs).toLong())
                                    }
                                }
                        ) {
                            val barCount = state.audioWaveform.size
                            val slotW = size.width / barCount
                            val barW = (slotW * 0.62f).coerceAtLeast(2f)
                            state.audioWaveform.forEachIndexed { idx, amp ->
                                val played = (idx.toFloat() / barCount) <= progress
                                val bh = (amp * size.height).coerceAtLeast(3f)
                                drawRoundRect(
                                    color = if (played) SunYellow else GirlPink.copy(alpha = 0.45f),
                                    topLeft = androidx.compose.ui.geometry.Offset(idx * slotW, (size.height - bh) / 2f),
                                    size = androidx.compose.ui.geometry.Size(barW, bh),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
                                )
                            }
                        }
                    } else {
                        Slider(
                            value = (state.playbackPositionMs.toFloat() / state.audioDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
                            onValueChange = { viewModel.seekTo((it * state.audioDurationMs).toLong()) },
                            colors = SliderDefaults.colors(thumbColor = SunYellow, activeTrackColor = GirlPink, inactiveTrackColor = StudioSurfaceHigh),
                            modifier = Modifier.weight(1f).height(22.dp)
                        )
                    }
                    if (state.audioBeatCount > 0) {
                        Text("🥁${state.audioBeatCount}", color = ThirdMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "✖",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { viewModel.clearAudio() }.padding(horizontal = 4.dp)
                    )
                }
            }

            // 2. Center Interactive Stage with Auto-Hiding Multi-Touch Controllers Overlaid!
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
                    .clickable { viewModel.toggleControllersOnStageTap() }
                    .testTag("studio_stage")
                    .semantics { contentDescription = "অ্যানিমেটেড স্টেজ" }
            ) {
                // Stage Canvas matching selected aspect ratio
                Canvas(
                    modifier = Modifier
                        .aspectRatio(state.aspectRatio.aspectFloat, matchHeightConstraintsFirst = true)
                        .fillMaxSize()
                        .border(1.dp, if (state.isRecording) RecordRed else StudioBorder)
                ) {
                    drawIntoCanvas { canvas ->
                        StageRenderer.renderStageFrame(
                            canvas = canvas.nativeCanvas,
                            width = size.width,
                            height = size.height,
                            state = state,
                            customBg = viewModel.customBackgroundBitmap,
                            blurredBg = viewModel.blurredBackgroundBitmap,
                            timeMs = state.playbackPositionMs,
                            subtitleTypeface = viewModel.subtitleTypeface,
                            isRecordingExport = false
                        )
                    }
                }

                // Subtle preview-only resolution/fps badge (never exported!)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x99101424))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        "${state.aspectRatio.ratioLabel} · 30fps",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Live Recording Badge
                if (state.isRecording) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(RecordRed.copy(alpha = 0.9f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                        Spacer(Modifier.width(5.dp))
                        Text("REC ${formatMs(state.recordingElapsedMs)}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Auto-hiding Floating Multi-Touch Controllers (NEVER drawn inside recorded MP4!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.controllersVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.third.thirdType != ThirdCharacterType.NONE) {
                            ThirdMiniController(
                                state = state.third,
                                onActionHeld = viewModel::setActionHeld,
                                onExpression = viewModel::setExpression,
                                onToggleVisible = viewModel::toggleVisible
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CharacterGameController(
                                state = state.girl,
                                accent = GirlPink,
                                onActionHeld = viewModel::setActionHeld,
                                onExpression = viewModel::setExpression,
                                onToggleExit = viewModel::toggleExit,
                                onToggleVisible = viewModel::toggleVisible,
                                modifier = Modifier.weight(1f)
                            )
                            CharacterGameController(
                                state = state.boy,
                                accent = BoyBlue,
                                onActionHeld = viewModel::setActionHeld,
                                onExpression = viewModel::setExpression,
                                onToggleExit = viewModel::toggleExit,
                                onToggleVisible = viewModel::toggleVisible,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. Bottom 5 Tabs Panel
            StudioTabsPanel(
                state = state,
                onSelectTab = viewModel::selectTab,
                onSelectScene = viewModel::selectScene,
                onPickBackground = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onToggleAutoChoreo = viewModel::toggleAutoChoreography,
                onLoadScript = viewModel::loadBuiltInScript,
                onOpenTimelineEditor = { viewModel.setShowTimelineEditor(true) },
                onSetOutfit = viewModel::setOutfit,
                onToggleAccessory = viewModel::toggleAccessory,
                onSetProp = viewModel::setProp,
                onSetThirdType = viewModel::setThirdCharacterType,
                onTriggerEffect = viewModel::triggerComicEffect,
                onSendBubble = viewModel::showSpeechBubble,
                onCameraHold = viewModel::setCameraHold,
                onFocusCamera = viewModel::focusCamera,
                onCameraShake = viewModel::triggerCameraShake,
                onCameraReset = viewModel::resetCamera,
                onTriggerSfx = viewModel::triggerSoundEffect,
                onSetSubtitleSize = viewModel::setSubtitleSize,
                onOpenSubtitleDialog = { viewModel.setShowSubtitleDialog(true) },
                onOpenWhisperDialog = { viewModel.setShowWhisperDialog(true) },
                onSetAspectRatio = viewModel::setAspectRatio,
                onExportCover = viewModel::exportCoverPng,
                onSaveProject = { viewModel.saveCurrentProject(state.currentProjectName) },
                onOpenProjects = { viewModel.setShowProjectsDialog(true) },
                onShareLastVideo = {
                    val path = state.lastRecordedVideoPath ?: return@StudioTabsPanel
                    MediaExportHelper.shareFile(context, File(path), "video/mp4", "ভিডিও শেয়ার করুন")
                },
                onExportSrt = {
                    val f = viewModel.exportSrtFile()
                    if (f != null) MediaExportHelper.shareFile(context, f, "text/plain", "SRT শেয়ার করুন")
                    else viewModel.showToast("প্রথমে সাবটাইটেল তৈরি করুন")
                },
                modifier = Modifier.navigationBarsPadding()
            )
        }

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp)
        )
    }

    // ---- Modal Dialogs ----
    if (state.showSubtitleDialog) {
        SubtitleManagerDialog(
            state = state,
            onDismiss = { viewModel.setShowSubtitleDialog(false) },
            onPickSrt = { srtPicker.launch(arrayOf("*/*")) },
            onApplyVadLines = viewModel::applyVadSubtitleLines,
            onAddManualCue = viewModel::addManualSubtitleCue,
            onShiftAll = viewModel::shiftAllSubtitles,
            onUpdateCue = viewModel::updateSubtitleCue,
            onCycleSpeaker = viewModel::cycleCueSpeaker,
            onDeleteCue = viewModel::deleteSubtitleCue,
            onPlayDialogue = viewModel::playDialogueFromStart,
            onExportSrt = {
                val f = viewModel.exportSrtFile()
                if (f != null) MediaExportHelper.shareFile(context, f, "text/plain", "SRT শেয়ার করুন")
            },
            onOpenWhisper = {
                viewModel.setShowSubtitleDialog(false)
                viewModel.setShowWhisperDialog(true)
            }
        )
    }

    if (state.showWhisperDialog) {
        WhisperModelDialog(
            state = state,
            onDismiss = { viewModel.setShowWhisperDialog(false) },
            onSelectModel = viewModel::selectWhisperModel,
            onDownload = viewModel::downloadSelectedWhisperModel,
            onCancelDownload = viewModel::cancelWhisperDownload,
            onDeleteCache = viewModel::deleteSelectedWhisperModel,
            onTranscribe = viewModel::runWhisperTranscription
        )
    }

    if (state.showTimelineEditor) {
        TimelineEditorDialog(
            state = state,
            onDismiss = { viewModel.setShowTimelineEditor(false) },
            onAddEvent = viewModel::addTimelineEvent,
            onRemoveEvent = viewModel::removeTimelineEvent,
            onUndoLast = viewModel::undoLastTimelineEvent
        )
    }

    if (state.showProjectsDialog) {
        ProjectsDialog(
            currentName = state.currentProjectName,
            projects = savedProjects,
            onDismiss = { viewModel.setShowProjectsDialog(false) },
            onSave = viewModel::saveCurrentProject,
            onLoad = viewModel::loadProject,
            onDelete = viewModel::deleteProject
        )
    }

    if (state.showPreviewDialog && !state.lastRecordedVideoPath.isNullOrBlank()) {
        val vPath = state.lastRecordedVideoPath!!
        VideoPreviewDialog(
            videoPath = vPath,
            resolutionLabel = state.aspectRatio.ratioLabel,
            onDismiss = { viewModel.setShowPreviewDialog(false) },
            onSaveToGallery = viewModel::saveLastVideoToGallery,
            onShare = { MediaExportHelper.shareFile(context, File(vPath), "video/mp4", "ফানি শর্ট শেয়ার করুন") }
        )
    }
}

@Composable
private fun TopActionPill(
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.85f))
            .clickable { onClick() }
            .testTag(tag)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (accent == SunYellow) Color.Black else Color.White,
            maxLines = 1
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
