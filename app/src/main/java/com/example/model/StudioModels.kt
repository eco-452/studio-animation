package com.example.model

enum class CharacterId(val labelBn: String) {
    GIRL("মেয়ে"),
    BOY("ছেলে"),
    THIRD("তৃতীয়")
}

enum class ThirdCharacterType(val labelBn: String, val emoji: String) {
    NONE("নেই", "🚫"),
    CAT("বিড়াল", "🐱"),
    DOG("কুকুর", "🐶"),
    GRANDPA("দাদু", "👴"),
    TEACHER("শিক্ষক", "🧑‍🏫")
}

enum class FaceExpression(val labelBn: String, val emoji: String) {
    HAPPY("হাসি", "😊"),
    BIG_GRIN("বড় হাসি", "😁"),
    SURPRISED("অবাক", "😮"),
    SAD("দুঃখ", "😢"),
    ANGRY("রাগ", "😡"),
    WINK("চোখ টিপ", "😉"),
    LOVE("প্রেম", "😍"),
    SLEEPY("ঘুমন্ত", "😴"),
    TONGUE("জিভ বের", "😛"),
    CRY("কান্না", "😭")
}

enum class CharacterAction(val labelBn: String) {
    WALK_LEFT("বামে হাঁটা"),
    WALK_RIGHT("ডানে হাঁটা"),
    MOVE_NEAR("কাছে আসা"),
    MOVE_FAR("দূরে যাওয়া"),
    WAVE_LEFT("বাম হাত"),
    WAVE_RIGHT("ডান হাত"),
    WAVE_BOTH("দুই হাত"),
    KICK_LEFT("বাম পা"),
    KICK_RIGHT("ডান পা"),
    DANCE("নাচ"),
    TALK("মুখ নাড়া")
}

enum class StageProp(val labelBn: String, val emoji: String) {
    NONE("নেই", "✖"),
    BALLOON("বেলুন", "🎈"),
    FLOWER("ফুল", "🌸"),
    PHONE("মোবাইল", "📱"),
    UMBRELLA("ছাতা", "☂️"),
    GUITAR("গিটার", "🎸")
}

enum class BuiltInScene(val labelBn: String, val emoji: String) {
    PARK("পার্ক", "🌳"),
    ROOM("ঘর", "🛋️"),
    STAGE("মঞ্চ", "🎭"),
    BEACH("সৈকত", "🏖️")
}

enum class AspectRatioMode(
    val labelBn: String,
    val ratioLabel: String,
    val videoWidth: Int,
    val videoHeight: Int
) {
    PORTRAIT_9_16("৯:১৬", "720×1280", 720, 1280),
    SQUARE_1_1("১:১", "1080×1080", 1080, 1080),
    LANDSCAPE_16_9("১৬:৯", "1280×720", 1280, 720);

    val aspectFloat: Float get() = videoWidth.toFloat() / videoHeight.toFloat()
}

enum class SubtitleSizeMode(val labelBn: String, val scaleFactor: Float) {
    SMALL("ছোট", 0.80f),
    MEDIUM("মাঝারি", 1.0f),
    LARGE("বড়", 1.24f)
}

enum class LipSyncPreset(val labelBn: String) {
    GIRL_ONLY("মেয়ে একা"),
    BOY_ONLY("ছেলে একা"),
    BOTH("দুজনেই")
}

enum class ComicEffectType(val emoji: String, val labelBn: String) {
    BOOM("💥", "বুম"),
    HEART("❤️", "ভালোবাসা"),
    STAR("⭐", "তারা"),
    QUESTION("❓", "প্রশ্ন"),
    ANGER("💢", "রাগ"),
    LAUGH("😂", "হাসি"),
    MUSIC("🎵", "সুর"),
    SPARKLE("✨", "ঝিলিক"),
    ZZZ("💤", "ঘুম"),
    FIRE("🔥", "আগুন")
}

enum class SoundEffectType(val labelBn: String, val emoji: String, val durationMs: Long) {
    POP("পপ", "🫧", 180L),
    BOING("বোইং", "🌀", 480L),
    DRUM("ড্রাম", "🥁", 620L),
    CLAP("তালি", "👏", 520L),
    WHISTLE("বাঁশি", "🪈", 550L),
    LAUGH("হাসি", "🤣", 720L),
    BELL("ঘণ্টা", "🔔", 780L),
    HORN("হর্ন", "📯", 460L),
    SAD_TROMBONE("দুঃখের সুর", "🎺", 1300L)
}

enum class StudioTab(val labelBn: String, val emoji: String) {
    SCENE("দৃশ্য", "🎬"),
    STYLE("সাজ", "🎭"),
    EFFECT("ইফেক্ট", "✨"),
    SOUND("সাউন্ড", "🎵"),
    EXPORT("এক্সপোর্ট", "⚙")
}

enum class CameraHoldAction {
    ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT, PAN_UP, PAN_DOWN
}

data class CharacterState(
    val id: CharacterId,
    val thirdType: ThirdCharacterType = ThirdCharacterType.CAT,
    val x: Float = when (id) {
        CharacterId.GIRL -> -0.34f
        CharacterId.BOY -> 0.34f
        CharacterId.THIRD -> 0f
    },
    val z: Float = if (id == CharacterId.THIRD) 0.38f else 0.56f, // 0 = far/small/high, 1 = near/large/low
    val visible: Boolean = id != CharacterId.THIRD,
    val exited: Boolean = false,
    val exitProgress: Float = 0f, // 0 = on stage, 1 = fully walked off
    val facingDir: Int = 0, // -1 left, 0 front, +1 right
    val expression: FaceExpression = FaceExpression.HAPPY,
    val outfitIndex: Int = 0,
    val hasHat: Boolean = false,
    val hasSunglasses: Boolean = false,
    val hasBag: Boolean = false,
    val prop: StageProp = StageProp.NONE,
    val activeActions: Set<CharacterAction> = emptySet(),
    val scriptActions: Set<CharacterAction> = emptySet(),
    val autoTalkActive: Boolean = false,
    val autoDanceActive: Boolean = false,
    val autoWaveSide: Int = 0, // 0 none, -1 left, +1 right, 2 both
    val bubbleText: String = "",
    val bubbleEndTimeMs: Long = 0L,
    val isBlinking: Boolean = false,
    val nextBlinkAtMs: Long = 2800L,
    val walkCycle: Float = 0f,
    val waveCycle: Float = 0f,
    val danceCycle: Float = 0f,
    val talkCycle: Float = 0f
) {
    val combinedActions: Set<CharacterAction>
        get() = buildSet {
            addAll(activeActions)
            addAll(scriptActions)
            if (autoTalkActive) add(CharacterAction.TALK)
            if (autoDanceActive) add(CharacterAction.DANCE)
            when (autoWaveSide) {
                -1 -> add(CharacterAction.WAVE_LEFT)
                1 -> add(CharacterAction.WAVE_RIGHT)
                2 -> add(CharacterAction.WAVE_BOTH)
            }
        }
}

data class SubtitleWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class SubtitleCue(
    val id: Long,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<SubtitleWord> = emptyList(),
    val speaker: CharacterId? = null
)

data class TimelineEvent(
    val id: Long,
    val startMs: Long,
    val durationMs: Long,
    val target: CharacterId,
    val action: CharacterAction,
    val expression: FaceExpression? = null,
    val effect: ComicEffectType? = null,
    val bubbleText: String = ""
)

data class ActiveComicEffect(
    val id: Long,
    val type: ComicEffectType,
    val target: CharacterId,
    val startTimeMs: Long,
    val durationMs: Long = 1600L
)

data class CameraState(
    val zoom: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val shakeIntensity: Float = 0f,
    val focusTarget: CharacterId? = null
)

data class SfxRecordEvent(
    val type: SoundEffectType,
    val timestampMs: Long
)

enum class WhisperModelOption(
    val id: String,
    val displayNameBn: String,
    val fileName: String,
    val approxSizeMb: Int,
    val downloadUrl: String
) {
    LARGE_V3_TURBO_Q5(
        id = "large-v3-turbo-q5_0",
        displayNameBn = "large-v3-turbo (q5) — ডিফল্ট",
        fileName = "ggml-large-v3-turbo-q5_0.bin",
        approxSizeMb = 574,
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo-q5_0.bin"
    ),
    LARGE_V3_TURBO_Q8(
        id = "large-v3-turbo-q8_0",
        displayNameBn = "large-v3-turbo (q8) — উচ্চ মান",
        fileName = "ggml-large-v3-turbo-q8_0.bin",
        approxSizeMb = 874,
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo-q8_0.bin"
    ),
    LARGE_V3_Q5(
        id = "large-v3-q5_0",
        displayNameBn = "large-v3 (q5) — সর্বোচ্চ সঠিক",
        fileName = "ggml-large-v3-q5_0.bin",
        approxSizeMb = 1080,
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-q5_0.bin"
    )
}

data class WhisperProgressState(
    val isDownloading: Boolean = false,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val downloadPercent: Int = 0,
    val isTranscribing: Boolean = false,
    val transcribePercent: Int = 0,
    val statusMessageBn: String = "",
    val selectedModel: WhisperModelOption = WhisperModelOption.LARGE_V3_TURBO_Q5,
    val isModelCached: Boolean = false,
    val modelCacheSizeMb: Float = 0f,
    val isNativeEngineReady: Boolean = false
)

data class StudioUiState(
    val currentProjectId: Long? = null,
    val currentProjectName: String = "নতুন মজার শর্ট",
    val selectedTab: StudioTab = StudioTab.SCENE,
    val aspectRatio: AspectRatioMode = AspectRatioMode.PORTRAIT_9_16,
    val builtInScene: BuiltInScene = BuiltInScene.PARK,
    val backgroundImagePath: String? = null,
    val audioPath: String? = null,
    val audioDisplayName: String = "",
    val audioDurationMs: Long = 0L,
    val playbackPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val controllersVisible: Boolean = true,
    val lipSyncPreset: LipSyncPreset = LipSyncPreset.BOTH,
    val autoChoreography: Boolean = false,
    val autoDialogueActing: Boolean = true,
    val autoDialogueMovement: Boolean = true,
    val subtitleSize: SubtitleSizeMode = SubtitleSizeMode.MEDIUM,
    val subtitles: List<SubtitleCue> = emptyList(),
    val timelineEvents: List<TimelineEvent> = emptyList(),
    val activeScriptName: String = "",
    val girl: CharacterState = CharacterState(CharacterId.GIRL),
    val boy: CharacterState = CharacterState(CharacterId.BOY),
    val third: CharacterState = CharacterState(CharacterId.THIRD, thirdType = ThirdCharacterType.NONE, visible = false),
    val activeEffects: List<ActiveComicEffect> = emptyList(),
    val camera: CameraState = CameraState(),
    val whisperState: WhisperProgressState = WhisperProgressState(),
    val lastRecordedVideoPath: String? = null,
    val showPreviewDialog: Boolean = false,
    val showSubtitleDialog: Boolean = false,
    val showProjectsDialog: Boolean = false,
    val showWhisperDialog: Boolean = false,
    val showTimelineEditor: Boolean = false,
    val statusToastBn: String? = null,
    val hasAudioBeats: Boolean = false,
    val audioWaveform: List<Float> = emptyList(),
    val audioBeatCount: Int = 0
)
