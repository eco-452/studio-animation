package com.example.subtitle

import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.FaceExpression
import com.example.model.LipSyncPreset
import com.example.model.SubtitleCue

data class DialogueCueDirective(
    val talk: Boolean = false,
    val waveSide: Int = 0, // -1 left, 0 none, +1 right, 2 both
    val dance: Boolean = false,
    val movementAction: CharacterAction? = null,
    val suggestedExpression: FaceExpression? = null
)

/**
 * Pure offline Bengali dialogue-to-acting director.
 * Maps spoken dialogue lines + selected speaker mode (Girl Only / Boy Only / Both)
 * into realistic lip-sync, expressive hand gestures, facial emotion, and gentle stage movement.
 * Manual controller holds ALWAYS override these directives immediately.
 */
object DialogueDirector {

    private val speakerPrefixRegex = Regex("""^\s*(মেয়ে|মেয়ে|girl|g|ছেলে|boy|b|তৃতীয়|তৃতীয়|বিড়াল|কুকুর|দাদু|শিক্ষক)\s*[:\-]\s*(.+)$""", RegexOption.IGNORE_CASE)

    fun extractSpeakerPrefix(rawLine: String): Pair<CharacterId?, String> {
        val match = speakerPrefixRegex.matchEntire(rawLine.trim()) ?: return null to rawLine.trim()
        val label = match.groupValues[1].lowercase()
        val cleanText = match.groupValues[2].trim()
        val speaker = when {
            label.contains("মেয়") || label.contains("মেয়ে") || label == "girl" || label == "g" -> CharacterId.GIRL
            label.contains("ছেল") || label == "boy" || label == "b" -> CharacterId.BOY
            else -> CharacterId.THIRD
        }
        return speaker to cleanText
    }

    fun resolveSpeakerForCue(
        cue: SubtitleCue,
        cueIndex: Int,
        preset: LipSyncPreset,
        thirdVisible: Boolean
    ): CharacterId {
        // Explicit per-line speaker takes top priority (unless preset forces solo mode)
        return when (preset) {
            LipSyncPreset.GIRL_ONLY -> CharacterId.GIRL
            LipSyncPreset.BOY_ONLY -> CharacterId.BOY
            LipSyncPreset.BOTH -> {
                val explicit = cue.speaker
                when {
                    explicit == CharacterId.THIRD && thirdVisible -> CharacterId.THIRD
                    explicit == CharacterId.GIRL || explicit == CharacterId.BOY -> explicit
                    else -> if (cueIndex % 2 == 0) CharacterId.GIRL else CharacterId.BOY
                }
            }
        }
    }

    fun directCharacter(
        characterId: CharacterId,
        activeCue: SubtitleCue?,
        cueIndex: Int,
        preset: LipSyncPreset,
        thirdVisible: Boolean,
        activeTimeMs: Long,
        enableActing: Boolean,
        enableMovement: Boolean
    ): DialogueCueDirective {
        if (!enableActing || activeCue == null) return DialogueCueDirective()

        val speaker = resolveSpeakerForCue(activeCue, cueIndex, preset, thirdVisible)
        val isSpeaking = speaker == characterId
        val text = activeCue.text.lowercase()
        val elapsedInCue = (activeTimeMs - activeCue.startMs).coerceAtLeast(0L)
        val cueDuration = (activeCue.endMs - activeCue.startMs).coerceAtLeast(400L)
        val phase = elapsedInCue.toFloat() / cueDuration.toFloat()

        // Infer emotion from Bengali keywords & punctuation
        val isQuestion = text.contains("?") || listOf("কি ", "কী ", "কেন", "কখন", "কোথায়", "কোথায়", "নাকি", "সত্যি").any { text.contains(it) }
        val isLaughOrJoy = listOf("হা হা", "হাহা", "মজা", "হাসি", "দারুণ", "খুশি", "নাচ", "পার্টি", "উফ দারুণ", "হুররে").any { text.contains(it) }
        val isAngry = listOf("রাগ", "চুপ", "পাগল", "বোকা", "খারাপ", "ধমক", "মার", "বাজে", "কেন করলে").any { text.contains(it) }
        val isSadOrCry = listOf("দুঃখ", "কান্না", "সরি", "ব্যথা", "মিস", "মন খারাপ", "কাঁদ", "ভুল হয়ে").any { text.contains(it) }
        val isLove = listOf("ভালোবাস", "প্রেম", "সুন্দর", "মিষ্টি", "কিউট", "ধন্যবাদ", "জানু", "প্রিয়").any { text.contains(it) }
        val isSleepy = listOf("ঘুম", "ক্লান্ত", "রাত", "হাই").any { text.contains(it) }
        val isExclaim = text.contains("!")

        if (!isSpeaking) {
            // Subtle listener reaction!
            val listenerExpr = when {
                isLaughOrJoy -> FaceExpression.HAPPY
                isLove -> FaceExpression.LOVE
                isAngry -> FaceExpression.SURPRISED
                else -> null
            }
            return DialogueCueDirective(
                talk = false,
                waveSide = 0,
                dance = false,
                movementAction = null,
                suggestedExpression = listenerExpr
            )
        }

        // Expressive hand gesture cadence synced to speaking duration
        val beatSlot = (elapsedInCue / 650L).toInt() % 3
        val waveSide = when {
            isLaughOrJoy || isLove || isExclaim -> if (phase < 0.65f) 2 else if (characterId == CharacterId.GIRL) -1 else 1
            isAngry -> if (beatSlot % 2 == 0) 1 else -1
            isSadOrCry -> if (beatSlot == 0) -1 else 0
            isQuestion -> if (beatSlot == 0) 1 else if (beatSlot == 1) 2 else -1
            else -> when (beatSlot) {
                0 -> -1
                1 -> 1
                else -> 2
            }
        }

        val expr = when {
            isLove -> FaceExpression.LOVE
            isLaughOrJoy -> FaceExpression.BIG_GRIN
            isAngry -> FaceExpression.ANGRY
            isSadOrCry -> if (text.contains("কান্না") || text.contains("কাঁদ")) FaceExpression.CRY else FaceExpression.SAD
            isSleepy -> FaceExpression.SLEEPY
            isQuestion -> FaceExpression.SURPRISED
            isExclaim -> FaceExpression.BIG_GRIN
            else -> FaceExpression.HAPPY
        }

        // Smart optional movement during dialogue (gentle, safe bounds handled in ViewModel)
        val moveAction = if (enableMovement) {
            when {
                isLaughOrJoy -> null // dances instead!
                isLove -> if (phase < 0.45f) CharacterAction.MOVE_NEAR else null
                isAngry -> if (phase < 0.40f) {
                    if (characterId == CharacterId.GIRL) CharacterAction.WALK_RIGHT else CharacterAction.WALK_LEFT
                } else null
                isSadOrCry -> if (phase < 0.35f) CharacterAction.MOVE_FAR else null
                isQuestion -> if (phase < 0.30f) CharacterAction.MOVE_NEAR else null
                else -> when ((elapsedInCue / 1400L).toInt() % 4) {
                    0 -> if (characterId == CharacterId.GIRL) CharacterAction.WALK_RIGHT else CharacterAction.WALK_LEFT
                    1 -> CharacterAction.MOVE_NEAR
                    2 -> if (characterId == CharacterId.GIRL) CharacterAction.WALK_LEFT else CharacterAction.WALK_RIGHT
                    else -> null
                }
            }
        } else null

        return DialogueCueDirective(
            talk = true,
            waveSide = waveSide,
            dance = enableMovement && isLaughOrJoy,
            movementAction = moveAction,
            suggestedExpression = expr
        )
    }
}
