package com.example.data

import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.ComicEffectType
import com.example.model.FaceExpression
import com.example.model.TimelineEvent

object BuiltInScripts {

    val scriptNames = listOf(
        "ঢোকা-অবাক-নাচ",
        "ঝগড়া-মিল",
        "প্রেম",
        "ঘুম-জাগা"
    )

    fun getScript(name: String): List<TimelineEvent> = when (name) {
        "ঢোকা-অবাক-নাচ" -> listOf(
            TimelineEvent(1L, 0L, 1800L, CharacterId.GIRL, CharacterAction.WALK_RIGHT, FaceExpression.HAPPY),
            TimelineEvent(2L, 400L, 1800L, CharacterId.BOY, CharacterAction.WALK_LEFT, FaceExpression.HAPPY),
            TimelineEvent(3L, 2200L, 1500L, CharacterId.GIRL, CharacterAction.WAVE_BOTH, FaceExpression.SURPRISED, ComicEffectType.QUESTION, "আরে! তুমি এখানে?"),
            TimelineEvent(4L, 2600L, 1500L, CharacterId.BOY, CharacterAction.WAVE_RIGHT, FaceExpression.SURPRISED, ComicEffectType.BOOM, "ওহ মাই গড!"),
            TimelineEvent(5L, 4200L, 3500L, CharacterId.GIRL, CharacterAction.DANCE, FaceExpression.BIG_GRIN, ComicEffectType.SPARKLE),
            TimelineEvent(6L, 4200L, 3500L, CharacterId.BOY, CharacterAction.DANCE, FaceExpression.BIG_GRIN, ComicEffectType.MUSIC)
        )
        "ঝগড়া-মিল" -> listOf(
            TimelineEvent(10L, 0L, 2000L, CharacterId.GIRL, CharacterAction.TALK, FaceExpression.ANGRY, ComicEffectType.ANGER, "তুমি আমার আইসক্রিম খেলে!"),
            TimelineEvent(11L, 1800L, 2000L, CharacterId.BOY, CharacterAction.WAVE_BOTH, FaceExpression.SURPRISED, ComicEffectType.QUESTION, "না তো! বিড়াল খেয়েছে!"),
            TimelineEvent(12L, 3800L, 1800L, CharacterId.GIRL, CharacterAction.KICK_RIGHT, FaceExpression.CRY, ComicEffectType.BOOM),
            TimelineEvent(13L, 4000L, 1800L, CharacterId.BOY, CharacterAction.MOVE_FAR, FaceExpression.SAD),
            TimelineEvent(14L, 5800L, 2000L, CharacterId.BOY, CharacterAction.MOVE_NEAR, FaceExpression.LOVE, ComicEffectType.HEART, "সরি! নতুন কিনে দেব!"),
            TimelineEvent(15L, 7200L, 2400L, CharacterId.GIRL, CharacterAction.DANCE, FaceExpression.BIG_GRIN, ComicEffectType.LAUGH, "হ্যাঁ! এখন ঠিক আছে!")
        )
        "প্রেম" -> listOf(
            TimelineEvent(20L, 0L, 2200L, CharacterId.BOY, CharacterAction.MOVE_NEAR, FaceExpression.LOVE, ComicEffectType.HEART, "তোমাকে খুব সুন্দর লাগছে!"),
            TimelineEvent(21L, 1800L, 2200L, CharacterId.GIRL, CharacterAction.WAVE_LEFT, FaceExpression.WINK, ComicEffectType.SPARKLE, "সত্যি বলছো তো?"),
            TimelineEvent(22L, 4000L, 2400L, CharacterId.BOY, CharacterAction.DANCE, FaceExpression.LOVE, ComicEffectType.MUSIC),
            TimelineEvent(23L, 4200L, 2400L, CharacterId.GIRL, CharacterAction.DANCE, FaceExpression.LOVE, ComicEffectType.HEART)
        )
        "ঘুম-জাগা" -> listOf(
            TimelineEvent(30L, 0L, 2800L, CharacterId.BOY, CharacterAction.TALK, FaceExpression.SLEEPY, ComicEffectType.ZZZ, "খুব ঘুম পাচ্ছে..."),
            TimelineEvent(31L, 2600L, 1400L, CharacterId.GIRL, CharacterAction.WAVE_BOTH, FaceExpression.ANGRY, ComicEffectType.FIRE, "ওঠো! বেলা হয়ে গেছে!"),
            TimelineEvent(32L, 3900L, 1600L, CharacterId.BOY, CharacterAction.KICK_LEFT, FaceExpression.SURPRISED, ComicEffectType.BOOM, "অ্যাঁ! পরীক্ষা নাকি?"),
            TimelineEvent(33L, 5600L, 2500L, CharacterId.GIRL, CharacterAction.DANCE, FaceExpression.TONGUE, ComicEffectType.LAUGH, "হা হা! আজ ছুটির দিন!"),
            TimelineEvent(34L, 5800L, 2500L, CharacterId.BOY, CharacterAction.WAVE_BOTH, FaceExpression.BIG_GRIN, ComicEffectType.STAR)
        )
        else -> emptyList()
    }
}
