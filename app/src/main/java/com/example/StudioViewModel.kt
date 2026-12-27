package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AnalyzedAudio
import com.example.audio.AudioAnalyzer
import com.example.audio.SoundEffectEngine
import com.example.data.BuiltInScripts
import com.example.data.StudioDatabase
import com.example.data.StudioJsonSerializer
import com.example.data.StudioProjectEntity
import com.example.data.StudioProjectRepository
import com.example.export.MediaExportHelper
import com.example.export.VideoRecorderEngine
import com.example.model.ActiveComicEffect
import com.example.model.AspectRatioMode
import com.example.model.BuiltInScene
import com.example.model.CameraHoldAction
import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.CharacterState
import com.example.model.ComicEffectType
import com.example.model.FaceExpression
import com.example.model.LipSyncPreset
import com.example.model.SfxRecordEvent
import com.example.model.SoundEffectType
import com.example.model.StageProp
import com.example.model.StudioTab
import com.example.model.StudioUiState
import com.example.model.SubtitleCue
import com.example.model.SubtitleSizeMode
import com.example.model.ThirdCharacterType
import com.example.model.TimelineEvent
import com.example.model.WhisperModelOption
import com.example.subtitle.DialogueCueDirective
import com.example.subtitle.DialogueDirector
import com.example.subtitle.SrtParser
import com.example.whisper.WhisperModelManager
import com.example.whisper.WhisperNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = StudioProjectRepository(StudioDatabase.getInstance(appContext).projectDao())
    val whisperManager = WhisperModelManager(appContext)
    private val recorder = VideoRecorderEngine()

    private val _uiState = MutableStateFlow(
        StudioUiState(
            whisperState = com.example.model.WhisperProgressState(
                isModelCached = whisperManager.isModelCached(WhisperModelOption.LARGE_V3_TURBO_Q5),
                modelCacheSizeMb = getCachedMb(WhisperModelOption.LARGE_V3_TURBO_Q5),
                isNativeEngineReady = WhisperNative.isLibraryLoaded
            )
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<StudioProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var customBackgroundBitmap: Bitmap? = null
        private set
    var blurredBackgroundBitmap: Bitmap? = null
        private set

    val subtitleTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(appContext, R.font.hind_siliguri)
    }.getOrNull()

    private var mediaPlayer: MediaPlayer? = null
    private var analyzedAudio: AnalyzedAudio? = null
    private var simulationJob: Job? = null
    private var whisperDownloadJob: Job? = null
    private var lastTouchAtMs: Long = SystemClock.elapsedRealtime()
    private var heldCameraAction: CameraHoldAction? = null
    private var effectIdCounter: Long = 1L
    private var scriptTriggeredEffects = HashSet<Long>()
    private var recordStartClockMs: Long = 0L
    private var playStartClockMs: Long = 0L
    private var playBaseOffsetMs: Long = 0L
    private var lastFrameTickMs: Long = SystemClock.elapsedRealtime()

    init {
        startAnimationLoop()
    }

    private fun startAnimationLoop() {
        simulationJob?.cancel()
        simulationJob = viewModelScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val dt = ((now - lastFrameTickMs).coerceIn(8L, 64L)) / 1000f
                lastFrameTickMs = now
                tickStudio(now, dt)
                delay(32L) // ~30fps crisp sync for both preview and MP4 recorder
            }
        }
    }

    private fun tickStudio(nowElapsed: Long, dt: Float) {
        val current = _uiState.value
        val activeTimeMs = when {
            current.isRecording -> (nowElapsed - recordStartClockMs).coerceAtLeast(0L)
            current.isPlaying -> {
                val mpPos = runCatching {
                    if (mediaPlayer?.isPlaying == true) mediaPlayer?.currentPosition?.toLong() else null
                }.getOrNull()
                mpPos ?: (playBaseOffsetMs + (nowElapsed - playStartClockMs))
            }
            else -> current.playbackPositionMs
        }

        val effectiveEndMs = maxOf(
            current.audioDurationMs,
            current.subtitles.maxOfOrNull { it.endMs } ?: 0L
        )

        // Auto-stop recording if uploaded audio or dialogue ends
        if (current.isRecording && effectiveEndMs > 0L && activeTimeMs >= effectiveEndMs) {
            stopRecording()
            return
        }
        // Auto-stop playback if uploaded audio or dialogue finishes
        if (current.isPlaying && !current.isRecording && effectiveEndMs > 0L && activeTimeMs >= effectiveEndMs) {
            pausePlayback()
            return
        }

        // Auto-hide controllers after 2.6s idle while playing/recording ONLY if no button is pressed!
        val anyButtonHeld = current.girl.activeActions.isNotEmpty() ||
            current.boy.activeActions.isNotEmpty() ||
            current.third.activeActions.isNotEmpty() ||
            heldCameraAction != null
        val shouldAutoHide = (current.isPlaying || current.isRecording) &&
            !anyButtonHeld &&
            current.controllersVisible &&
            (nowElapsed - lastTouchAtMs) >= 2600L

        // Active timeline script events
        val runningEvents = if (current.isPlaying || current.isRecording) {
            current.timelineEvents.filter { activeTimeMs in it.startMs..(it.startMs + it.durationMs) }
        } else emptyList()

        val newlyAddedEffects = mutableListOf<ActiveComicEffect>()
        runningEvents.forEach { ev ->
            if (ev.effect != null && scriptTriggeredEffects.add(ev.id)) {
                newlyAddedEffects.add(ActiveComicEffect(effectIdCounter++, ev.effect, ev.target, activeTimeMs))
            }
        }

        // Beat-based auto choreography
        val beatPulse = if (current.autoChoreography && (current.isPlaying || current.isRecording)) {
            val beats = analyzedAudio?.beatTimesMs
            if (!beats.isNullOrEmpty()) {
                beats.any { abs(it - activeTimeMs) < 280L }
            } else {
                (activeTimeMs / 600L) % 2L == 0L
            }
        } else false
        val beatWaveSide = if (current.autoChoreography && (current.isPlaying || current.isRecording)) {
            if (((activeTimeMs / 900L) % 2L) == 0L) -1 else 1
        } else 0

        // Active dialogue cue + smart per-character acting direction (manual hold ALWAYS overrides!)
        val activeCueIndex = current.subtitles.indexOfFirst { activeTimeMs in it.startMs..it.endMs }
        val activeCue = if (activeCueIndex >= 0) current.subtitles[activeCueIndex] else null
        val isRunning = current.isPlaying || current.isRecording

        val speakingByVad = analyzedAudio?.rmsPer50Ms?.let { env ->
            val idx = (activeTimeMs / 50L).toInt()
            idx in env.indices && env[idx] > 0.045f
        } ?: false

        val girlDir = if (isRunning && current.autoDialogueActing && activeCue != null) {
            DialogueDirector.directCharacter(
                CharacterId.GIRL, activeCue, activeCueIndex, current.lipSyncPreset, current.third.visible,
                activeTimeMs, current.autoDialogueActing, current.autoDialogueMovement
            )
        } else DialogueCueDirective()

        val boyDir = if (isRunning && current.autoDialogueActing && activeCue != null) {
            DialogueDirector.directCharacter(
                CharacterId.BOY, activeCue, activeCueIndex, current.lipSyncPreset, current.third.visible,
                activeTimeMs, current.autoDialogueActing, current.autoDialogueMovement
            )
        } else DialogueCueDirective()

        val thirdDir = if (isRunning && current.autoDialogueActing && activeCue != null && current.third.visible) {
            DialogueDirector.directCharacter(
                CharacterId.THIRD, activeCue, activeCueIndex, current.lipSyncPreset, current.third.visible,
                activeTimeMs, current.autoDialogueActing, current.autoDialogueMovement
            )
        } else DialogueCueDirective()

        // Fallback VAD lip-sync when no subtitle cue is active at current timestamp
        val vadTalkGirl = isRunning && activeCue == null && speakingByVad &&
            (current.lipSyncPreset == LipSyncPreset.GIRL_ONLY || current.lipSyncPreset == LipSyncPreset.BOTH)
        val vadTalkBoy = isRunning && activeCue == null && speakingByVad &&
            (current.lipSyncPreset == LipSyncPreset.BOY_ONLY || current.lipSyncPreset == LipSyncPreset.BOTH)
        val vadTalkThird = isRunning && activeCue == null && speakingByVad &&
            current.third.visible && current.lipSyncPreset == LipSyncPreset.BOTH

        val girlUpdated = updateCharacter(
            state = current.girl,
            dt = dt,
            nowElapsed = nowElapsed,
            scriptEvents = runningEvents.filter { it.target == CharacterId.GIRL },
            autoTalk = girlDir.talk || vadTalkGirl,
            autoDance = beatPulse || girlDir.dance,
            autoWave = if (girlDir.waveSide != 0) girlDir.waveSide else beatWaveSide,
            dialogueMove = girlDir.movementAction,
            dialogueExpr = girlDir.suggestedExpression
        )
        val boyUpdated = updateCharacter(
            state = current.boy,
            dt = dt,
            nowElapsed = nowElapsed,
            scriptEvents = runningEvents.filter { it.target == CharacterId.BOY },
            autoTalk = boyDir.talk || vadTalkBoy,
            autoDance = beatPulse || boyDir.dance,
            autoWave = if (boyDir.waveSide != 0) boyDir.waveSide else -beatWaveSide,
            dialogueMove = boyDir.movementAction,
            dialogueExpr = boyDir.suggestedExpression
        )
        val thirdUpdated = updateCharacter(
            state = current.third,
            dt = dt,
            nowElapsed = nowElapsed,
            scriptEvents = runningEvents.filter { it.target == CharacterId.THIRD },
            autoTalk = thirdDir.talk || vadTalkThird,
            autoDance = beatPulse || thirdDir.dance,
            autoWave = if (thirdDir.waveSide != 0) thirdDir.waveSide else beatWaveSide,
            dialogueMove = thirdDir.movementAction,
            dialogueExpr = thirdDir.suggestedExpression
        )

        // Update camera hold zoom/pan and shake decay
        val cam = current.camera
        var newZoom = cam.zoom
        var newPanX = cam.panX
        var newPanY = cam.panY
        when (heldCameraAction) {
            CameraHoldAction.ZOOM_IN -> newZoom = (newZoom + dt * 0.9f).coerceAtMost(2.2f)
            CameraHoldAction.ZOOM_OUT -> newZoom = (newZoom - dt * 0.9f).coerceAtLeast(0.85f)
            CameraHoldAction.PAN_LEFT -> newPanX = (newPanX + dt * 0.55f).coerceIn(-0.45f, 0.45f)
            CameraHoldAction.PAN_RIGHT -> newPanX = (newPanX - dt * 0.55f).coerceIn(-0.45f, 0.45f)
            CameraHoldAction.PAN_UP -> newPanY = (newPanY + dt * 0.45f).coerceIn(-0.35f, 0.35f)
            CameraHoldAction.PAN_DOWN -> newPanY = (newPanY - dt * 0.45f).coerceIn(-0.35f, 0.35f)
            null -> {}
        }
        val newShake = (cam.shakeIntensity - dt * 1.9f).coerceAtLeast(0f)

        val prunedEffects = (current.activeEffects + newlyAddedEffects)
            .filter { activeTimeMs - it.startTimeMs <= it.durationMs }

        val updatedState = current.copy(
            playbackPositionMs = activeTimeMs,
            recordingElapsedMs = if (current.isRecording) activeTimeMs else current.recordingElapsedMs,
            controllersVisible = if (shouldAutoHide) false else current.controllersVisible,
            girl = girlUpdated,
            boy = boyUpdated,
            third = thirdUpdated,
            activeEffects = prunedEffects,
            camera = cam.copy(zoom = newZoom, panX = newPanX, panY = newPanY, shakeIntensity = newShake)
        )
        _uiState.value = updatedState

        // Push clean frame to MP4 recorder at 30fps
        if (updatedState.isRecording) {
            recorder.captureFrame(
                state = updatedState,
                customBg = customBackgroundBitmap,
                blurredBg = blurredBackgroundBitmap,
                elapsedMs = activeTimeMs,
                subtitleTypeface = subtitleTypeface
            )
        }
    }

    private fun updateCharacter(
        state: CharacterState,
        dt: Float,
        nowElapsed: Long,
        scriptEvents: List<TimelineEvent>,
        autoTalk: Boolean,
        autoDance: Boolean,
        autoWave: Int,
        dialogueMove: CharacterAction? = null,
        dialogueExpr: FaceExpression? = null
    ): CharacterState {
        val scriptActions = scriptEvents.map { it.action }.toSet()
        val hasManualHold = state.activeActions.isNotEmpty()
        val combined = state.activeActions + scriptActions

        var nx = state.x
        var nz = state.z
        var facing = state.facingDir
        val walkSpeed = 0.85f * dt
        val depthSpeed = 0.58f * dt

        if (combined.contains(CharacterAction.WALK_LEFT)) {
            nx = (nx - walkSpeed).coerceIn(-0.88f, 0.88f)
            facing = -1
        }
        if (combined.contains(CharacterAction.WALK_RIGHT)) {
            nx = (nx + walkSpeed).coerceIn(-0.88f, 0.88f)
            facing = 1
        }
        if (combined.contains(CharacterAction.MOVE_NEAR)) {
            nz = (nz + depthSpeed).coerceIn(0.05f, 1.0f)
            facing = 0
        }
        if (combined.contains(CharacterAction.MOVE_FAR)) {
            nz = (nz - depthSpeed).coerceIn(0.05f, 1.0f)
            facing = 0
        }

        // Gentle auto-movement from dialogue ONLY when user is NOT holding manual controls!
        var effectiveScriptActions = scriptActions
        if (!hasManualHold && scriptActions.isEmpty() && dialogueMove != null) {
            effectiveScriptActions = setOf(dialogueMove)
            val autoWalk = 0.24f * dt
            val autoDepth = 0.16f * dt
            when (dialogueMove) {
                CharacterAction.WALK_LEFT -> { nx = (nx - autoWalk).coerceIn(-0.68f, 0.68f); facing = -1 }
                CharacterAction.WALK_RIGHT -> { nx = (nx + autoWalk).coerceIn(-0.68f, 0.68f); facing = 1 }
                CharacterAction.MOVE_NEAR -> { nz = (nz + autoDepth).coerceIn(0.42f, 0.72f); facing = 0 }
                CharacterAction.MOVE_FAR -> { nz = (nz - autoDepth).coerceIn(0.42f, 0.72f); facing = 0 }
                else -> {}
            }
        }

        // Smooth exit/enter walk
        val targetExit = if (state.exited) 1f else 0f
        val newExitProgress = when {
            state.exitProgress < targetExit -> (state.exitProgress + dt * 1.4f).coerceAtMost(1f)
            state.exitProgress > targetExit -> (state.exitProgress - dt * 1.4f).coerceAtLeast(0f)
            else -> state.exitProgress
        }

        // Blinking rhythm every 2.8 - 4.4s
        var blinking = state.isBlinking
        var nextBlink = state.nextBlinkAtMs
        if (nowElapsed >= nextBlink) {
            blinking = !blinking
            nextBlink = nowElapsed + if (blinking) 130L else (2600L + (nowElapsed % 1600L))
        }

        val scriptExpr = scriptEvents.lastOrNull { it.expression != null }?.expression
        val scriptBubbleEvent = scriptEvents.lastOrNull { it.bubbleText.isNotBlank() }
        val resolvedExpr = when {
            scriptExpr != null -> scriptExpr
            !hasManualHold && dialogueExpr != null -> dialogueExpr
            else -> state.expression
        }

        return state.copy(
            x = nx,
            z = nz,
            facingDir = facing,
            exitProgress = newExitProgress,
            scriptActions = effectiveScriptActions,
            autoTalkActive = if (hasManualHold) false else autoTalk,
            autoDanceActive = if (hasManualHold) false else autoDance,
            autoWaveSide = if (hasManualHold) 0 else autoWave,
            expression = resolvedExpr,
            bubbleText = scriptBubbleEvent?.bubbleText ?: state.bubbleText,
            bubbleEndTimeMs = scriptBubbleEvent?.let { it.startMs + it.durationMs } ?: state.bubbleEndTimeMs,
            isBlinking = blinking,
            nextBlinkAtMs = nextBlink
        )
    }

    // ---- Controller Actions ----
    fun registerTouch() {
        lastTouchAtMs = SystemClock.elapsedRealtime()
        if (!_uiState.value.controllersVisible) {
            _uiState.update { it.copy(controllersVisible = true) }
        }
    }

    fun toggleControllersOnStageTap() {
        lastTouchAtMs = SystemClock.elapsedRealtime()
        _uiState.update { it.copy(controllersVisible = !it.controllersVisible) }
    }

    fun setActionHeld(id: CharacterId, action: CharacterAction, held: Boolean) {
        registerTouch()
        _uiState.update { state ->
            fun updateChar(c: CharacterState): CharacterState {
                val updated = if (held) c.activeActions + action else c.activeActions - action
                return c.copy(activeActions = updated)
            }
            when (id) {
                CharacterId.GIRL -> state.copy(girl = updateChar(state.girl))
                CharacterId.BOY -> state.copy(boy = updateChar(state.boy))
                CharacterId.THIRD -> state.copy(third = updateChar(state.third))
            }
        }
    }

    fun setExpression(id: CharacterId, expression: FaceExpression) {
        registerTouch()
        _uiState.update { state ->
            when (id) {
                CharacterId.GIRL -> state.copy(girl = state.girl.copy(expression = expression))
                CharacterId.BOY -> state.copy(boy = state.boy.copy(expression = expression))
                CharacterId.THIRD -> state.copy(third = state.third.copy(expression = expression))
            }
        }
    }

    fun toggleExit(id: CharacterId) {
        registerTouch()
        _uiState.update { state ->
            when (id) {
                CharacterId.GIRL -> state.copy(girl = state.girl.copy(exited = !state.girl.exited, facingDir = if (!state.girl.exited) -1 else 1))
                CharacterId.BOY -> state.copy(boy = state.boy.copy(exited = !state.boy.exited, facingDir = if (!state.boy.exited) 1 else -1))
                CharacterId.THIRD -> state.copy(third = state.third.copy(exited = !state.third.exited))
            }
        }
    }

    fun toggleVisible(id: CharacterId) {
        registerTouch()
        _uiState.update { state ->
            when (id) {
                CharacterId.GIRL -> state.copy(girl = state.girl.copy(visible = !state.girl.visible))
                CharacterId.BOY -> state.copy(boy = state.boy.copy(visible = !state.boy.visible))
                CharacterId.THIRD -> state.copy(third = state.third.copy(visible = !state.third.visible))
            }
        }
    }

    fun setLipSyncPreset(preset: LipSyncPreset) {
        registerTouch()
        _uiState.update { state ->
            when (preset) {
                LipSyncPreset.GIRL_ONLY -> state.copy(
                    lipSyncPreset = preset,
                    girl = state.girl.copy(visible = true, exited = false, x = 0f),
                    boy = state.boy.copy(visible = false)
                )
                LipSyncPreset.BOY_ONLY -> state.copy(
                    lipSyncPreset = preset,
                    boy = state.boy.copy(visible = true, exited = false, x = 0f),
                    girl = state.girl.copy(visible = false)
                )
                LipSyncPreset.BOTH -> state.copy(
                    lipSyncPreset = preset,
                    girl = state.girl.copy(visible = true, exited = false, x = -0.34f),
                    boy = state.boy.copy(visible = true, exited = false, x = 0.34f)
                )
            }
        }
    }

    // ---- Style / Accessories / Props / Third Character ----
    fun setOutfit(id: CharacterId, index: Int) {
        _uiState.update { s ->
            when (id) {
                CharacterId.GIRL -> s.copy(girl = s.girl.copy(outfitIndex = index))
                CharacterId.BOY -> s.copy(boy = s.boy.copy(outfitIndex = index))
                CharacterId.THIRD -> s
            }
        }
    }

    fun toggleAccessory(id: CharacterId, kind: String) {
        _uiState.update { s ->
            fun apply(c: CharacterState) = when (kind) {
                "hat" -> c.copy(hasHat = !c.hasHat)
                "glasses" -> c.copy(hasSunglasses = !c.hasSunglasses)
                "bag" -> c.copy(hasBag = !c.hasBag)
                else -> c
            }
            when (id) {
                CharacterId.GIRL -> s.copy(girl = apply(s.girl))
                CharacterId.BOY -> s.copy(boy = apply(s.boy))
                CharacterId.THIRD -> s.copy(third = apply(s.third))
            }
        }
    }

    fun setProp(id: CharacterId, prop: StageProp) {
        _uiState.update { s ->
            when (id) {
                CharacterId.GIRL -> s.copy(girl = s.girl.copy(prop = prop))
                CharacterId.BOY -> s.copy(boy = s.boy.copy(prop = prop))
                CharacterId.THIRD -> s.copy(third = s.third.copy(prop = prop))
            }
        }
    }

    fun setThirdCharacterType(type: ThirdCharacterType) {
        _uiState.update { s ->
            s.copy(
                third = s.third.copy(
                    thirdType = type,
                    visible = type != ThirdCharacterType.NONE,
                    exited = false,
                    x = 0f,
                    z = 0.36f
                )
            )
        }
    }

    // ---- Scenes / Effects / Bubbles / Camera / Tabs ----
    fun selectTab(tab: StudioTab) = _uiState.update { it.copy(selectedTab = tab) }
    fun selectScene(scene: BuiltInScene) {
        customBackgroundBitmap = null
        blurredBackgroundBitmap = null
        _uiState.update { it.copy(builtInScene = scene, backgroundImagePath = null) }
    }
    fun setAspectRatio(mode: AspectRatioMode) = _uiState.update { it.copy(aspectRatio = mode) }
    fun setSubtitleSize(mode: SubtitleSizeMode) = _uiState.update { it.copy(subtitleSize = mode) }
    fun toggleAutoChoreography() = _uiState.update { it.copy(autoChoreography = !it.autoChoreography) }
    fun toggleAutoDialogueActing() = _uiState.update {
        val next = !it.autoDialogueActing
        it.copy(autoDialogueActing = next, statusToastBn = if (next) "ডায়ালগ অটো অ্যাক্টিং চালু!" else "ডায়ালগ অটো অ্যাক্টিং বন্ধ")
    }
    fun toggleAutoDialogueMovement() = _uiState.update {
        val next = !it.autoDialogueMovement
        it.copy(autoDialogueMovement = next, statusToastBn = if (next) "ডায়ালগ অটো চলাচল চালু!" else "শুধু দাঁড়িয়ে হাত-মুখ নাড়বে")
    }

    fun triggerComicEffect(target: CharacterId, type: ComicEffectType) {
        val nowMs = _uiState.value.playbackPositionMs
        val ev = ActiveComicEffect(effectIdCounter++, type, target, nowMs)
        _uiState.update { it.copy(activeEffects = it.activeEffects + ev) }
    }

    fun showSpeechBubble(target: CharacterId, text: String) {
        if (text.isBlank()) return
        val endMs = _uiState.value.playbackPositionMs + 3200L
        _uiState.update { s ->
            fun apply(c: CharacterState) = c.copy(bubbleText = text.trim(), bubbleEndTimeMs = endMs)
            when (target) {
                CharacterId.GIRL -> s.copy(girl = apply(s.girl))
                CharacterId.BOY -> s.copy(boy = apply(s.boy))
                CharacterId.THIRD -> s.copy(third = apply(s.third))
            }
        }
    }

    fun setCameraHold(action: CameraHoldAction?) {
        heldCameraAction = action
        if (action != null) {
            registerTouch()
            _uiState.update { it.copy(camera = it.camera.copy(focusTarget = null)) }
        }
    }

    fun focusCamera(target: CharacterId?) {
        _uiState.update { it.copy(camera = it.camera.copy(focusTarget = target, zoom = if (target != null) 1.55f else 1f, panX = 0f, panY = 0f)) }
    }

    fun triggerCameraShake() {
        _uiState.update { it.copy(camera = it.camera.copy(shakeIntensity = 1.0f)) }
    }

    fun resetCamera() {
        heldCameraAction = null
        _uiState.update { it.copy(camera = com.example.model.CameraState()) }
    }

    // ---- Sound Effects ----
    fun triggerSoundEffect(type: SoundEffectType) {
        SoundEffectEngine.play(type, viewModelScope)
        if (_uiState.value.isRecording) {
            recorder.recordSfx(SfxRecordEvent(type, _uiState.value.recordingElapsedMs))
        }
    }

    // ---- Audio & Background Pickers ----
    fun importAudio(uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.filesDir, "audio").apply { mkdirs() }
                val dest = File(dir, "audio_${System.currentTimeMillis()}.media")
                appContext.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(dest).use { out -> inp.copyTo(out) }
                } ?: throw IllegalStateException("অডিও পড়া যায়নি")

                val dur = AudioAnalyzer.getAudioDurationMs(dest.absolutePath)
                _uiState.update {
                    it.copy(
                        audioPath = dest.absolutePath,
                        audioDisplayName = displayName,
                        audioDurationMs = dur,
                        playbackPositionMs = 0L,
                        statusToastBn = "অডিও যুক্ত হয়েছে!"
                    )
                }
                prepareMediaPlayer(dest.absolutePath)
                val analyzed = AudioAnalyzer.analyzeAudio(dest.absolutePath)
                analyzedAudio = analyzed
                val bars = downsampleWaveform(analyzed.rmsPer50Ms, 64)
                _uiState.update {
                    it.copy(
                        audioDurationMs = maxOf(it.audioDurationMs, analyzed.durationMs),
                        hasAudioBeats = analyzed.beatTimesMs.isNotEmpty(),
                        audioWaveform = bars,
                        audioBeatCount = analyzed.beatTimesMs.size
                    )
                }
            }.onFailure {
                showToast("অডিও আপলোড ব্যর্থ হয়েছে")
            }
        }
    }

    private fun downsampleWaveform(rms: FloatArray, targetBars: Int): List<Float> {
        if (rms.isEmpty()) return emptyList()
        val maxVal = (rms.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
        val bucket = maxOf(1, rms.size / targetBars)
        return List(targetBars) { idx ->
            val start = (idx * rms.size) / targetBars
            val end = minOf(rms.size, maxOf(start + 1, start + bucket))
            var sum = 0f
            for (i in start until end) sum += rms[i]
            ((sum / (end - start)) / maxVal).coerceIn(0.08f, 1.0f)
        }
    }

    fun clearAudio() {
        runCatching { mediaPlayer?.stop(); mediaPlayer?.release() }
        mediaPlayer = null
        analyzedAudio = null
        _uiState.update {
            it.copy(
                audioPath = null,
                audioDisplayName = "",
                audioDurationMs = 0L,
                playbackPositionMs = 0L,
                isPlaying = false,
                hasAudioBeats = false,
                audioWaveform = emptyList(),
                audioBeatCount = 0,
                statusToastBn = "অডিও সরানো হয়েছে"
            )
        }
    }

    fun resetStagePositions() {
        _uiState.update { s ->
            s.copy(
                girl = s.girl.copy(x = -0.34f, z = 0.56f, visible = true, exited = false, exitProgress = 0f, facingDir = 0, expression = FaceExpression.HAPPY),
                boy = s.boy.copy(x = 0.34f, z = 0.56f, visible = true, exited = false, exitProgress = 0f, facingDir = 0, expression = FaceExpression.HAPPY),
                third = s.third.copy(x = 0f, z = 0.36f, exited = false, exitProgress = 0f, facingDir = 0),
                camera = com.example.model.CameraState(),
                statusToastBn = "স্টেজ ও ক্যামেরা রিসেট হয়েছে"
            )
        }
    }

    private fun getCachedMb(opt: WhisperModelOption): Float {
        val f = whisperManager.getModelFile(opt)
        return if (f.exists()) f.length() / (1024f * 1024f) else 0f
    }

    private fun prepareMediaPlayer(path: String) {
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
            }
        }
    }

    fun importBackgroundImage(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.filesDir, "backgrounds").apply { mkdirs() }
                val dest = File(dir, "bg_${System.currentTimeMillis()}.jpg")
                appContext.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(dest).use { out -> inp.copyTo(out) }
                } ?: return@runCatching
                loadBackgroundBitmaps(dest.absolutePath)
                _uiState.update { it.copy(backgroundImagePath = dest.absolutePath, statusToastBn = "ব্যাকগ্রাউন্ড ছবি যুক্ত হয়েছে!") }
            }.onFailure { showToast("ছবি লোড করা যায়নি") }
        }
    }

    private fun loadBackgroundBitmaps(path: String) {
        runCatching {
            val main = BitmapFactory.decodeFile(path) ?: return
            // Fast low-res downscale-upscale creates smooth authentic optical depth blur on any API level!
            val tiny = Bitmap.createScaledBitmap(main, (main.width / 18).coerceAtLeast(16), (main.height / 18).coerceAtLeast(16), true)
            val blurred = Bitmap.createScaledBitmap(tiny, (main.width / 4).coerceAtLeast(64), (main.height / 4).coerceAtLeast(64), true)
            tiny.recycle()
            customBackgroundBitmap = main
            blurredBackgroundBitmap = blurred
        }
    }

    // ---- Playback & Recording ----
    fun togglePlayPause() {
        if (_uiState.value.isRecording) return
        if (_uiState.value.isPlaying) pausePlayback() else startPlayback()
    }

    private fun startPlayback() {
        scriptTriggeredEffects.clear()
        lastTouchAtMs = SystemClock.elapsedRealtime()
        playStartClockMs = lastTouchAtMs
        playBaseOffsetMs = _uiState.value.playbackPositionMs
        runCatching {
            mediaPlayer?.let { mp ->
                mp.seekTo(playBaseOffsetMs.toInt())
                mp.start()
            }
        }
        _uiState.update { it.copy(isPlaying = true) }
    }

    private fun pausePlayback() {
        runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
        _uiState.update { it.copy(isPlaying = false, controllersVisible = true) }
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceAtLeast(0L)
        playBaseOffsetMs = clamped
        playStartClockMs = SystemClock.elapsedRealtime()
        runCatching { mediaPlayer?.seekTo(clamped.toInt()) }
        _uiState.update { it.copy(playbackPositionMs = clamped) }
    }

    fun toggleRecord() {
        if (_uiState.value.isRecording) stopRecording() else startRecording()
    }

    private fun startRecording() {
        val state = _uiState.value
        scriptTriggeredEffects.clear()
        runCatching {
            val outDir = File(appContext.filesDir, "exports")
            recorder.start(outDir, state.aspectRatio)
            recordStartClockMs = SystemClock.elapsedRealtime()
            lastTouchAtMs = recordStartClockMs
            mediaPlayer?.let { mp ->
                mp.seekTo(0)
                mp.start()
            }
            _uiState.update {
                it.copy(
                    isRecording = true,
                    isPlaying = true,
                    playbackPositionMs = 0L,
                    recordingElapsedMs = 0L,
                    statusToastBn = "রেকর্ডিং শুরু হয়েছে (30fps MP4)..."
                )
            }
        }.onFailure {
            showToast("রেকর্ডিং শুরু করা যায়নি: ${it.message}")
        }
    }

    private fun stopRecording() {
        val audioPath = _uiState.value.audioPath
        val recordedMs = _uiState.value.recordingElapsedMs
        runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
        _uiState.update { it.copy(isRecording = false, isPlaying = false, controllersVisible = true, statusToastBn = "ভিডিও সেভ ও মিক্স হচ্ছে...") }
        viewModelScope.launch(Dispatchers.IO) {
            val file = recorder.stopAndFinalize(audioPath, maxOf(recordedMs, 1000L))
            withContext(Dispatchers.Main) {
                if (file != null && file.exists()) {
                    _uiState.update {
                        it.copy(
                            lastRecordedVideoPath = file.absolutePath,
                            showPreviewDialog = true,
                            statusToastBn = "ভিডিও তৈরি সম্পন্ন!"
                        )
                    }
                } else {
                    showToast("ভিডিও সেভ ব্যর্থ হয়েছে")
                }
            }
        }
    }

    fun saveLastVideoToGallery() {
        val path = _uiState.value.lastRecordedVideoPath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ok = MediaExportHelper.saveVideoToGallery(appContext, File(path))
            showToast(if (ok) "গ্যালারিতে সেভ হয়েছে!" else "গ্যালারিতে সেভ ব্যর্থ")
        }
    }

    fun exportCoverPng() {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MediaExportHelper.exportCoverPng(
                appContext, _uiState.value, customBackgroundBitmap, blurredBackgroundBitmap, subtitleTypeface
            )
            showToast(if (file != null) "কভার PNG গ্যালারিতে সেভ হয়েছে!" else "কভার সেভ ব্যর্থ")
        }
    }

    // ---- Subtitles ----
    fun importSrt(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching
                val cues = SrtParser.parse(text)
                _uiState.update { it.copy(subtitles = cues, statusToastBn = "${cues.size} টি সাবটাইটেল লাইন যুক্ত!") }
            }.onFailure { showToast("SRT ফাইল পড়া যায়নি") }
        }
    }

    fun applyVadSubtitleLines(rawLines: String) {
        val state = _uiState.value
        val segments = analyzedAudio?.rmsPer50Ms?.let { AudioAnalyzer.detectSpeechSegments(it) } ?: emptyList()
        val cues = SrtParser.alignLinesWithVad(rawLines, segments, state.audioDurationMs)
        _uiState.update { it.copy(subtitles = cues, statusToastBn = "VAD দিয়ে ${cues.size} লাইন বসানো হয়েছে!") }
    }

    fun updateSubtitleCue(cueId: Long, newText: String) {
        _uiState.update { s ->
            val updated = s.subtitles.map { cue ->
                if (cue.id == cueId) cue.copy(text = newText, words = SrtParser.buildWordTimings(newText, cue.startMs, cue.endMs))
                else cue
            }
            s.copy(subtitles = updated)
        }
    }

    fun deleteSubtitleCue(cueId: Long) {
        _uiState.update { s -> s.copy(subtitles = s.subtitles.filterNot { it.id == cueId }) }
    }

    fun cycleCueSpeaker(cueId: Long) {
        _uiState.update { s ->
            val updated = s.subtitles.map { cue ->
                if (cue.id != cueId) cue else {
                    val next = when (cue.speaker) {
                        null -> CharacterId.GIRL
                        CharacterId.GIRL -> CharacterId.BOY
                        CharacterId.BOY -> if (s.third.visible) CharacterId.THIRD else null
                        CharacterId.THIRD -> null
                    }
                    cue.copy(speaker = next)
                }
            }
            s.copy(subtitles = updated)
        }
    }

    fun playDialogueFromStart() {
        if (_uiState.value.subtitles.isEmpty()) {
            showToast("প্রথমে ডায়ালগ লিখুন বা SRT আপলোড করুন")
            return
        }
        _uiState.update { it.copy(showSubtitleDialog = false, playbackPositionMs = 0L) }
        seekTo(0L)
        if (!_uiState.value.isPlaying) startPlayback()
    }

    fun addManualSubtitleCue(text: String) {
        val raw = text.trim()
        if (raw.isEmpty()) return
        val (speaker, clean) = DialogueDirector.extractSpeakerPrefix(raw)
        if (clean.isEmpty()) return
        _uiState.update { s ->
            val lastEnd = s.subtitles.maxOfOrNull { it.endMs } ?: s.playbackPositionMs
            val start = lastEnd + 80L
            val end = start + 2200L
            val cue = SubtitleCue(System.currentTimeMillis(), start, end, clean, SrtParser.buildWordTimings(clean, start, end), speaker = speaker)
            s.copy(subtitles = s.subtitles + cue, statusToastBn = "নতুন সাবটাইটেল লাইন যোগ হয়েছে")
        }
    }

    fun shiftAllSubtitles(deltaMs: Long) {
        _uiState.update { s ->
            if (s.subtitles.isEmpty()) return@update s
            val shifted = s.subtitles.map { cue ->
                val ns = (cue.startMs + deltaMs).coerceAtLeast(0L)
                val ne = maxOf(ns + 350L, cue.endMs + deltaMs)
                cue.copy(startMs = ns, endMs = ne, words = SrtParser.buildWordTimings(cue.text, ns, ne))
            }
            s.copy(subtitles = shifted, statusToastBn = if (deltaMs > 0) "সাবটাইটেল +০.৫ সে. পিছানো হয়েছে" else "সাবটাইটেল -০.৫ সে. এগিয়ে আনা হয়েছে")
        }
    }

    fun exportSrtFile(): File? = runCatching {
        val dir = File(appContext.filesDir, "subtitles").apply { mkdirs() }
        val file = File(dir, "subtitle_${System.currentTimeMillis()}.srt")
        file.writeText(SrtParser.exportSrt(_uiState.value.subtitles))
        file
    }.getOrNull()

    // ---- Whisper Large Model ----
    fun selectWhisperModel(option: WhisperModelOption) {
        _uiState.update { s ->
            s.copy(
                whisperState = s.whisperState.copy(
                    selectedModel = option,
                    isModelCached = whisperManager.isModelCached(option),
                    modelCacheSizeMb = getCachedMb(option),
                    statusMessageBn = ""
                )
            )
        }
    }

    fun downloadSelectedWhisperModel() {
        whisperDownloadJob?.cancel()
        val opt = _uiState.value.whisperState.selectedModel
        val wifiNote = if (!whisperManager.isWifiConnected()) " (সতর্কতা: Wi-Fi চালু নেই)" else ""
        whisperDownloadJob = viewModelScope.launch {
            _uiState.update { s ->
                s.copy(whisperState = s.whisperState.copy(isDownloading = true, statusMessageBn = "ডাউনলোড শুরু হচ্ছে$wifiNote..."))
            }
            val result = whisperManager.downloadModel(opt) { dl, total, pct, msg ->
                _uiState.update { s ->
                    s.copy(
                        whisperState = s.whisperState.copy(
                            isDownloading = pct < 100,
                            downloadedMb = dl,
                            totalMb = total,
                            downloadPercent = pct,
                            statusMessageBn = msg,
                            isModelCached = pct == 100,
                            modelCacheSizeMb = if (pct == 100) getCachedMb(opt) else s.whisperState.modelCacheSizeMb
                        )
                    )
                }
            }
            result.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) return@onFailure
                _uiState.update { s ->
                    s.copy(whisperState = s.whisperState.copy(isDownloading = false, statusMessageBn = err.message ?: "ডাউনলোড ব্যর্থ"))
                }
            }
        }
    }

    fun cancelWhisperDownload() {
        whisperDownloadJob?.cancel()
        whisperDownloadJob = null
        _uiState.update { s ->
            s.copy(whisperState = s.whisperState.copy(isDownloading = false, statusMessageBn = "ডাউনলোড থামানো হয়েছে (পরে আবার শুরু হবে)।"))
        }
    }

    fun deleteSelectedWhisperModel() {
        val opt = _uiState.value.whisperState.selectedModel
        whisperManager.deleteCachedModel(opt)
        _uiState.update { s ->
            s.copy(whisperState = s.whisperState.copy(isModelCached = false, modelCacheSizeMb = 0f, downloadPercent = 0, statusMessageBn = "ক্যাশ মুছে ফেলা হয়েছে।"))
        }
    }

    fun runWhisperTranscription() {
        val audio = _uiState.value.audioPath
        if (audio.isNullOrBlank()) {
            showToast("প্রথমে একটি অডিও আপলোড করুন")
            return
        }
        val opt = _uiState.value.whisperState.selectedModel
        viewModelScope.launch {
            _uiState.update { s ->
                s.copy(whisperState = s.whisperState.copy(isTranscribing = true, transcribePercent = 0, statusMessageBn = "প্রস্তুতি হচ্ছে..."))
            }
            val res = whisperManager.transcribeBengali(audio, opt) { pct, msg ->
                _uiState.update { s ->
                    s.copy(whisperState = s.whisperState.copy(isTranscribing = pct < 100, transcribePercent = pct, statusMessageBn = msg))
                }
            }
            res.onSuccess { cues ->
                _uiState.update { s ->
                    s.copy(
                        subtitles = cues,
                        whisperState = s.whisperState.copy(isTranscribing = false, transcribePercent = 100, statusMessageBn = "${cues.size} লাইন সাবটাইটেল তৈরি হয়েছে!"),
                        statusToastBn = "অটো সাবটাইটেল তৈরি সম্পন্ন!"
                    )
                }
            }.onFailure { err ->
                _uiState.update { s ->
                    s.copy(whisperState = s.whisperState.copy(isTranscribing = false, statusMessageBn = err.message ?: "ব্যর্থ হয়েছে"))
                }
            }
        }
    }

    // ---- Timeline Scripts ----
    fun loadBuiltInScript(name: String) {
        val events = BuiltInScripts.getScript(name)
        scriptTriggeredEffects.clear()
        _uiState.update { it.copy(timelineEvents = events, activeScriptName = name, statusToastBn = "\"$name\" স্ক্রিপ্ট চালু!") }
    }

    fun addTimelineEvent(event: TimelineEvent) {
        _uiState.update { it.copy(timelineEvents = (it.timelineEvents + event).sortedBy { e -> e.startMs }) }
    }

    fun removeTimelineEvent(id: Long) {
        _uiState.update { it.copy(timelineEvents = it.timelineEvents.filterNot { e -> e.id == id }) }
    }

    fun undoLastTimelineEvent() {
        _uiState.update { s ->
            if (s.timelineEvents.isEmpty()) s else s.copy(timelineEvents = s.timelineEvents.dropLast(1))
        }
    }

    // ---- Projects Save/Load ----
    fun saveCurrentProject(projectName: String) {
        val s = _uiState.value
        val name = projectName.trim().ifBlank { s.currentProjectName }
        viewModelScope.launch(Dispatchers.IO) {
            val entity = StudioProjectEntity(
                id = s.currentProjectId ?: 0L,
                name = name,
                updatedAtMs = System.currentTimeMillis(),
                builtInScene = s.builtInScene.name,
                backgroundImagePath = s.backgroundImagePath,
                audioPath = s.audioPath,
                audioDisplayName = s.audioDisplayName,
                audioDurationMs = s.audioDurationMs,
                aspectRatio = s.aspectRatio.name,
                subtitleSize = s.subtitleSize.name,
                lipSyncPreset = s.lipSyncPreset.name,
                autoChoreography = s.autoChoreography,
                subtitlesJson = StudioJsonSerializer.encodeSubtitles(s.subtitles),
                timelineJson = StudioJsonSerializer.encodeTimeline(s.timelineEvents),
                activeScriptName = s.activeScriptName,
                girlJson = StudioJsonSerializer.encodeCharacter(s.girl),
                boyJson = StudioJsonSerializer.encodeCharacter(s.boy),
                thirdJson = StudioJsonSerializer.encodeCharacter(s.third)
            )
            val savedId = repository.saveProject(entity)
            _uiState.update { it.copy(currentProjectId = savedId, currentProjectName = name, statusToastBn = "প্রজেক্ট সেভ হয়েছে!") }
        }
    }

    fun loadProject(entity: StudioProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!entity.backgroundImagePath.isNullOrBlank()) loadBackgroundBitmaps(entity.backgroundImagePath)
            else { customBackgroundBitmap = null; blurredBackgroundBitmap = null }
            if (!entity.audioPath.isNullOrBlank()) {
                prepareMediaPlayer(entity.audioPath)
                analyzedAudio = AudioAnalyzer.analyzeAudio(entity.audioPath)
            }
            _uiState.update {
                it.copy(
                    currentProjectId = entity.id,
                    currentProjectName = entity.name,
                    builtInScene = runCatching { BuiltInScene.valueOf(entity.builtInScene) }.getOrDefault(BuiltInScene.PARK),
                    backgroundImagePath = entity.backgroundImagePath,
                    audioPath = entity.audioPath,
                    audioDisplayName = entity.audioDisplayName,
                    audioDurationMs = entity.audioDurationMs,
                    aspectRatio = runCatching { AspectRatioMode.valueOf(entity.aspectRatio) }.getOrDefault(AspectRatioMode.PORTRAIT_9_16),
                    subtitleSize = runCatching { SubtitleSizeMode.valueOf(entity.subtitleSize) }.getOrDefault(SubtitleSizeMode.MEDIUM),
                    lipSyncPreset = runCatching { LipSyncPreset.valueOf(entity.lipSyncPreset) }.getOrDefault(LipSyncPreset.BOTH),
                    autoChoreography = entity.autoChoreography,
                    subtitles = StudioJsonSerializer.decodeSubtitles(entity.subtitlesJson),
                    timelineEvents = StudioJsonSerializer.decodeTimeline(entity.timelineJson),
                    activeScriptName = entity.activeScriptName,
                    girl = StudioJsonSerializer.decodeCharacter(entity.girlJson, CharacterId.GIRL),
                    boy = StudioJsonSerializer.decodeCharacter(entity.boyJson, CharacterId.BOY),
                    third = StudioJsonSerializer.decodeCharacter(entity.thirdJson, CharacterId.THIRD),
                    showProjectsDialog = false,
                    statusToastBn = "\"${entity.name}\" খোলা হয়েছে!"
                )
            }
        }
    }

    fun deleteProject(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteProject(id) }
    }

    // ---- Dialog Visibility ----
    fun setShowPreviewDialog(show: Boolean) = _uiState.update { it.copy(showPreviewDialog = show) }
    fun setShowSubtitleDialog(show: Boolean) = _uiState.update { it.copy(showSubtitleDialog = show) }
    fun setShowProjectsDialog(show: Boolean) = _uiState.update { it.copy(showProjectsDialog = show) }
    fun setShowWhisperDialog(show: Boolean) = _uiState.update { it.copy(showWhisperDialog = show) }
    fun setShowTimelineEditor(show: Boolean) = _uiState.update { it.copy(showTimelineEditor = show) }
    fun clearToast() = _uiState.update { it.copy(statusToastBn = null) }

    fun showToast(msg: String) = _uiState.update { it.copy(statusToastBn = msg) }

    override fun onCleared() {
        super.onCleared()
        simulationJob?.cancel()
        runCatching { mediaPlayer?.release() }
        customBackgroundBitmap?.recycle()
        blurredBackgroundBitmap?.recycle()
    }
}
