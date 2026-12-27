package com.example.renderer

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.CharacterState
import com.example.model.FaceExpression
import com.example.model.StageProp
import com.example.model.ThirdCharacterType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CharacterRenderer {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dashStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val outlineColor = Color.rgb(36, 22, 34)
    private val skinLightTop = Color.rgb(255, 232, 210)
    private val skinLightBot = Color.rgb(248, 206, 182)
    private val skinWarmTop = Color.rgb(255, 222, 194)
    private val skinWarmBot = Color.rgb(240, 194, 162)
    private val blushColor = Color.argb(155, 255, 112, 152)

    // 5 Rich Outfit sets for Girl: (tee, overallMain, overallDark, accent/bow/shoes)
    private data class GirlOutfit(val tee: Int, val overall: Int, val overallDark: Int, val accent: Int)
    private val girlOutfits = listOf(
        GirlOutfit(Color.rgb(255, 120, 174), Color.rgb(74, 128, 206), Color.rgb(46, 86, 152), Color.rgb(255, 86, 148)),
        GirlOutfit(Color.rgb(255, 226, 98), Color.rgb(126, 88, 196), Color.rgb(86, 54, 148), Color.rgb(255, 142, 54)),
        GirlOutfit(Color.rgb(104, 226, 188), Color.rgb(54, 116, 158), Color.rgb(34, 78, 112), Color.rgb(42, 196, 148)),
        GirlOutfit(Color.rgb(255, 152, 116), Color.rgb(192, 62, 110), Color.rgb(138, 36, 76), Color.rgb(255, 98, 134)),
        GirlOutfit(Color.rgb(248, 248, 255), Color.rgb(228, 68, 112), Color.rgb(168, 42, 78), Color.rgb(255, 124, 178))
    )

    // 5 Rich Outfit sets for Boy: (poloMain, poloDark, stripe1, stripe2, shorts)
    private data class BoyOutfit(val main: Int, val mainDark: Int, val stripe1: Int, val stripe2: Int, val shorts: Int)
    private val boyOutfits = listOf(
        BoyOutfit(Color.rgb(232, 58, 74), Color.rgb(176, 34, 48), Color.WHITE, Color.rgb(32, 62, 134), Color.rgb(30, 52, 108)),
        BoyOutfit(Color.rgb(42, 154, 238), Color.rgb(22, 104, 176), Color.rgb(255, 228, 92), Color.rgb(32, 56, 96), Color.rgb(40, 62, 92)),
        BoyOutfit(Color.rgb(42, 182, 118), Color.rgb(24, 126, 78), Color.rgb(246, 252, 248), Color.rgb(255, 210, 74), Color.rgb(34, 76, 62)),
        BoyOutfit(Color.rgb(250, 136, 44), Color.rgb(196, 92, 20), Color.rgb(255, 246, 224), Color.rgb(38, 54, 96), Color.rgb(46, 54, 78)),
        BoyOutfit(Color.rgb(142, 84, 232), Color.rgb(98, 52, 178), Color.rgb(255, 206, 242), Color.rgb(44, 34, 88), Color.rgb(54, 38, 92))
    )

    fun drawCharacter(
        canvas: Canvas,
        state: CharacterState,
        stageWidth: Float,
        stageHeight: Float,
        timeSec: Float
    ) {
        if (!state.visible && state.exitProgress >= 0.99f) return
        if (state.id == CharacterId.THIRD && state.thirdType == ThirdCharacterType.NONE) return

        val actions = state.combinedActions
        val isWalking = actions.contains(CharacterAction.WALK_LEFT) ||
            actions.contains(CharacterAction.WALK_RIGHT) ||
            actions.contains(CharacterAction.MOVE_NEAR) ||
            actions.contains(CharacterAction.MOVE_FAR)
        val isDancing = actions.contains(CharacterAction.DANCE)
        val isTalking = actions.contains(CharacterAction.TALK)

        val zClamped = state.z.coerceIn(0f, 1f)
        val depthScale = 0.62f + zClamped * 0.56f
        val baseUnit = minOf(stageWidth * 0.25f, stageHeight * 0.24f)
        val charScale = baseUnit * depthScale * if (
            state.id == CharacterId.THIRD &&
            (state.thirdType == ThirdCharacterType.CAT || state.thirdType == ThirdCharacterType.DOG)
        ) 0.78f else 1f

        val exitShift = if (state.id == CharacterId.GIRL) -state.exitProgress * 0.88f else state.exitProgress * 0.88f
        val anchorX = stageWidth * (0.5f + (state.x + exitShift) * 0.44f)
        val groundY = stageHeight * (0.63f + zClamped * 0.22f)

        // Dynamic bounce + squash-and-stretch physics!
        val walkCycle = sin(timeSec * 12.5f)
        val danceCycle = sin(timeSec * 10.8f)
        val walkBounce = if (isWalking) abs(walkCycle) * charScale * 0.12f else 0f
        val danceBounce = if (isDancing) abs(danceCycle) * charScale * 0.24f else 0f
        val idleBreath = sin(timeSec * 2.5f + if (state.id == CharacterId.BOY) 1.2f else 0f) * charScale * 0.020f
        val totalBounce = walkBounce + danceBounce + idleBreath

        val squashX = when {
            isDancing -> 1f + (0.055f - abs(danceCycle) * 0.095f)
            isWalking -> 1f + (0.028f - abs(walkCycle) * 0.050f)
            else -> 1f + sin(timeSec * 2.5f) * 0.012f
        }
        val squashY = 2f - squashX

        val swayDeg = when {
            isDancing -> danceCycle * 9.5f
            isWalking -> walkCycle * 3.8f
            else -> sin(timeSec * 1.7f) * 1.1f
        }

        // 1. Multi-layered soft contact shadow (scales realistically with jump height and depth)
        val shadowScale = (1f - totalBounce / (charScale * 0.85f)).coerceIn(0.55f, 1.0f)
        val shadowAlpha = (108 * (0.58f + zClamped * 0.42f) * shadowScale).toInt()
        fill.shader = RadialGradient(
            anchorX, groundY + charScale * 0.02f, charScale * 0.62f * shadowScale,
            intArrayOf(Color.argb(shadowAlpha, 10, 12, 24), Color.TRANSPARENT),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.scale(1f, 0.28f, anchorX, groundY + charScale * 0.02f)
        canvas.drawCircle(anchorX, groundY + charScale * 0.02f, charScale * 0.62f * shadowScale, fill)
        canvas.restore()
        fill.shader = null

        canvas.save()
        canvas.translate(anchorX, groundY - totalBounce)
        canvas.rotate(swayDeg)
        canvas.scale(squashX, squashY)

        val faceTurn = if (actions.contains(CharacterAction.MOVE_NEAR) || actions.contains(CharacterAction.MOVE_FAR)) 0 else state.facingDir
        val lineW = (charScale * 0.044f).coerceAtLeast(2.2f)
        stroke.color = outlineColor
        stroke.strokeWidth = lineW

        var leftLegDeg = 0f
        var rightLegDeg = 0f
        if (isWalking) {
            leftLegDeg = walkCycle * 30f
            rightLegDeg = -walkCycle * 30f
        }
        if (actions.contains(CharacterAction.KICK_LEFT)) leftLegDeg = -64f + sin(timeSec * 19f) * 18f
        if (actions.contains(CharacterAction.KICK_RIGHT)) rightLegDeg = 64f - sin(timeSec * 19f) * 18f
        if (isDancing) {
            leftLegDeg = danceCycle * 24f
            rightLegDeg = -danceCycle * 24f
        }

        // Strict arm-in-front angles so hands NEVER clip behind the head/hair
        var leftArmDeg = 12f + if (isWalking) walkCycle * 28f else sin(timeSec * 2.4f) * 4.5f
        var rightArmDeg = -12f + if (isWalking) -walkCycle * 28f else -sin(timeSec * 2.4f) * 4.5f
        val waveLeft = actions.contains(CharacterAction.WAVE_LEFT) || actions.contains(CharacterAction.WAVE_BOTH)
        val waveRight = actions.contains(CharacterAction.WAVE_RIGHT) || actions.contains(CharacterAction.WAVE_BOTH)
        if (waveLeft) leftArmDeg = -126f + sin(timeSec * 16.5f) * 20f
        if (waveRight) rightArmDeg = 126f - sin(timeSec * 16.5f) * 20f
        if (isDancing) {
            leftArmDeg = -134f + danceCycle * 24f
            rightArmDeg = 134f - danceCycle * 24f
        }

        val hairSway = (if (isWalking) walkCycle else sin(timeSec * 2.0f) * 0.25f) * charScale * 0.055f

        when (state.id) {
            CharacterId.GIRL -> drawGirlBody(canvas, state, charScale, lineW, faceTurn, hairSway, leftLegDeg, rightLegDeg, leftArmDeg, rightArmDeg, isTalking, timeSec)
            CharacterId.BOY -> drawBoyBody(canvas, state, charScale, lineW, faceTurn, hairSway, leftLegDeg, rightLegDeg, leftArmDeg, rightArmDeg, isTalking, timeSec)
            CharacterId.THIRD -> drawThirdBody(canvas, state, charScale, lineW, faceTurn, leftLegDeg, rightLegDeg, leftArmDeg, rightArmDeg, isTalking, timeSec)
        }

        if (isDancing) drawDanceSparkles(canvas, charScale, timeSec)
        if (state.expression == FaceExpression.SLEEPY) drawSleepyZzz(canvas, charScale, timeSec)

        canvas.restore()
    }

    private fun drawGirlBody(
        canvas: Canvas,
        state: CharacterState,
        s: Float,
        lineW: Float,
        faceTurn: Int,
        hairSway: Float,
        leftLegDeg: Float,
        rightLegDeg: Float,
        leftArmDeg: Float,
        rightArmDeg: Float,
        isTalking: Boolean,
        t: Float
    ) {
        val outfit = girlOutfits[state.outfitIndex % girlOutfits.size]
        val headY = -s * 1.38f
        val headR = s * 0.56f
        val torsoTop = -s * 0.90f
        val torsoBot = -s * 0.34f
        val torsoHalfW = s * 0.34f

        if (state.hasBag) drawSchoolBag(canvas, torsoTop, torsoBot, torsoHalfW, Color.rgb(255, 102, 166), s)

        // 1. Rich multi-wave back hair with secondary sway motion
        fill.shader = LinearGradient(
            0f, headY - headR, 0f, torsoBot + s * 0.14f,
            Color.rgb(122, 68, 42), Color.rgb(72, 38, 22), Shader.TileMode.CLAMP
        )
        val backHair = Path().apply {
            moveTo(-headR * 1.04f, headY - headR * 0.18f)
            cubicTo(-headR * 1.42f + hairSway, headY + headR * 0.45f, -headR * 1.18f - hairSway * 0.5f, torsoBot + s * 0.02f, -headR * 0.86f + hairSway, torsoBot + s * 0.14f)
            quadTo(-headR * 0.42f, torsoBot + s * 0.24f, 0f, torsoBot + s * 0.10f)
            quadTo(headR * 0.42f, torsoBot + s * 0.24f, headR * 0.86f + hairSway, torsoBot + s * 0.14f)
            cubicTo(headR * 1.18f - hairSway * 0.5f, torsoBot + s * 0.02f, headR * 1.42f + hairSway, headY + headR * 0.45f, headR * 1.04f, headY - headR * 0.18f)
            close()
        }
        canvas.drawPath(backHair, fill)
        fill.shader = null
        stroke.strokeWidth = lineW
        canvas.drawPath(backHair, stroke)

        // Hair curl highlight lines
        dashStroke.color = Color.argb(65, 228, 168, 126)
        dashStroke.strokeWidth = lineW * 0.85f
        canvas.drawArc(RectF(-headR * 1.24f, headY + headR * 0.15f, -headR * 0.70f, headY + headR * 1.05f), 110f, 110f, false, dashStroke)
        canvas.drawArc(RectF(headR * 0.70f, headY + headR * 0.15f, headR * 1.24f, headY + headR * 1.05f), -40f, 110f, false, dashStroke)

        // 2. Articulated legs with rolled denim cuffs & detailed pink sneakers
        drawArticulatedLeg(canvas, -s * 0.17f, torsoBot - s * 0.05f, s * 0.36f, leftLegDeg, outfit.overall, Color.rgb(198, 222, 248), outfit.accent, true, s)
        drawArticulatedLeg(canvas, s * 0.17f, torsoBot - s * 0.05f, s * 0.36f, rightLegDeg, outfit.overall, Color.rgb(198, 222, 248), outfit.accent, true, s)

        // 3. Torso: soft shaded pink tee + detailed denim overalls
        val torsoRect = RectF(-torsoHalfW, torsoTop, torsoHalfW, torsoBot)
        fill.shader = LinearGradient(0f, torsoTop, 0f, torsoBot, outfit.tee, adjustBrightness(outfit.tee, 0.86f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(torsoRect, s * 0.14f, s * 0.14f, fill)
        fill.shader = null
        canvas.drawRoundRect(torsoRect, s * 0.14f, s * 0.14f, stroke)

        // Overall bib & pants with denim shading gradient
        fill.shader = LinearGradient(0f, torsoTop + s * 0.12f, 0f, torsoBot, outfit.overall, outfit.overallDark, Shader.TileMode.CLAMP)
        val bibRect = RectF(-torsoHalfW * 0.72f, torsoTop + s * 0.14f, torsoHalfW * 0.72f, torsoBot)
        canvas.drawRoundRect(bibRect, s * 0.08f, s * 0.08f, fill)
        canvas.drawRoundRect(bibRect, s * 0.08f, s * 0.08f, stroke)
        val bottomRect = RectF(-torsoHalfW * 1.03f, torsoTop + s * 0.33f, torsoHalfW * 1.03f, torsoBot + s * 0.02f)
        canvas.drawRoundRect(bottomRect, s * 0.10f, s * 0.10f, fill)
        canvas.drawRoundRect(bottomRect, s * 0.10f, s * 0.10f, stroke)
        // Overall straps
        canvas.drawRect(-torsoHalfW * 0.64f, torsoTop, -torsoHalfW * 0.42f, torsoTop + s * 0.21f, fill)
        canvas.drawRect(torsoHalfW * 0.42f, torsoTop, torsoHalfW * 0.64f, torsoTop + s * 0.21f, fill)
        fill.shader = null
        // Stitch lines
        dashStroke.color = Color.argb(145, 255, 224, 152)
        dashStroke.strokeWidth = (s * 0.015f).coerceAtLeast(1.2f)
        canvas.drawLine(-torsoHalfW * 0.62f, torsoTop + s * 0.37f, torsoHalfW * 0.62f, torsoTop + s * 0.37f, dashStroke)
        // Brass buttons with shiny glint
        drawBrassButton(canvas, -torsoHalfW * 0.53f, torsoTop + s * 0.18f, s * 0.048f)
        drawBrassButton(canvas, torsoHalfW * 0.53f, torsoTop + s * 0.18f, s * 0.048f)
        // Chest pocket + tiny heart patch
        val pocket = RectF(-s * 0.13f, torsoTop + s * 0.22f, s * 0.13f, torsoTop + s * 0.38f)
        stroke.strokeWidth = lineW * 0.55f
        canvas.drawRoundRect(pocket, 6f, 6f, stroke)
        drawHeart(canvas, 0f, pocket.centerY() + s * 0.01f, s * 0.045f, outfit.accent)
        stroke.strokeWidth = lineW

        // 4. Head & Expressive Face
        drawHeadAndFace(canvas, state, headY, headR, faceTurn, isTalking, isGirl = true, t = t, s = s)

        // 5. Front wavy bangs with glossy crown arc
        fill.shader = LinearGradient(0f, headY - headR * 1.1f, 0f, headY - headR * 0.2f, Color.rgb(142, 82, 52), Color.rgb(92, 50, 32), Shader.TileMode.CLAMP)
        val bangs = Path().apply {
            moveTo(-headR * 1.03f, headY - headR * 0.04f)
            cubicTo(-headR * 1.08f, headY - headR * 1.14f, headR * 1.08f, headY - headR * 1.14f, headR * 1.03f, headY - headR * 0.04f)
            quadTo(headR * 0.64f, headY - headR * 0.58f, headR * 0.26f, headY - headR * 0.28f)
            quadTo(0f, headY - headR * 0.64f, -headR * 0.28f, headY - headR * 0.26f)
            quadTo(-headR * 0.66f, headY - headR * 0.58f, -headR * 1.03f, headY - headR * 0.04f)
            close()
        }
        canvas.drawPath(bangs, fill)
        fill.shader = null
        canvas.drawPath(bangs, stroke)
        // Crown halo shine
        fill.color = Color.argb(95, 255, 214, 178)
        canvas.drawOval(RectF(-headR * 0.58f, headY - headR * 0.84f, -headR * 0.04f, headY - headR * 0.66f), fill)
        canvas.drawOval(RectF(headR * 0.08f, headY - headR * 0.84f, headR * 0.44f, headY - headR * 0.69f), fill)

        // Satin Pink Hair Bow
        drawHairBow(canvas, -headR * 0.42f, headY - headR * 0.86f, s * 0.24f, outfit.accent, lineW)

        if (state.hasSunglasses) drawSunglasses(canvas, headY, headR, faceTurn, s)
        if (state.hasHat) drawCap(canvas, headY - headR * 0.72f, headR, outfit.accent, s)

        // 6. Arms ALWAYS rendered LAST in front of hair/head!
        val shoulderY = torsoTop + s * 0.13f
        drawArticulatedArm(canvas, -torsoHalfW * 0.96f, shoulderY, leftArmDeg, outfit.tee, skinLightTop, StageProp.NONE, t, s)
        drawArticulatedArm(canvas, torsoHalfW * 0.96f, shoulderY, rightArmDeg, outfit.tee, skinLightTop, state.prop, t, s)
    }

    private fun drawBoyBody(
        canvas: Canvas,
        state: CharacterState,
        s: Float,
        lineW: Float,
        faceTurn: Int,
        hairSway: Float,
        leftLegDeg: Float,
        rightLegDeg: Float,
        leftArmDeg: Float,
        rightArmDeg: Float,
        isTalking: Boolean,
        t: Float
    ) {
        val outfit = boyOutfits[state.outfitIndex % boyOutfits.size]
        val headY = -s * 1.38f
        val headR = s * 0.55f
        val torsoTop = -s * 0.90f
        val torsoBot = -s * 0.34f
        val torsoHalfW = s * 0.35f

        if (state.hasBag) drawSchoolBag(canvas, torsoTop, torsoBot, torsoHalfW, Color.rgb(48, 136, 232), s)

        // Legs: navy shorts cuffs + double-striped socks + black velcro sneakers
        drawArticulatedLeg(canvas, -s * 0.18f, torsoBot - s * 0.05f, s * 0.36f, leftLegDeg, outfit.shorts, Color.WHITE, Color.rgb(30, 32, 42), false, s)
        drawArticulatedLeg(canvas, s * 0.18f, torsoBot - s * 0.05f, s * 0.36f, rightLegDeg, outfit.shorts, Color.WHITE, Color.rgb(30, 32, 42), false, s)

        // Torso: red-white-blue striped polo + navy shorts with shading
        val torsoRect = RectF(-torsoHalfW, torsoTop, torsoHalfW, torsoBot)
        fill.shader = LinearGradient(0f, torsoTop, 0f, torsoBot, outfit.main, outfit.mainDark, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(torsoRect, s * 0.14f, s * 0.14f, fill)
        fill.shader = null

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(torsoRect, s * 0.14f, s * 0.14f, Path.Direction.CW) })
        fill.color = outfit.stripe1
        canvas.drawRect(-torsoHalfW, torsoTop + s * 0.15f, torsoHalfW, torsoTop + s * 0.24f, fill)
        fill.color = outfit.stripe2
        canvas.drawRect(-torsoHalfW, torsoTop + s * 0.24f, torsoHalfW, torsoTop + s * 0.33f, fill)
        fill.shader = LinearGradient(0f, torsoTop + s * 0.38f, 0f, torsoBot, outfit.shorts, adjustBrightness(outfit.shorts, 0.78f), Shader.TileMode.CLAMP)
        canvas.drawRect(-torsoHalfW, torsoTop + s * 0.38f, torsoHalfW, torsoBot + s * 0.04f, fill)
        fill.shader = null
        canvas.restore()

        stroke.strokeWidth = lineW
        canvas.drawRoundRect(torsoRect, s * 0.14f, s * 0.14f, stroke)

        // Crisp navy collar + placket buttons
        fill.color = Color.rgb(24, 42, 92)
        val leftCollar = Path().apply {
            moveTo(-s * 0.21f, torsoTop)
            lineTo(-s * 0.02f, torsoTop + s * 0.13f)
            lineTo(-s * 0.12f, torsoTop - s * 0.02f)
            close()
        }
        val rightCollar = Path().apply {
            moveTo(s * 0.21f, torsoTop)
            lineTo(s * 0.02f, torsoTop + s * 0.13f)
            lineTo(s * 0.12f, torsoTop - s * 0.02f)
            close()
        }
        canvas.drawPath(leftCollar, fill); canvas.drawPath(leftCollar, stroke)
        canvas.drawPath(rightCollar, fill); canvas.drawPath(rightCollar, stroke)
        fill.color = Color.WHITE
        canvas.drawCircle(0f, torsoTop + s * 0.12f, s * 0.024f, fill)
        canvas.drawCircle(0f, torsoTop + s * 0.20f, s * 0.024f, fill)

        // Golden shield crest badge
        fill.color = Color.rgb(255, 212, 68)
        val badge = Path().apply {
            moveTo(s * 0.12f, torsoTop + s * 0.13f)
            lineTo(s * 0.24f, torsoTop + s * 0.13f)
            lineTo(s * 0.24f, torsoTop + s * 0.21f)
            lineTo(s * 0.18f, torsoTop + s * 0.27f)
            lineTo(s * 0.12f, torsoTop + s * 0.21f)
            close()
        }
        canvas.drawPath(badge, fill)
        stroke.strokeWidth = lineW * 0.55f
        canvas.drawPath(badge, stroke)
        stroke.strokeWidth = lineW

        // Head & Expressive Face
        drawHeadAndFace(canvas, state, headY, headR, faceTurn, isTalking, isGirl = false, t = t, s = s)

        // Thick messy black hair with layered sheen & forward-leaning fringe
        fill.shader = LinearGradient(0f, headY - headR * 1.15f, 0f, headY - headR * 0.1f, Color.rgb(48, 52, 72), Color.rgb(20, 20, 28), Shader.TileMode.CLAMP)
        val boyHair = Path().apply {
            moveTo(-headR * 1.04f, headY - headR * 0.02f)
            lineTo(-headR * 1.14f + hairSway * 0.5f, headY - headR * 0.58f)
            lineTo(-headR * 0.80f, headY - headR * 0.92f)
            lineTo(-headR * 0.44f, headY - headR * 1.14f)
            lineTo(-headR * 0.08f, headY - headR * 1.00f)
            lineTo(headR * 0.28f, headY - headR * 1.18f)
            lineTo(headR * 0.68f, headY - headR * 0.96f)
            lineTo(headR * 1.10f + hairSway * 0.5f, headY - headR * 0.62f)
            lineTo(headR * 1.03f, headY - headR * 0.02f)
            // Forward leaning fringe
            lineTo(headR * 0.66f, headY - headR * 0.40f)
            lineTo(headR * 0.30f + hairSway * 0.3f, headY - headR * 0.16f)
            lineTo(0f, headY - headR * 0.44f)
            lineTo(-headR * 0.28f + hairSway * 0.3f, headY - headR * 0.13f)
            lineTo(-headR * 0.66f, headY - headR * 0.42f)
            close()
        }
        canvas.drawPath(boyHair, fill)
        fill.shader = null
        canvas.drawPath(boyHair, stroke)
        // Specular indigo-white hair glint
        fill.color = Color.argb(85, 148, 174, 224)
        canvas.drawOval(RectF(-headR * 0.44f, headY - headR * 0.88f, headR * 0.14f, headY - headR * 0.72f), fill)

        if (state.hasSunglasses) drawSunglasses(canvas, headY, headR, faceTurn, s)
        if (state.hasHat) drawCap(canvas, headY - headR * 0.74f, headR, outfit.main, s)

        // Arms ALWAYS rendered LAST in front of hair/head!
        val shoulderY = torsoTop + s * 0.13f
        drawArticulatedArm(canvas, -torsoHalfW * 0.96f, shoulderY, leftArmDeg, outfit.main, skinWarmTop, StageProp.NONE, t, s)
        drawArticulatedArm(canvas, torsoHalfW * 0.96f, shoulderY, rightArmDeg, outfit.main, skinWarmTop, state.prop, t, s)
    }

    private fun drawThirdBody(
        canvas: Canvas,
        state: CharacterState,
        s: Float,
        lineW: Float,
        faceTurn: Int,
        leftLegDeg: Float,
        rightLegDeg: Float,
        leftArmDeg: Float,
        rightArmDeg: Float,
        isTalking: Boolean,
        t: Float
    ) {
        val type = state.thirdType
        val headY = -s * 1.28f
        val headR = s * 0.52f
        val torsoTop = -s * 0.86f
        val torsoBot = -s * 0.34f
        val torsoHalfW = s * 0.32f

        val (bodyColor, secondaryColor, earColor) = when (type) {
            ThirdCharacterType.CAT -> Triple(Color.rgb(255, 172, 78), Color.rgb(255, 236, 204), Color.rgb(236, 126, 40))
            ThirdCharacterType.DOG -> Triple(Color.rgb(220, 168, 98), Color.rgb(254, 240, 218), Color.rgb(148, 92, 46))
            ThirdCharacterType.GRANDPA -> Triple(Color.rgb(244, 236, 216), Color.rgb(162, 132, 86), Color.rgb(232, 234, 242))
            ThirdCharacterType.TEACHER -> Triple(Color.rgb(38, 148, 154), Color.rgb(228, 68, 92), Color.rgb(66, 54, 46))
            ThirdCharacterType.NONE -> return
        }

        if (type == ThirdCharacterType.CAT || type == ThirdCharacterType.DOG) {
            val wag = sin(t * 9.5f) * 22f
            canvas.save()
            canvas.translate(torsoHalfW * 0.78f, torsoBot - s * 0.08f)
            canvas.rotate(wag)
            stroke.color = earColor
            stroke.strokeWidth = s * 0.14f
            val tailPath = Path().apply {
                moveTo(0f, 0f)
                quadTo(s * 0.28f, -s * 0.18f, s * 0.42f, -s * 0.40f)
            }
            canvas.drawPath(tailPath, stroke)
            stroke.color = outlineColor
            stroke.strokeWidth = lineW
            canvas.restore()
        }

        drawArticulatedLeg(canvas, -s * 0.16f, torsoBot - s * 0.04f, s * 0.34f, leftLegDeg, bodyColor, secondaryColor, earColor, false, s)
        drawArticulatedLeg(canvas, s * 0.16f, torsoBot - s * 0.04f, s * 0.34f, rightLegDeg, bodyColor, secondaryColor, earColor, false, s)

        val torsoRect = RectF(-torsoHalfW, torsoTop, torsoHalfW, torsoBot)
        fill.shader = LinearGradient(0f, torsoTop, 0f, torsoBot, bodyColor, adjustBrightness(bodyColor, 0.85f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(torsoRect, s * 0.16f, s * 0.16f, fill)
        fill.shader = null
        canvas.drawRoundRect(torsoRect, s * 0.16f, s * 0.16f, stroke)

        when (type) {
            ThirdCharacterType.CAT, ThirdCharacterType.DOG -> {
                fill.color = secondaryColor
                canvas.drawOval(RectF(-torsoHalfW * 0.58f, torsoTop + s * 0.10f, torsoHalfW * 0.58f, torsoBot - s * 0.06f), fill)
                if (type == ThirdCharacterType.DOG) {
                    fill.color = Color.rgb(232, 62, 72)
                    canvas.drawRect(-torsoHalfW * 0.72f, torsoTop, torsoHalfW * 0.72f, torsoTop + s * 0.09f, fill)
                    drawBrassButton(canvas, 0f, torsoTop + s * 0.13f, s * 0.062f)
                }
            }
            ThirdCharacterType.GRANDPA -> {
                fill.color = secondaryColor
                canvas.drawRect(-torsoHalfW * 0.86f, torsoTop + s * 0.14f, -torsoHalfW * 0.10f, torsoBot, fill)
                canvas.drawRect(torsoHalfW * 0.10f, torsoTop + s * 0.14f, torsoHalfW * 0.86f, torsoBot, fill)
            }
            ThirdCharacterType.TEACHER -> {
                fill.color = Color.WHITE
                canvas.drawRect(-s * 0.09f, torsoTop, s * 0.09f, torsoBot * 0.9f, fill)
                fill.color = secondaryColor
                val tie = Path().apply {
                    moveTo(0f, torsoTop + s * 0.04f)
                    lineTo(s * 0.065f, torsoTop + s * 0.28f)
                    lineTo(0f, torsoTop + s * 0.40f)
                    lineTo(-s * 0.065f, torsoTop + s * 0.28f)
                    close()
                }
                canvas.drawPath(tie, fill)
            }
            ThirdCharacterType.NONE -> {}
        }

        if (type == ThirdCharacterType.CAT) {
            fill.color = bodyColor
            val leftEar = Path().apply {
                moveTo(-headR * 0.76f, headY - headR * 0.34f)
                lineTo(-headR * 0.88f, headY - headR * 1.18f)
                lineTo(-headR * 0.20f, headY - headR * 0.82f)
                close()
            }
            val rightEar = Path().apply {
                moveTo(headR * 0.76f, headY - headR * 0.34f)
                lineTo(headR * 0.88f, headY - headR * 1.18f)
                lineTo(headR * 0.20f, headY - headR * 0.82f)
                close()
            }
            canvas.drawPath(leftEar, fill); canvas.drawPath(leftEar, stroke)
            canvas.drawPath(rightEar, fill); canvas.drawPath(rightEar, stroke)
            fill.color = Color.rgb(255, 168, 188)
            canvas.drawCircle(-headR * 0.60f, headY - headR * 0.78f, headR * 0.14f, fill)
            canvas.drawCircle(headR * 0.60f, headY - headR * 0.78f, headR * 0.14f, fill)
        } else if (type == ThirdCharacterType.DOG) {
            fill.color = earColor
            canvas.drawOval(RectF(-headR * 1.28f, headY - headR * 0.56f, -headR * 0.70f, headY + headR * 0.38f), fill)
            canvas.drawOval(RectF(headR * 0.70f, headY - headR * 0.56f, headR * 1.28f, headY + headR * 0.38f), fill)
        }

        drawHeadAndFace(
            canvas, state, headY, headR, faceTurn, isTalking, isGirl = false, t = t, s = s,
            skinOverride = if (type == ThirdCharacterType.CAT || type == ThirdCharacterType.DOG) bodyColor else null
        )

        when (type) {
            ThirdCharacterType.CAT -> {
                fill.color = earColor
                canvas.drawRect(-headR * 0.08f, headY - headR * 0.90f, headR * 0.08f, headY - headR * 0.64f, fill)
                stroke.strokeWidth = lineW * 0.55f
                canvas.drawLine(-headR * 0.5f, headY + headR * 0.16f, -headR * 1.08f, headY + headR * 0.06f, stroke)
                canvas.drawLine(-headR * 0.5f, headY + headR * 0.26f, -headR * 1.04f, headY + headR * 0.30f, stroke)
                canvas.drawLine(headR * 0.5f, headY + headR * 0.16f, headR * 1.08f, headY + headR * 0.06f, stroke)
                canvas.drawLine(headR * 0.5f, headY + headR * 0.26f, headR * 1.04f, headY + headR * 0.30f, stroke)
                stroke.strokeWidth = lineW
            }
            ThirdCharacterType.GRANDPA -> {
                fill.color = earColor
                canvas.drawCircle(-headR * 0.85f, headY - headR * 0.28f, headR * 0.30f, fill)
                canvas.drawCircle(headR * 0.85f, headY - headR * 0.28f, headR * 0.30f, fill)
                canvas.drawOval(RectF(-headR * 0.38f, headY + headR * 0.12f, headR * 0.38f, headY + headR * 0.32f), fill)
                stroke.color = Color.rgb(212, 168, 62)
                stroke.strokeWidth = lineW * 0.7f
                canvas.drawCircle(-headR * 0.34f, headY - headR * 0.06f, headR * 0.24f, stroke)
                canvas.drawCircle(headR * 0.34f, headY - headR * 0.06f, headR * 0.24f, stroke)
                canvas.drawLine(-headR * 0.10f, headY - headR * 0.06f, headR * 0.10f, headY - headR * 0.06f, stroke)
                stroke.color = outlineColor
                stroke.strokeWidth = lineW
            }
            ThirdCharacterType.TEACHER -> {
                fill.color = earColor
                canvas.drawArc(RectF(-headR * 0.98f, headY - headR * 1.02f, headR * 0.98f, headY - headR * 0.12f), 180f, 180f, true, fill)
                stroke.color = Color.rgb(36, 40, 56)
                stroke.strokeWidth = lineW * 0.7f
                canvas.drawRoundRect(RectF(-headR * 0.56f, headY - headR * 0.26f, -headR * 0.12f, headY + headR * 0.06f), 6f, 6f, stroke)
                canvas.drawRoundRect(RectF(headR * 0.12f, headY - headR * 0.26f, headR * 0.56f, headY + headR * 0.06f), 6f, 6f, stroke)
                stroke.color = outlineColor
                stroke.strokeWidth = lineW
            }
            else -> {}
        }

        val shoulderY = torsoTop + s * 0.13f
        val skinCol = if (type == ThirdCharacterType.CAT || type == ThirdCharacterType.DOG) bodyColor else skinLightTop
        drawArticulatedArm(canvas, -torsoHalfW * 0.96f, shoulderY, leftArmDeg, bodyColor, skinCol, StageProp.NONE, t, s)
        drawArticulatedArm(canvas, torsoHalfW * 0.96f, shoulderY, rightArmDeg, bodyColor, skinCol, state.prop, t, s,
            drawCane = type == ThirdCharacterType.GRANDPA && state.prop == StageProp.NONE,
            drawPointer = type == ThirdCharacterType.TEACHER && state.prop == StageProp.NONE
        )
    }

    private fun drawHeadAndFace(
        canvas: Canvas,
        state: CharacterState,
        headY: Float,
        headR: Float,
        faceTurn: Int,
        isTalking: Boolean,
        isGirl: Boolean,
        t: Float,
        s: Float,
        skinOverride: Int? = null
    ) {
        val faceXOffset = faceTurn * headR * 0.14f
        val headRect = RectF(-headR * 1.04f, headY - headR * 0.96f, headR * 1.04f, headY + headR * 0.88f)
        val topCol = skinOverride ?: if (isGirl) skinLightTop else skinWarmTop
        val botCol = if (skinOverride != null) adjustBrightness(skinOverride, 0.92f) else if (isGirl) skinLightBot else skinWarmBot
        fill.shader = LinearGradient(0f, headRect.top, 0f, headRect.bottom, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawOval(headRect, fill)
        fill.shader = null
        canvas.drawOval(headRect, stroke)

        // Ears
        val earY = headY + headR * 0.06f
        fill.color = botCol
        canvas.drawCircle(-headR * 1.02f, earY, headR * 0.18f, fill); canvas.drawCircle(-headR * 1.02f, earY, headR * 0.18f, stroke)
        canvas.drawCircle(headR * 1.02f, earY, headR * 0.18f, fill); canvas.drawCircle(headR * 1.02f, earY, headR * 0.18f, stroke)

        // Soft glowing rosy cheeks
        fill.color = if (state.expression == FaceExpression.LOVE) Color.argb(215, 255, 76, 128) else blushColor
        canvas.drawOval(RectF(-headR * 0.72f + faceXOffset, headY + headR * 0.12f, -headR * 0.34f + faceXOffset, headY + headR * 0.34f), fill)
        canvas.drawOval(RectF(headR * 0.34f + faceXOffset, headY + headR * 0.12f, headR * 0.72f + faceXOffset, headY + headR * 0.34f), fill)

        val eyeY = headY - headR * 0.04f
        val leftEyeX = -headR * 0.34f + faceXOffset
        val rightEyeX = headR * 0.34f + faceXOffset
        val eyeR = headR * 0.22f
        val expr = state.expression

        when {
            state.isBlinking || expr == FaceExpression.SLEEPY -> {
                stroke.strokeWidth = s * 0.046f
                canvas.drawArc(RectF(leftEyeX - eyeR, eyeY - eyeR * 0.3f, leftEyeX + eyeR, eyeY + eyeR * 0.5f), 0f, 180f, false, stroke)
                canvas.drawArc(RectF(rightEyeX - eyeR, eyeY - eyeR * 0.3f, rightEyeX + eyeR, eyeY + eyeR * 0.5f), 0f, 180f, false, stroke)
            }
            expr == FaceExpression.LOVE -> {
                drawHeart(canvas, leftEyeX, eyeY, eyeR * 1.18f, Color.rgb(255, 48, 108))
                drawHeart(canvas, rightEyeX, eyeY, eyeR * 1.18f, Color.rgb(255, 48, 108))
            }
            expr == FaceExpression.WINK -> {
                drawChibiEye(canvas, leftEyeX, eyeY, eyeR, isGirl, widened = false)
                stroke.strokeWidth = s * 0.050f
                canvas.drawArc(RectF(rightEyeX - eyeR, eyeY - eyeR * 0.3f, rightEyeX + eyeR, eyeY + eyeR * 0.5f), 190f, 160f, false, stroke)
            }
            expr == FaceExpression.CRY -> {
                stroke.strokeWidth = s * 0.05f
                canvas.drawArc(RectF(leftEyeX - eyeR, eyeY - eyeR * 0.2f, leftEyeX + eyeR, eyeY + eyeR * 0.6f), 190f, 160f, false, stroke)
                canvas.drawArc(RectF(rightEyeX - eyeR, eyeY - eyeR * 0.2f, rightEyeX + eyeR, eyeY + eyeR * 0.6f), 190f, 160f, false, stroke)
                fill.color = Color.rgb(88, 202, 255)
                val streamLen = headR * (0.50f + sin(t * 14f) * 0.09f)
                canvas.drawRoundRect(RectF(leftEyeX - eyeR * 0.44f, eyeY + eyeR * 0.2f, leftEyeX + eyeR * 0.44f, eyeY + streamLen), 12f, 12f, fill)
                canvas.drawRoundRect(RectF(rightEyeX - eyeR * 0.44f, eyeY + eyeR * 0.2f, rightEyeX + eyeR * 0.44f, eyeY + streamLen), 12f, 12f, fill)
            }
            else -> {
                val widened = expr == FaceExpression.SURPRISED
                drawChibiEye(canvas, leftEyeX, eyeY, eyeR, isGirl, widened)
                drawChibiEye(canvas, rightEyeX, eyeY, eyeR, isGirl, widened)
                if (expr == FaceExpression.SAD) {
                    fill.color = Color.rgb(104, 208, 255)
                    canvas.drawCircle(leftEyeX - eyeR * 0.5f, eyeY + eyeR * 0.95f + sin(t * 6f) * 4f, eyeR * 0.30f, fill)
                }
            }
        }

        // Eyebrows
        stroke.strokeWidth = s * 0.044f
        stroke.color = outlineColor
        when (expr) {
            FaceExpression.ANGRY -> {
                canvas.drawLine(leftEyeX - eyeR, eyeY - eyeR * 1.48f, leftEyeX + eyeR * 0.85f, eyeY - eyeR * 0.95f, stroke)
                canvas.drawLine(rightEyeX + eyeR, eyeY - eyeR * 1.48f, rightEyeX - eyeR * 0.85f, eyeY - eyeR * 0.95f, stroke)
            }
            FaceExpression.SAD, FaceExpression.CRY -> {
                canvas.drawLine(leftEyeX - eyeR, eyeY - eyeR * 0.95f, leftEyeX + eyeR * 0.8f, eyeY - eyeR * 1.45f, stroke)
                canvas.drawLine(rightEyeX + eyeR, eyeY - eyeR * 0.95f, rightEyeX - eyeR * 0.8f, eyeY - eyeR * 1.45f, stroke)
            }
            FaceExpression.SURPRISED -> {
                canvas.drawArc(RectF(leftEyeX - eyeR, eyeY - eyeR * 1.85f, leftEyeX + eyeR, eyeY - eyeR * 1.15f), 200f, 140f, false, stroke)
                canvas.drawArc(RectF(rightEyeX - eyeR, eyeY - eyeR * 1.85f, rightEyeX + eyeR, eyeY - eyeR * 1.15f), 200f, 140f, false, stroke)
            }
            else -> {}
        }

        // Mouth (speaking lip-sync always takes priority!)
        val mouthX = faceXOffset
        val mouthY = headY + headR * 0.36f
        if (isTalking) {
            val openH = headR * (0.08f + abs(sin(t * 20f)) * 0.26f)
            fill.color = Color.rgb(168, 42, 68)
            val mRect = RectF(mouthX - headR * 0.21f, mouthY - openH * 0.45f, mouthX + headR * 0.21f, mouthY + openH)
            canvas.drawOval(mRect, fill)
            // Little tongue glimpse when open wide
            if (openH > headR * 0.16f) {
                fill.color = Color.rgb(255, 118, 148)
                canvas.drawOval(RectF(mouthX - headR * 0.12f, mouthY + openH * 0.2f, mouthX + headR * 0.12f, mouthY + openH * 0.92f), fill)
            }
            canvas.drawOval(mRect, stroke)
        } else {
            when (expr) {
                FaceExpression.BIG_GRIN -> {
                    val mRect = RectF(mouthX - headR * 0.29f, mouthY - headR * 0.08f, mouthX + headR * 0.29f, mouthY + headR * 0.30f)
                    fill.color = Color.rgb(218, 56, 86)
                    canvas.drawArc(mRect, 0f, 180f, true, fill)
                    fill.color = Color.WHITE
                    canvas.drawRect(mouthX - headR * 0.25f, mouthY - headR * 0.06f, mouthX + headR * 0.25f, mouthY + headR * 0.045f, fill)
                    canvas.drawArc(mRect, 0f, 180f, true, stroke)
                }
                FaceExpression.SURPRISED -> {
                    fill.color = Color.rgb(168, 42, 68)
                    canvas.drawOval(RectF(mouthX - headR * 0.14f, mouthY - headR * 0.10f, mouthX + headR * 0.14f, mouthY + headR * 0.22f), fill)
                    canvas.drawOval(RectF(mouthX - headR * 0.14f, mouthY - headR * 0.10f, mouthX + headR * 0.14f, mouthY + headR * 0.22f), stroke)
                }
                FaceExpression.SAD, FaceExpression.ANGRY -> {
                    canvas.drawArc(RectF(mouthX - headR * 0.20f, mouthY + headR * 0.02f, mouthX + headR * 0.20f, mouthY + headR * 0.28f), 200f, 140f, false, stroke)
                }
                FaceExpression.CRY -> {
                    fill.color = Color.rgb(186, 48, 72)
                    canvas.drawOval(RectF(mouthX - headR * 0.25f, mouthY - headR * 0.06f, mouthX + headR * 0.25f, mouthY + headR * 0.28f), fill)
                    canvas.drawOval(RectF(mouthX - headR * 0.25f, mouthY - headR * 0.06f, mouthX + headR * 0.25f, mouthY + headR * 0.28f), stroke)
                }
                FaceExpression.TONGUE -> {
                    canvas.drawArc(RectF(mouthX - headR * 0.22f, mouthY - headR * 0.06f, mouthX + headR * 0.22f, mouthY + headR * 0.16f), 10f, 160f, false, stroke)
                    fill.color = Color.rgb(255, 112, 148)
                    canvas.drawOval(RectF(mouthX - headR * 0.08f, mouthY + headR * 0.04f, mouthX + headR * 0.12f, mouthY + headR * 0.28f), fill)
                    canvas.drawOval(RectF(mouthX - headR * 0.08f, mouthY + headR * 0.04f, mouthX + headR * 0.12f, mouthY + headR * 0.28f), stroke)
                }
                FaceExpression.SLEEPY -> {
                    fill.color = Color.rgb(198, 92, 110)
                    canvas.drawCircle(mouthX, mouthY + headR * 0.06f, headR * 0.075f, fill)
                }
                else -> {
                    canvas.drawArc(RectF(mouthX - headR * 0.20f, mouthY - headR * 0.10f, mouthX + headR * 0.20f, mouthY + headR * 0.16f), 12f, 156f, false, stroke)
                }
            }
        }
    }

    private fun drawChibiEye(canvas: Canvas, cx: Float, cy: Float, r: Float, isGirl: Boolean, widened: Boolean) {
        val er = r * if (widened) 1.15f else 1.0f
        fill.shader = if (isGirl) {
            LinearGradient(cx, cy - er, cx, cy + er, Color.rgb(72, 34, 20), Color.rgb(168, 98, 44), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(cx, cy - er, cx, cy + er, Color.rgb(20, 18, 28), Color.rgb(52, 56, 78), Shader.TileMode.CLAMP)
        }
        canvas.drawOval(RectF(cx - er * 0.86f, cy - er, cx + er * 0.86f, cy + er), fill)
        fill.shader = null
        // Lower honey/amber crescent glow
        fill.color = if (isGirl) Color.rgb(232, 158, 72) else Color.rgb(92, 118, 168)
        canvas.drawOval(RectF(cx - er * 0.56f, cy + er * 0.22f, cx + er * 0.56f, cy + er * 0.78f), fill)
        // Twin glossy sparkles
        fill.color = Color.WHITE
        canvas.drawCircle(cx - er * 0.30f, cy - er * 0.38f, er * 0.35f, fill)
        canvas.drawCircle(cx + er * 0.28f, cy + er * 0.28f, er * 0.16f, fill)
        if (isGirl) {
            stroke.color = outlineColor
            stroke.strokeWidth = r * 0.22f
            canvas.drawLine(cx - er * 0.78f, cy - er * 0.72f, cx - er * 1.18f, cy - er * 1.04f, stroke)
            canvas.drawLine(cx + er * 0.78f, cy - er * 0.72f, cx + er * 1.18f, cy - er * 1.04f, stroke)
        }
    }

    private fun drawBrassButton(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        fill.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.3f, Color.rgb(255, 238, 148), Color.rgb(186, 132, 24), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = null
        stroke.strokeWidth = r * 0.35f
        canvas.drawCircle(cx, cy, r, stroke)
    }

    private fun drawArticulatedLeg(
        canvas: Canvas, hipX: Float, hipY: Float, len: Float, angleDeg: Float,
        pantColor: Int, sockColor: Int, shoeColor: Int, hasRolledCuff: Boolean, s: Float
    ) {
        canvas.save()
        canvas.translate(hipX, hipY)
        canvas.rotate(angleDeg)
        val lw = s * 0.165f
        fill.color = pantColor
        canvas.drawRoundRect(RectF(-lw / 2, 0f, lw / 2, len * 0.62f), lw * 0.4f, lw * 0.4f, fill)
        canvas.drawRoundRect(RectF(-lw / 2, 0f, lw / 2, len * 0.62f), lw * 0.4f, lw * 0.4f, stroke)

        if (hasRolledCuff) {
            fill.color = sockColor
            canvas.drawRoundRect(RectF(-lw * 0.60f, len * 0.50f, lw * 0.60f, len * 0.70f), 9f, 9f, fill)
            canvas.drawRoundRect(RectF(-lw * 0.60f, len * 0.50f, lw * 0.60f, len * 0.70f), 9f, 9f, stroke)
        } else {
            fill.color = sockColor
            canvas.drawRect(-lw * 0.46f, len * 0.56f, lw * 0.46f, len * 0.88f, fill)
            fill.color = Color.rgb(228, 62, 76)
            canvas.drawRect(-lw * 0.46f, len * 0.64f, lw * 0.46f, len * 0.71f, fill)
            fill.color = Color.rgb(34, 62, 134)
            canvas.drawRect(-lw * 0.46f, len * 0.74f, lw * 0.46f, len * 0.80f, fill)
        }

        fill.shader = LinearGradient(0f, len * 0.78f, 0f, len * 1.12f, shoeColor, adjustBrightness(shoeColor, 0.78f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(-lw * 0.70f, len * 0.80f, lw * 0.82f, len * 1.12f), lw * 0.42f, lw * 0.42f, fill)
        fill.shader = null
        canvas.drawRoundRect(RectF(-lw * 0.70f, len * 0.80f, lw * 0.82f, len * 1.12f), lw * 0.42f, lw * 0.42f, stroke)
        fill.color = Color.WHITE
        canvas.drawRect(-lw * 0.64f, len * 1.01f, lw * 0.76f, len * 1.09f, fill)
        if (!hasRolledCuff) {
            // Black velcro strap highlight
            fill.color = Color.rgb(186, 194, 212)
            canvas.drawRoundRect(RectF(-lw * 0.42f, len * 0.84f, lw * 0.42f, len * 0.91f), 4f, 4f, fill)
        }
        canvas.restore()
    }

    private fun drawArticulatedArm(
        canvas: Canvas, shoulderX: Float, shoulderY: Float, angleDeg: Float,
        sleeveColor: Int, skinColor: Int, prop: StageProp, t: Float, s: Float,
        drawCane: Boolean = false, drawPointer: Boolean = false
    ) {
        canvas.save()
        canvas.translate(shoulderX, shoulderY)
        canvas.rotate(angleDeg)
        val aw = s * 0.148f
        val len = s * 0.44f
        fill.shader = LinearGradient(-aw / 2, 0f, aw / 2, 0f, sleeveColor, adjustBrightness(sleeveColor, 0.84f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(-aw / 2, -aw * 0.25f, aw / 2, len * 0.56f), aw * 0.5f, aw * 0.5f, fill)
        fill.shader = null
        canvas.drawRoundRect(RectF(-aw / 2, -aw * 0.25f, aw / 2, len * 0.56f), aw * 0.5f, aw * 0.5f, stroke)

        fill.color = skinColor
        canvas.drawRoundRect(RectF(-aw * 0.42f, len * 0.44f, aw * 0.42f, len), aw * 0.4f, aw * 0.4f, fill)
        canvas.drawRoundRect(RectF(-aw * 0.42f, len * 0.44f, aw * 0.42f, len), aw * 0.4f, aw * 0.4f, stroke)
        // Round hand
        canvas.drawCircle(0f, len, aw * 0.58f, fill)
        canvas.drawCircle(0f, len, aw * 0.58f, stroke)

        if (prop != StageProp.NONE) drawHeldProp(canvas, 0f, len, prop, angleDeg, t, s)
        else if (drawCane) {
            stroke.color = Color.rgb(128, 78, 42)
            stroke.strokeWidth = s * 0.055f
            canvas.drawLine(0f, len, 0f, len + s * 0.55f, stroke)
            canvas.drawArc(RectF(-s * 0.14f, len - s * 0.08f, s * 0.04f, len + s * 0.10f), 180f, 180f, false, stroke)
        } else if (drawPointer) {
            stroke.color = Color.rgb(218, 168, 92)
            stroke.strokeWidth = s * 0.036f
            canvas.drawLine(0f, len, s * 0.10f, len - s * 0.62f, stroke)
        }
        canvas.restore()
    }

    private fun drawHeldProp(canvas: Canvas, hx: Float, hy: Float, prop: StageProp, armAngle: Float, t: Float, s: Float) {
        canvas.save()
        canvas.translate(hx, hy)
        when (prop) {
            StageProp.BALLOON -> {
                canvas.rotate(-armAngle)
                val sway = sin(t * 4.2f) * s * 0.07f
                stroke.color = Color.WHITE; stroke.strokeWidth = 3f
                val string = Path().apply {
                    moveTo(0f, 0f)
                    quadTo(sway * 0.5f, -s * 0.36f, sway, -s * 0.72f)
                }
                canvas.drawPath(string, stroke)
                fill.shader = RadialGradient(sway - s * 0.08f, -s * 1.06f, s * 0.38f, Color.rgb(255, 132, 178), Color.rgb(218, 38, 92), Shader.TileMode.CLAMP)
                canvas.drawOval(RectF(sway - s * 0.26f, -s * 1.28f, sway + s * 0.26f, -s * 0.68f), fill)
                fill.shader = null
                fill.color = Color.argb(145, 255, 255, 255)
                canvas.drawCircle(sway - s * 0.09f, -s * 1.08f, s * 0.065f, fill)
            }
            StageProp.FLOWER -> {
                stroke.color = Color.rgb(48, 168, 72); stroke.strokeWidth = s * 0.045f
                canvas.drawLine(0f, 0f, 0f, -s * 0.50f, stroke)
                fill.color = Color.rgb(66, 198, 88)
                canvas.drawOval(RectF(0f, -s * 0.28f, s * 0.16f, -s * 0.18f), fill)
                fill.color = Color.rgb(255, 108, 178)
                for (i in 0 until 6) {
                    val a = i * (2f * PI / 6f).toFloat()
                    canvas.drawCircle(cos(a) * s * 0.125f, -s * 0.52f + sin(a) * s * 0.125f, s * 0.088f, fill)
                }
                fill.color = Color.rgb(255, 224, 62)
                canvas.drawCircle(0f, -s * 0.52f, s * 0.082f, fill)
            }
            StageProp.PHONE -> {
                fill.color = Color.rgb(24, 28, 42)
                canvas.drawRoundRect(RectF(-s * 0.13f, -s * 0.32f, s * 0.13f, s * 0.06f), 10f, 10f, fill)
                fill.shader = LinearGradient(0f, -s * 0.28f, 0f, 0f, Color.rgb(122, 222, 255), Color.rgb(72, 138, 255), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(-s * 0.10f, -s * 0.28f, s * 0.10f, s * 0.02f), 6f, 6f, fill)
                fill.shader = null
            }
            StageProp.UMBRELLA -> {
                canvas.rotate(-armAngle)
                stroke.color = Color.rgb(112, 72, 42); stroke.strokeWidth = s * 0.04f
                canvas.drawLine(0f, 0f, 0f, -s * 0.96f, stroke)
                fill.color = Color.rgb(255, 86, 128)
                canvas.drawArc(RectF(-s * 0.64f, -s * 1.28f, s * 0.64f, -s * 0.72f), 180f, 180f, true, fill)
                fill.color = Color.WHITE
                canvas.drawArc(RectF(-s * 0.32f, -s * 1.28f, s * 0.32f, -s * 0.72f), 180f, 180f, true, fill)
                stroke.color = outlineColor
                canvas.drawArc(RectF(-s * 0.64f, -s * 1.28f, s * 0.64f, -s * 0.72f), 180f, 180f, true, stroke)
            }
            StageProp.GUITAR -> {
                canvas.rotate(-30f)
                fill.shader = LinearGradient(-s * 0.2f, 0f, s * 0.2f, 0f, Color.rgb(242, 168, 66), Color.rgb(186, 98, 32), Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, -s * 0.08f, s * 0.23f, fill)
                canvas.drawCircle(0f, -s * 0.27f, s * 0.15f, fill)
                fill.shader = null
                fill.color = Color.rgb(72, 42, 24)
                canvas.drawRect(-s * 0.045f, -s * 0.84f, s * 0.045f, -s * 0.35f, fill)
                fill.color = Color.rgb(42, 24, 14)
                canvas.drawCircle(0f, -s * 0.10f, s * 0.068f, fill)
                stroke.color = Color.rgb(255, 244, 212); stroke.strokeWidth = 1.5f
                canvas.drawLine(-s * 0.018f, -s * 0.82f, -s * 0.018f, -s * 0.05f, stroke)
                canvas.drawLine(s * 0.018f, -s * 0.82f, s * 0.018f, -s * 0.05f, stroke)
            }
            StageProp.NONE -> {}
        }
        canvas.restore()
    }

    private fun drawHairBow(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int, lineW: Float) {
        fill.shader = LinearGradient(cx - size, cy - size * 0.5f, cx + size, cy + size * 0.5f, adjustBrightness(color, 1.12f), adjustBrightness(color, 0.82f), Shader.TileMode.CLAMP)
        stroke.strokeWidth = lineW * 0.72f
        stroke.color = outlineColor
        val leftLoop = Path().apply {
            moveTo(cx, cy)
            cubicTo(cx - size * 1.15f, cy - size * 0.78f, cx - size * 1.25f, cy + size * 0.60f, cx, cy)
            close()
        }
        val rightLoop = Path().apply {
            moveTo(cx, cy)
            cubicTo(cx + size * 1.15f, cy - size * 0.78f, cx + size * 1.25f, cy + size * 0.60f, cx, cy)
            close()
        }
        canvas.drawPath(leftLoop, fill); canvas.drawPath(leftLoop, stroke)
        canvas.drawPath(rightLoop, fill); canvas.drawPath(rightLoop, stroke)
        fill.shader = null
        fill.color = color
        canvas.drawCircle(cx, cy, size * 0.25f, fill)
        canvas.drawCircle(cx, cy, size * 0.25f, stroke)
    }

    private fun drawSunglasses(canvas: Canvas, headY: Float, headR: Float, faceTurn: Int, s: Float) {
        val fx = faceTurn * headR * 0.14f
        val gy = headY - headR * 0.10f
        fill.color = Color.rgb(18, 22, 34)
        canvas.drawRoundRect(RectF(-headR * 0.68f + fx, gy - headR * 0.16f, -headR * 0.08f + fx, gy + headR * 0.20f), 12f, 12f, fill)
        canvas.drawRoundRect(RectF(headR * 0.08f + fx, gy - headR * 0.16f, headR * 0.68f + fx, gy + headR * 0.20f), 12f, 12f, fill)
        stroke.color = Color.rgb(18, 22, 34); stroke.strokeWidth = s * 0.05f
        canvas.drawLine(-headR * 0.10f + fx, gy, headR * 0.10f + fx, gy, stroke)
        fill.color = Color.argb(145, 255, 255, 255)
        canvas.drawRect(-headR * 0.58f + fx, gy - headR * 0.10f, -headR * 0.44f + fx, gy + headR * 0.12f, fill)
        canvas.drawRect(headR * 0.18f + fx, gy - headR * 0.10f, headR * 0.32f + fx, gy + headR * 0.12f, fill)
    }

    private fun drawCap(canvas: Canvas, topY: Float, headR: Float, color: Int, s: Float) {
        fill.shader = LinearGradient(0f, topY - headR * 0.5f, 0f, topY + headR * 0.2f, adjustBrightness(color, 1.15f), adjustBrightness(color, 0.8f), Shader.TileMode.CLAMP)
        stroke.color = outlineColor; stroke.strokeWidth = s * 0.04f
        canvas.drawArc(RectF(-headR * 0.96f, topY - headR * 0.56f, headR * 0.96f, topY + headR * 0.28f), 180f, 180f, true, fill)
        canvas.drawArc(RectF(-headR * 0.96f, topY - headR * 0.56f, headR * 0.96f, topY + headR * 0.28f), 180f, 180f, true, stroke)
        fill.shader = null
        fill.color = adjustBrightness(color, 0.85f)
        canvas.drawRoundRect(RectF(-headR * 0.98f, topY - headR * 0.12f, headR * 1.18f, topY + headR * 0.06f), 10f, 10f, fill)
        canvas.drawRoundRect(RectF(-headR * 0.98f, topY - headR * 0.12f, headR * 1.18f, topY + headR * 0.06f), 10f, 10f, stroke)
    }

    private fun drawSchoolBag(canvas: Canvas, torsoTop: Float, torsoBot: Float, halfW: Float, color: Int, s: Float) {
        fill.color = color
        stroke.color = outlineColor; stroke.strokeWidth = s * 0.04f
        val bagRect = RectF(-halfW * 1.26f, torsoTop - s * 0.04f, halfW * 1.26f, torsoBot + s * 0.06f)
        canvas.drawRoundRect(bagRect, s * 0.15f, s * 0.15f, fill)
        canvas.drawRoundRect(bagRect, s * 0.15f, s * 0.15f, stroke)
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        fill.color = color
        val path = Path().apply {
            moveTo(cx, cy + r * 0.72f)
            cubicTo(cx - r * 1.2f, cy + r * 0.1f, cx - r * 1.1f, cy - r * 0.9f, cx, cy - r * 0.25f)
            cubicTo(cx + r * 1.1f, cy - r * 0.9f, cx + r * 1.2f, cy + r * 0.1f, cx, cy + r * 0.72f)
            close()
        }
        canvas.drawPath(path, fill)
    }

    private fun drawDanceSparkles(canvas: Canvas, s: Float, t: Float) {
        val pts = listOf(-0.88f to -1.78f, 0.90f to -1.68f, -0.96f to -0.95f, 0.98f to -0.88f, 0f to -2.06f)
        pts.forEachIndexed { idx, (px, py) ->
            val pulse = 0.55f + 0.45f * sin(t * 14f + idx * 1.5f)
            fill.color = when (idx % 3) {
                0 -> Color.rgb(255, 230, 72)
                1 -> Color.rgb(255, 118, 204)
                else -> Color.rgb(104, 224, 255)
            }
            val cx = px * s
            val cy = py * s
            val r = s * 0.14f * pulse
            val star = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r * 0.28f, cy - r * 0.28f)
                lineTo(cx + r, cy); lineTo(cx + r * 0.28f, cy + r * 0.28f)
                lineTo(cx, cy + r); lineTo(cx - r * 0.28f, cy + r * 0.28f)
                lineTo(cx - r, cy); lineTo(cx - r * 0.28f, cy - r * 0.28f); close()
            }
            canvas.drawPath(star, fill)
        }
    }

    private fun drawSleepyZzz(canvas: Canvas, s: Float, t: Float) {
        val drift = (t * 0.65f) % 1f
        textPaint.color = Color.rgb(255, 238, 128)
        textPaint.textSize = s * 0.28f
        textPaint.alpha = ((1f - drift) * 255).toInt()
        canvas.drawText("Zzz", s * 0.56f + drift * s * 0.28f, -s * 1.92f - drift * s * 0.40f, textPaint)
        textPaint.alpha = 255
    }

    private fun adjustBrightness(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }
}
