package com.example.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import com.example.model.ActiveComicEffect
import com.example.model.CharacterId
import com.example.model.CharacterState
import com.example.model.StudioUiState
import com.example.model.SubtitleCue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object StageRenderer {

    private val bubbleShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 0, 0, 0); style = Paint.Style.FILL }
    private val bubbleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(34, 24, 48)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val bubbleText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(28, 22, 42)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val burstPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val effectPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val subtitlePill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 255, 216, 61); style = Paint.Style.FILL }
    private val subtitleStroke = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
        textAlign = Paint.Align.LEFT
    }
    private val subtitleFill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.LEFT
    }

    fun renderStageFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        state: StudioUiState,
        customBg: Bitmap?,
        blurredBg: Bitmap?,
        timeMs: Long,
        subtitleTypeface: Typeface?,
        isRecordingExport: Boolean
    ) {
        val timeSec = timeMs / 1000f
        val avgCharX = (state.girl.x + state.boy.x) * 0.5f

        canvas.save()
        val cam = state.camera
        var targetPanX = cam.panX
        var targetPanY = cam.panY
        var targetZoom = cam.zoom.coerceIn(0.85f, 2.2f)

        when (cam.focusTarget) {
            CharacterId.GIRL -> {
                targetZoom = maxOf(targetZoom, 1.55f)
                targetPanX = -state.girl.x * 0.40f
                targetPanY = 0.08f
            }
            CharacterId.BOY -> {
                targetZoom = maxOf(targetZoom, 1.55f)
                targetPanX = -state.boy.x * 0.40f
                targetPanY = 0.08f
            }
            CharacterId.THIRD -> {
                targetZoom = maxOf(targetZoom, 1.55f)
                targetPanX = -state.third.x * 0.40f
                targetPanY = 0.08f
            }
            null -> {}
        }

        val shakeX = if (cam.shakeIntensity > 0f) sin(timeSec * 68f) * cam.shakeIntensity * width * 0.026f else 0f
        val shakeY = if (cam.shakeIntensity > 0f) cos(timeSec * 62f) * cam.shakeIntensity * height * 0.021f else 0f

        canvas.translate(width / 2f + shakeX, height / 2f + shakeY)
        canvas.scale(targetZoom, targetZoom)
        canvas.translate(-width / 2f + targetPanX * width, -height / 2f + targetPanY * height)

        SceneBackgroundRenderer.drawBackground(canvas, width, height, state.builtInScene, customBg, blurredBg, avgCharX, timeSec)

        val chars = listOf(state.girl, state.boy, state.third).sortedBy { it.z }
        chars.forEach { CharacterRenderer.drawCharacter(canvas, it, width, height, timeSec) }

        chars.forEach { character ->
            if (character.visible && character.bubbleText.isNotBlank() && timeMs < character.bubbleEndTimeMs) {
                drawSpeechBubble(canvas, character, width, height, subtitleTypeface)
            }
        }

        state.activeEffects.forEach { effect ->
            val targetChar = when (effect.target) {
                CharacterId.GIRL -> state.girl
                CharacterId.BOY -> state.boy
                CharacterId.THIRD -> state.third
            }
            drawComicEffect(canvas, effect, targetChar, width, height, timeMs)
        }

        canvas.restore()

        val activeTimeMs = if (isRecordingExport) timeMs else state.playbackPositionMs
        val activeCue = state.subtitles.firstOrNull { activeTimeMs in it.startMs..it.endMs }
        if (activeCue != null) {
            drawProSubtitle(canvas, width, height, activeCue, activeTimeMs, state.subtitleSize.scaleFactor, subtitleTypeface)
        }
    }

    private fun drawSpeechBubble(canvas: Canvas, state: CharacterState, w: Float, h: Float, typeface: Typeface?) {
        val z = state.z.coerceIn(0f, 1f)
        val baseUnit = minOf(w * 0.25f, h * 0.24f)
        val s = baseUnit * (0.62f + z * 0.56f)
        val cx = (w * (0.5f + state.x * 0.44f)).coerceIn(w * 0.22f, w * 0.78f)
        val headTopY = h * (0.63f + z * 0.22f) - s * 2.18f

        bubbleText.typeface = typeface ?: Typeface.DEFAULT_BOLD
        bubbleText.textSize = (minOf(w, h) * 0.044f).coerceIn(18f, 44f)
        val maxW = w * 0.56f
        val display = if (bubbleText.measureText(state.bubbleText) > maxW) state.bubbleText.take(24) + "…" else state.bubbleText
        val bw = bubbleText.measureText(display) + bubbleText.textSize * 1.6f
        val bh = bubbleText.textSize * 2.05f

        val rect = RectF(cx - bw / 2f, (headTopY - bh).coerceAtLeast(h * 0.05f), cx + bw / 2f, headTopY.coerceAtLeast(h * 0.05f + bh))
        // Drop shadow
        val shadowRect = RectF(rect.left + 4f, rect.top + 6f, rect.right + 4f, rect.bottom + 6f)
        canvas.drawRoundRect(shadowRect, 28f, 28f, bubbleShadow)

        bubbleStroke.strokeWidth = 5.5f
        canvas.drawRoundRect(rect, 28f, 28f, bubbleFill)
        canvas.drawRoundRect(rect, 28f, 28f, bubbleStroke)

        val tail = Path().apply {
            moveTo(cx - 14f, rect.bottom - 3f)
            lineTo(cx, rect.bottom + 22f)
            lineTo(cx + 14f, rect.bottom - 3f)
            close()
        }
        canvas.drawPath(tail, bubbleFill)
        canvas.drawText(display, rect.centerX(), rect.centerY() + bubbleText.textSize * 0.34f, bubbleText)
    }

    private fun drawComicEffect(canvas: Canvas, effect: ActiveComicEffect, target: CharacterState, w: Float, h: Float, nowMs: Long) {
        val elapsed = (nowMs - effect.startTimeMs).toFloat()
        if (elapsed < 0f || elapsed > effect.durationMs) return
        val progress = elapsed / effect.durationMs.toFloat()

        val z = target.z.coerceIn(0f, 1f)
        val s = minOf(w * 0.25f, h * 0.24f) * (0.62f + z * 0.56f)
        val cx = w * (0.5f + target.x * 0.44f)
        val y = (h * (0.63f + z * 0.22f) - s * 2.15f) - progress * h * 0.14f

        val popScale = if (progress < 0.2f) 0.35f + progress * 5.0f else 1.35f - (progress - 0.2f) * 0.45f
        val alpha = ((1f - progress * progress) * 255).toInt().coerceIn(0, 255)

        // Radial comic starburst behind popup emoji!
        val burstR = minOf(w, h) * 0.088f * popScale
        burstPaint.color = Color.argb((alpha * 0.65f).toInt(), 255, 224, 92)
        val starburst = Path()
        val spikes = 10
        for (i in 0 until spikes * 2) {
            val r = if (i % 2 == 0) burstR else burstR * 0.55f
            val a = (i * PI / spikes).toFloat() + progress * 1.4f
            val px = cx + cos(a) * r
            val py = y - burstR * 0.26f + sin(a) * r
            if (i == 0) starburst.moveTo(px, py) else starburst.lineTo(px, py)
        }
        starburst.close()
        canvas.drawPath(starburst, burstPaint)

        effectPaint.textSize = minOf(w, h) * 0.11f * popScale
        effectPaint.alpha = alpha
        canvas.drawText(effect.type.emoji, cx, y, effectPaint)
        effectPaint.alpha = 255
    }

    private fun drawProSubtitle(
        canvas: Canvas, width: Float, height: Float,
        cue: SubtitleCue, currentTimeMs: Long, scaleFactor: Float, typeface: Typeface?
    ) {
        val words = if (cue.words.isNotEmpty()) cue.words else {
            val tokens = cue.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return
            val per = (cue.endMs - cue.startMs).coerceAtLeast(300L) / tokens.size
            tokens.mapIndexed { i, tok -> com.example.model.SubtitleWord(tok, cue.startMs + i * per, cue.startMs + (i + 1) * per) }
        }

        val fontSize = (minOf(width, height) * 0.068f * scaleFactor).coerceIn(22f, 76f)
        subtitleFill.typeface = typeface ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        subtitleStroke.typeface = subtitleFill.typeface
        subtitleFill.textSize = fontSize
        subtitleStroke.textSize = fontSize
        subtitleStroke.strokeWidth = fontSize * 0.20f

        val maxLineW = width * 0.88f
        val spaceW = subtitleFill.measureText(" ")
        val lines = mutableListOf<List<com.example.model.SubtitleWord>>()
        var currentLine = mutableListOf<com.example.model.SubtitleWord>()
        var lineW = 0f

        for (w in words) {
            val ww = subtitleFill.measureText(w.text)
            if (currentLine.isNotEmpty() && lineW + spaceW + ww > maxLineW) {
                lines.add(currentLine)
                currentLine = mutableListOf(w)
                lineW = ww
            } else {
                lineW += (if (currentLine.isEmpty()) 0f else spaceW) + ww
                currentLine.add(w)
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)

        val lineHeight = fontSize * 1.32f
        val baseY = height * 0.88f - (lines.size - 1) * lineHeight

        lines.forEachIndexed { lineIdx, lineWords ->
            val totalW = lineWords.sumOf { subtitleFill.measureText(it.text).toDouble() }.toFloat() + spaceW * (lineWords.size - 1).coerceAtLeast(0)
            var drawX = (width - totalW) / 2f
            val drawY = baseY + lineIdx * lineHeight

            lineWords.forEach { word ->
                val ww = subtitleFill.measureText(word.text)
                val isActive = currentTimeMs in word.startMs..word.endMs
                canvas.save()
                if (isActive) {
                    val cx = drawX + ww / 2f
                    val cy = drawY - fontSize * 0.30f
                    canvas.scale(1.08f, 1.08f, cx, cy)
                    canvas.drawRoundRect(
                        RectF(drawX - fontSize * 0.16f, drawY - fontSize * 0.92f, drawX + ww + fontSize * 0.16f, drawY + fontSize * 0.24f),
                        fontSize * 0.25f, fontSize * 0.25f, subtitlePill
                    )
                }
                subtitleStroke.setShadowLayer(fontSize * 0.18f, 0f, fontSize * 0.08f, Color.BLACK)
                canvas.drawText(word.text, drawX, drawY, subtitleStroke)
                subtitleStroke.clearShadowLayer()
                subtitleFill.color = if (isActive) Color.rgb(255, 255, 255) else Color.WHITE
                canvas.drawText(word.text, drawX, drawY, subtitleFill)
                canvas.restore()
                drawX += ww + spaceW
            }
        }
    }
}
