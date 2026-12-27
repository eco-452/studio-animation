package com.example.data

import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.CharacterState
import com.example.model.ComicEffectType
import com.example.model.FaceExpression
import com.example.model.StageProp
import com.example.model.SubtitleCue
import com.example.model.SubtitleWord
import com.example.model.ThirdCharacterType
import com.example.model.TimelineEvent
import org.json.JSONArray
import org.json.JSONObject

object StudioJsonSerializer {

    fun encodeSubtitles(cues: List<SubtitleCue>): String {
        val arr = JSONArray()
        cues.forEach { cue ->
            val obj = JSONObject().apply {
                put("id", cue.id)
                put("startMs", cue.startMs)
                put("endMs", cue.endMs)
                put("text", cue.text)
                cue.speaker?.let { put("speaker", it.name) }
                val wArr = JSONArray()
                cue.words.forEach { w ->
                    wArr.put(JSONObject().apply {
                        put("text", w.text)
                        put("startMs", w.startMs)
                        put("endMs", w.endMs)
                    })
                }
                put("words", wArr)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeSubtitles(json: String): List<SubtitleCue> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                val wArr = obj.optJSONArray("words")
                val words = if (wArr != null) {
                    List(wArr.length()) { j ->
                        val wo = wArr.getJSONObject(j)
                        SubtitleWord(
                            text = wo.optString("text"),
                            startMs = wo.optLong("startMs"),
                            endMs = wo.optLong("endMs")
                        )
                    }
                } else emptyList()
                val speaker = obj.optString("speaker", "").takeIf { it.isNotEmpty() }?.let {
                    runCatching { CharacterId.valueOf(it) }.getOrNull()
                }
                SubtitleCue(
                    id = obj.optLong("id", i.toLong()),
                    startMs = obj.optLong("startMs"),
                    endMs = obj.optLong("endMs"),
                    text = obj.optString("text"),
                    words = words,
                    speaker = speaker
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeTimeline(events: List<TimelineEvent>): String {
        val arr = JSONArray()
        events.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("startMs", e.startMs)
                put("durationMs", e.durationMs)
                put("target", e.target.name)
                put("action", e.action.name)
                e.expression?.let { put("expression", it.name) }
                e.effect?.let { put("effect", it.name) }
                put("bubbleText", e.bubbleText)
            })
        }
        return arr.toString()
    }

    fun decodeTimeline(json: String): List<TimelineEvent> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val target = runCatching { CharacterId.valueOf(o.getString("target")) }.getOrDefault(CharacterId.GIRL)
                val action = runCatching { CharacterAction.valueOf(o.getString("action")) }.getOrDefault(CharacterAction.WAVE_RIGHT)
                val expr = o.optString("expression", "").takeIf { it.isNotEmpty() }?.let {
                    runCatching { FaceExpression.valueOf(it) }.getOrNull()
                }
                val eff = o.optString("effect", "").takeIf { it.isNotEmpty() }?.let {
                    runCatching { ComicEffectType.valueOf(it) }.getOrNull()
                }
                TimelineEvent(
                    id = o.optLong("id", i.toLong()),
                    startMs = o.optLong("startMs"),
                    durationMs = o.optLong("durationMs", 1500L),
                    target = target,
                    action = action,
                    expression = expr,
                    effect = eff,
                    bubbleText = o.optString("bubbleText", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeCharacter(state: CharacterState): String = JSONObject().apply {
        put("id", state.id.name)
        put("thirdType", state.thirdType.name)
        put("x", state.x.toDouble())
        put("z", state.z.toDouble())
        put("visible", state.visible)
        put("expression", state.expression.name)
        put("outfitIndex", state.outfitIndex)
        put("hasHat", state.hasHat)
        put("hasSunglasses", state.hasSunglasses)
        put("hasBag", state.hasBag)
        put("prop", state.prop.name)
    }.toString()

    fun decodeCharacter(json: String, fallbackId: CharacterId): CharacterState {
        if (json.isBlank()) return CharacterState(fallbackId)
        return runCatching {
            val o = JSONObject(json)
            val id = runCatching { CharacterId.valueOf(o.getString("id")) }.getOrDefault(fallbackId)
            CharacterState(
                id = id,
                thirdType = runCatching { ThirdCharacterType.valueOf(o.optString("thirdType")) }.getOrDefault(ThirdCharacterType.NONE),
                x = o.optDouble("x", if (id == CharacterId.GIRL) -0.34 else if (id == CharacterId.BOY) 0.34 else 0.0).toFloat(),
                z = o.optDouble("z", if (id == CharacterId.THIRD) 0.38 else 0.56).toFloat(),
                visible = o.optBoolean("visible", id != CharacterId.THIRD),
                expression = runCatching { FaceExpression.valueOf(o.optString("expression")) }.getOrDefault(FaceExpression.HAPPY),
                outfitIndex = o.optInt("outfitIndex", 0),
                hasHat = o.optBoolean("hasHat", false),
                hasSunglasses = o.optBoolean("hasSunglasses", false),
                hasBag = o.optBoolean("hasBag", false),
                prop = runCatching { StageProp.valueOf(o.optString("prop")) }.getOrDefault(StageProp.NONE)
            )
        }.getOrDefault(CharacterState(fallbackId))
    }
}
