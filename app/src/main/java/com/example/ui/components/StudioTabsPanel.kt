package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.example.data.BuiltInScripts
import com.example.model.AspectRatioMode
import com.example.model.BuiltInScene
import com.example.model.CameraHoldAction
import com.example.model.CharacterId
import com.example.model.ComicEffectType
import com.example.model.SoundEffectType
import com.example.model.StageProp
import com.example.model.StudioTab
import com.example.model.StudioUiState
import com.example.model.SubtitleSizeMode
import com.example.model.ThirdCharacterType
import com.example.ui.theme.BoyBlue
import com.example.ui.theme.GirlPink
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.SunYellow
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThirdMint

@Composable
fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color = GirlPink,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent else StudioSurfaceHigh)
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.7f) else StudioBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
fun StudioTabsPanel(
    state: StudioUiState,
    onSelectTab: (StudioTab) -> Unit,
    onSelectScene: (BuiltInScene) -> Unit,
    onPickBackground: () -> Unit,
    onToggleAutoChoreo: () -> Unit,
    onLoadScript: (String) -> Unit,
    onOpenTimelineEditor: () -> Unit,
    onSetOutfit: (CharacterId, Int) -> Unit,
    onToggleAccessory: (CharacterId, String) -> Unit,
    onSetProp: (CharacterId, StageProp) -> Unit,
    onSetThirdType: (ThirdCharacterType) -> Unit,
    onTriggerEffect: (CharacterId, ComicEffectType) -> Unit,
    onSendBubble: (CharacterId, String) -> Unit,
    onCameraHold: (CameraHoldAction?) -> Unit,
    onFocusCamera: (CharacterId?) -> Unit,
    onCameraShake: () -> Unit,
    onCameraReset: () -> Unit,
    onTriggerSfx: (SoundEffectType) -> Unit,
    onSetSubtitleSize: (SubtitleSizeMode) -> Unit,
    onOpenSubtitleDialog: () -> Unit,
    onOpenWhisperDialog: () -> Unit,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onExportCover: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenProjects: () -> Unit,
    onShareLastVideo: () -> Unit,
    onExportSrt: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .border(1.dp, StudioBorder)
    ) {
        // Active tab compact content panel (no giant scrolling screen!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            when (state.selectedTab) {
                StudioTab.SCENE -> SceneTabContent(
                    state = state,
                    onSelectScene = onSelectScene,
                    onPickBackground = onPickBackground,
                    onToggleAutoChoreo = onToggleAutoChoreo,
                    onLoadScript = onLoadScript,
                    onOpenTimelineEditor = onOpenTimelineEditor
                )
                StudioTab.STYLE -> StyleTabContent(
                    state = state,
                    onSetOutfit = onSetOutfit,
                    onToggleAccessory = onToggleAccessory,
                    onSetProp = onSetProp,
                    onSetThirdType = onSetThirdType
                )
                StudioTab.EFFECT -> EffectTabContent(
                    onTriggerEffect = onTriggerEffect,
                    onSendBubble = onSendBubble,
                    onCameraHold = onCameraHold,
                    onFocusCamera = onFocusCamera,
                    onCameraShake = onCameraShake,
                    onCameraReset = onCameraReset
                )
                StudioTab.SOUND -> SoundTabContent(
                    state = state,
                    onTriggerSfx = onTriggerSfx,
                    onSetSubtitleSize = onSetSubtitleSize,
                    onOpenSubtitleDialog = onOpenSubtitleDialog,
                    onOpenWhisperDialog = onOpenWhisperDialog
                )
                StudioTab.EXPORT -> ExportTabContent(
                    state = state,
                    onSetAspectRatio = onSetAspectRatio,
                    onExportCover = onExportCover,
                    onSaveProject = onSaveProject,
                    onOpenProjects = onOpenProjects,
                    onShareLastVideo = onShareLastVideo,
                    onExportSrt = onExportSrt
                )
            }
        }

        // Bottom 5 Tabs Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF101425))
                .padding(vertical = 4.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = state.selectedTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) GirlPink.copy(alpha = 0.24f) else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) GirlPink else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .testTag("tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.emoji, fontSize = 16.sp)
                    Text(
                        text = tab.labelBn,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) TextPrimary else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneTabContent(
    state: StudioUiState,
    onSelectScene: (BuiltInScene) -> Unit,
    onPickBackground: () -> Unit,
    onToggleAutoChoreo: () -> Unit,
    onLoadScript: (String) -> Unit,
    onOpenTimelineEditor: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BuiltInScene.entries.forEach { scene ->
                StudioChip(
                    label = "${scene.emoji} ${scene.labelBn}",
                    selected = state.backgroundImagePath == null && state.builtInScene == scene,
                    accent = BoyBlue,
                    onClick = { onSelectScene(scene) },
                    tag = "scene_${scene.name.lowercase()}"
                )
            }
            StudioChip(
                label = "🖼 গ্যালারি ছবি",
                selected = state.backgroundImagePath != null,
                accent = GirlPink,
                onClick = onPickBackground,
                tag = "btn_bg_photo"
            )
            StudioChip(
                label = if (state.autoChoreography) "🕺 অটো নাচ: চালু" else "🕺 অটো নাচ",
                selected = state.autoChoreography,
                accent = ThirdMint,
                onClick = onToggleAutoChoreo,
                tag = "btn_auto_choreo"
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BuiltInScripts.scriptNames.forEach { name ->
                StudioChip(
                    label = "📜 $name",
                    selected = state.activeScriptName == name,
                    accent = GirlPink,
                    onClick = { onLoadScript(name) }
                )
            }
            StudioChip(
                label = "✏️ স্ক্রিপ্ট এডিট",
                selected = false,
                accent = SunYellow.copy(alpha = 0.85f),
                onClick = onOpenTimelineEditor,
                tag = "btn_script_editor"
            )
        }
    }
}

@Composable
private fun StyleTabContent(
    state: StudioUiState,
    onSetOutfit: (CharacterId, Int) -> Unit,
    onToggleAccessory: (CharacterId, String) -> Unit,
    onSetProp: (CharacterId, StageProp) -> Unit,
    onSetThirdType: (ThirdCharacterType) -> Unit
) {
    var target by remember { mutableStateOf(CharacterId.GIRL) }
    val charState = when (target) {
        CharacterId.GIRL -> state.girl
        CharacterId.BOY -> state.boy
        CharacterId.THIRD -> state.third
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioChip("👧 মেয়ে", target == CharacterId.GIRL, GirlPink, { target = CharacterId.GIRL })
            StudioChip("👦 ছেলে", target == CharacterId.BOY, BoyBlue, { target = CharacterId.BOY })
            if (target != CharacterId.THIRD) {
                (0..4).forEach { idx ->
                    StudioChip("পোশাক ${idx + 1}", charState.outfitIndex == idx, if (target == CharacterId.GIRL) GirlPink else BoyBlue, { onSetOutfit(target, idx) })
                }
            }
            StudioChip("🧢 টুপি", charState.hasHat, SunYellow, { onToggleAccessory(target, "hat") })
            StudioChip("🕶 চশমা", charState.hasSunglasses, SunYellow, { onToggleAccessory(target, "glasses") })
            StudioChip("🎒 ব্যাগ", charState.hasBag, SunYellow, { onToggleAccessory(target, "bag") })
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StageProp.entries.forEach { prop ->
                StudioChip("${prop.emoji} ${prop.labelBn}", charState.prop == prop, GirlPink, { onSetProp(target, prop) })
            }
            Spacer(Modifier.width(4.dp))
            ThirdCharacterType.entries.forEach { t ->
                StudioChip("${t.emoji} ${t.labelBn}", state.third.thirdType == t, ThirdMint, { onSetThirdType(t) })
            }
        }
    }
}

@Composable
private fun EffectTabContent(
    onTriggerEffect: (CharacterId, ComicEffectType) -> Unit,
    onSendBubble: (CharacterId, String) -> Unit,
    onCameraHold: (CameraHoldAction?) -> Unit,
    onFocusCamera: (CharacterId?) -> Unit,
    onCameraShake: () -> Unit,
    onCameraReset: () -> Unit
) {
    var target by remember { mutableStateOf(CharacterId.GIRL) }
    var bubbleText by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // 10 Comic emoji popups
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioChip("👧", target == CharacterId.GIRL, GirlPink, { target = CharacterId.GIRL })
            StudioChip("👦", target == CharacterId.BOY, BoyBlue, { target = CharacterId.BOY })
            ComicEffectType.entries.forEach { eff ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceHigh)
                        .clickable { onTriggerEffect(target, eff) }
                ) { Text(eff.emoji, fontSize = 18.sp) }
            }
        }

        // Speech bubble + Camera hold controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = bubbleText,
                onValueChange = { bubbleText = it },
                placeholder = { Text("বাবল কথা লিখুন...", fontSize = 11.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GirlPink,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.width(138.dp).height(46.dp)
            )
            StudioChip("💬 দেখাও", true, GirlPink, {
                onSendBubble(target, bubbleText)
                bubbleText = ""
            })
            HoldActionButton("🔍+", BoyBlue, "cam_in", "জুম ইন", { onCameraHold(if (it) CameraHoldAction.ZOOM_IN else null) }, Modifier.width(42.dp), 34)
            HoldActionButton("🔍-", BoyBlue, "cam_out", "জুম আউট", { onCameraHold(if (it) CameraHoldAction.ZOOM_OUT else null) }, Modifier.width(42.dp), 34)
            HoldActionButton("◀", BoyBlue, "cam_l", "বামে প্যান", { onCameraHold(if (it) CameraHoldAction.PAN_LEFT else null) }, Modifier.width(34.dp), 34)
            HoldActionButton("▶", BoyBlue, "cam_r", "ডানে প্যান", { onCameraHold(if (it) CameraHoldAction.PAN_RIGHT else null) }, Modifier.width(34.dp), 34)
            StudioChip("👧ফোকাস", false, GirlPink, { onFocusCamera(CharacterId.GIRL) })
            StudioChip("👦ফোকাস", false, BoyBlue, { onFocusCamera(CharacterId.BOY) })
            StudioChip("💥কাঁপুনি", false, SunYellow, onCameraShake)
            StudioChip("↺রিসেট", false, ThirdMint, onCameraReset)
        }
    }
}

@Composable
private fun SoundTabContent(
    state: StudioUiState,
    onTriggerSfx: (SoundEffectType) -> Unit,
    onSetSubtitleSize: (SubtitleSizeMode) -> Unit,
    onOpenSubtitleDialog: () -> Unit,
    onOpenWhisperDialog: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SoundEffectType.entries.forEach { sfx ->
                StudioChip("${sfx.emoji} ${sfx.labelBn}", false, BoyBlue, { onTriggerSfx(sfx) }, tag = "sfx_${sfx.name.lowercase()}")
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioChip("CC এডিট/SRT/VAD", true, GirlPink, onOpenSubtitleDialog, tag = "btn_sub_dialog")
            StudioChip("🧠 Whisper বড় মডেল", state.whisperState.isModelCached, ThirdMint, onOpenWhisperDialog, tag = "btn_whisper_dialog")
            SubtitleSizeMode.entries.forEach { sz ->
                StudioChip(sz.labelBn, state.subtitleSize == sz, SunYellow, { onSetSubtitleSize(sz) })
            }
        }
    }
}

@Composable
private fun ExportTabContent(
    state: StudioUiState,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onExportCover: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenProjects: () -> Unit,
    onShareLastVideo: () -> Unit,
    onExportSrt: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            AspectRatioMode.entries.forEach { ar ->
                StudioChip("${ar.labelBn} (${ar.ratioLabel})", state.aspectRatio == ar, BoyBlue, { onSetAspectRatio(ar) }, tag = "ratio_${ar.name.lowercase()}")
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            StudioChip("💾 প্রজেক্ট সেভ", true, ThirdMint, onSaveProject, tag = "btn_save_project")
            StudioChip("📂 খুলুন", false, BoyBlue, onOpenProjects, tag = "btn_open_projects")
            StudioChip("🖼 কভার PNG", false, GirlPink, onExportCover, tag = "btn_export_cover")
            StudioChip("📄 SRT", false, SunYellow, onExportSrt, tag = "btn_export_srt")
            if (!state.lastRecordedVideoPath.isNullOrBlank()) {
                StudioChip("↗ শেয়ার MP4", true, GirlPink, onShareLastVideo, tag = "btn_share_mp4")
            }
        }
    }
}
