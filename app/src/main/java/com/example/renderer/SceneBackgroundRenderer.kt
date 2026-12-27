package com.example.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.BuiltInScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object SceneBackgroundRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun drawBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: BuiltInScene,
        customBitmap: Bitmap?,
        blurredBitmap: Bitmap?,
        parallaxX: Float,
        timeSec: Float
    ) {
        if (customBitmap != null && !customBitmap.isRecycled) {
            drawCustomParallaxBackground(canvas, width, height, customBitmap, blurredBitmap, parallaxX)
        } else {
            when (scene) {
                BuiltInScene.PARK -> drawPark(canvas, width, height, parallaxX, timeSec)
                BuiltInScene.ROOM -> drawRoom(canvas, width, height, parallaxX, timeSec)
                BuiltInScene.STAGE -> drawStage(canvas, width, height, parallaxX, timeSec)
                BuiltInScene.BEACH -> drawBeach(canvas, width, height, parallaxX, timeSec)
            }
        }
        drawVignette(canvas, width, height)
    }

    private fun drawCustomParallaxBackground(
        canvas: Canvas, width: Float, height: Float,
        mainBmp: Bitmap, farBmp: Bitmap?, parallaxX: Float
    ) {
        val bg = farBmp ?: mainBmp
        paint.alpha = 255
        drawCenterCrop(canvas, bg, width, height, 1.20f, -parallaxX * width * 0.025f)
        paint.shader = null
        paint.color = Color.argb(80, 10, 14, 28)
        canvas.drawRect(0f, 0f, width, height, paint)

        paint.alpha = 240
        drawCenterCrop(canvas, mainBmp, width, height, 1.09f, -parallaxX * width * 0.055f)
        paint.alpha = 255

        paint.shader = LinearGradient(0f, height * 0.62f, 0f, height, Color.TRANSPARENT, Color.argb(122, 0, 0, 0), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, height * 0.62f, width, height, paint)
        paint.shader = null
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, scale: Float, shiftX: Float) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val ratio = maxOf(w / bw, h / bh) * scale
        val dw = bw * ratio
        val dh = bh * ratio
        val left = (w - dw) / 2f + shiftX
        val top = (h - dh) / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
    }

    private fun drawVignette(canvas: Canvas, width: Float, height: Float) {
        paint.shader = RadialGradient(
            width / 2f, height * 0.48f, maxOf(width, height) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(95, 6, 8, 18)),
            floatArrayOf(0.56f, 1.0f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null
    }

    private fun drawPark(canvas: Canvas, w: Float, h: Float, parallaxX: Float, t: Float) {
        val farShift = -parallaxX * w * 0.025f
        val midShift = -parallaxX * w * 0.06f

        paint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.64f,
            intArrayOf(Color.rgb(68, 184, 255), Color.rgb(154, 228, 255), Color.rgb(255, 246, 206)),
            floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val sunX = w * 0.80f + farShift * 0.5f
        val sunY = h * 0.16f
        paint.shader = RadialGradient(sunX, sunY, w * 0.28f, Color.argb(235, 255, 248, 182), Color.argb(0, 255, 248, 182), Shader.TileMode.CLAMP)
        canvas.drawCircle(sunX, sunY, w * 0.28f, paint)
        paint.shader = null
        paint.color = Color.rgb(255, 242, 142)
        canvas.drawCircle(sunX, sunY, w * 0.066f, paint)

        val drift1 = ((t * 11f) % (w * 1.4f)) - w * 0.2f
        val drift2 = ((t * 7f + w * 0.55f) % (w * 1.4f)) - w * 0.2f
        drawCloud(canvas, drift1 + farShift, h * 0.14f, w * 0.125f)
        drawCloud(canvas, drift2 + farShift, h * 0.24f, w * 0.095f)

        // Distant mountain silhouette for atmospheric depth
        paint.color = Color.argb(145, 118, 198, 178)
        val mtn = Path().apply {
            moveTo(-w * 0.2f + farShift * 0.5f, h * 0.64f)
            quadTo(w * 0.18f + farShift * 0.5f, h * 0.38f, w * 0.50f + farShift * 0.5f, h * 0.58f)
            quadTo(w * 0.82f + farShift * 0.5f, h * 0.39f, w * 1.25f + farShift * 0.5f, h * 0.64f)
            close()
        }
        canvas.drawPath(mtn, paint)

        // Rolling green hills
        paint.color = Color.rgb(108, 202, 128)
        val hill1 = Path().apply {
            moveTo(-w * 0.2f + farShift, h * 0.66f)
            quadTo(w * 0.24f + farShift, h * 0.45f, w * 0.60f + farShift, h * 0.63f)
            quadTo(w * 0.86f + farShift, h * 0.48f, w * 1.25f + farShift, h * 0.66f)
            lineTo(w * 1.25f, h); lineTo(-w * 0.2f, h); close()
        }
        canvas.drawPath(hill1, paint)

        // Lush lawn gradient
        paint.shader = LinearGradient(0f, h * 0.58f, 0f, h, Color.rgb(88, 196, 92), Color.rgb(38, 122, 56), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.60f, w, h, paint)
        paint.shader = null

        // Curved sandy park path with soft stepping stones
        paint.color = Color.rgb(236, 212, 162)
        val path = Path().apply {
            moveTo(w * 0.36f + midShift * 0.5f, h * 0.60f)
            quadTo(w * 0.48f, h * 0.78f, w * 0.06f, h)
            lineTo(w * 0.94f, h)
            quadTo(w * 0.58f, h * 0.78f, w * 0.64f + midShift * 0.5f, h * 0.60f)
            close()
        }
        canvas.drawPath(path, paint)

        // Warm glowing park lamp post
        val lx = w * 0.70f + midShift * 0.7f
        paint.color = Color.rgb(44, 52, 66)
        canvas.drawRect(lx - 4f, h * 0.42f, lx + 4f, h * 0.63f, paint)
        paint.shader = RadialGradient(lx, h * 0.41f, w * 0.09f, Color.argb(180, 255, 232, 132), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(lx, h * 0.41f, w * 0.09f, paint)
        paint.shader = null
        paint.color = Color.rgb(255, 246, 186)
        canvas.drawCircle(lx, h * 0.41f, w * 0.022f, paint)

        // Swaying trees
        drawParkTree(canvas, w * 0.14f + midShift, h * 0.62f, w * 0.115f, sin(t * 1.4f) * 3f)
        drawParkTree(canvas, w * 0.88f + midShift, h * 0.61f, w * 0.13f, cos(t * 1.2f) * 3f)

        drawBench(canvas, w * 0.48f + midShift * 0.7f, h * 0.60f, w * 0.24f)

        // Butterflies / floating pollen motes
        val bx = w * (0.28f + 0.06f * sin(t * 1.5f)) + midShift * 0.4f
        val by = h * (0.50f + 0.03f * cos(t * 2.8f))
        paint.color = Color.rgb(255, 224, 102)
        val wing = abs(sin(t * 12f)) * w * 0.012f
        canvas.drawOval(RectF(bx - wing - 4f, by - 6f, bx, by + 6f), paint)
        canvas.drawOval(RectF(bx, by - 6f, bx + wing + 4f, by + 6f), paint)

        // Flowers
        val flowerColors = intArrayOf(Color.rgb(255, 118, 168), Color.rgb(255, 224, 92), Color.WHITE)
        listOf(0.09f to 0.74f, 0.22f to 0.83f, 0.78f to 0.76f, 0.90f to 0.86f, 0.16f to 0.68f, 0.82f to 0.68f).forEachIndexed { idx, (fx, fy) ->
            val cx = w * fx + midShift; val cy = h * fy
            paint.color = flowerColors[idx % flowerColors.size]
            for (k in 0 until 5) {
                val a = k * (2f * PI / 5f).toFloat()
                canvas.drawCircle(cx + cos(a) * w * 0.011f, cy + sin(a) * w * 0.011f, w * 0.008f, paint)
            }
            paint.color = Color.rgb(255, 198, 40)
            canvas.drawCircle(cx, cy, w * 0.007f, paint)
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        paint.color = Color.argb(215, 232, 240, 255)
        canvas.drawRoundRect(RectF(cx - r * 0.78f, cy + r * 0.08f, cx + r * 0.82f, cy + r * 0.45f), r * 0.2f, r * 0.2f, paint)
        paint.color = Color.argb(245, 255, 255, 255)
        canvas.drawCircle(cx, cy, r * 0.52f, paint)
        canvas.drawCircle(cx - r * 0.45f, cy + r * 0.12f, r * 0.36f, paint)
        canvas.drawCircle(cx + r * 0.48f, cy + r * 0.10f, r * 0.40f, paint)
    }

    private fun drawParkTree(canvas: Canvas, x: Float, groundY: Float, size: Float, sway: Float) {
        paint.color = Color.rgb(112, 70, 42)
        canvas.drawRoundRect(RectF(x - size * 0.18f, groundY - size * 1.15f, x + size * 0.18f, groundY + size * 0.08f), size * 0.06f, size * 0.06f, paint)
        paint.color = Color.rgb(38, 142, 62)
        canvas.drawCircle(x - size * 0.42f + sway, groundY - size * 1.15f, size * 0.52f, paint)
        canvas.drawCircle(x + size * 0.42f + sway, groundY - size * 1.12f, size * 0.50f, paint)
        paint.color = Color.rgb(66, 186, 82)
        canvas.drawCircle(x + sway, groundY - size * 1.48f, size * 0.62f, paint)
        paint.color = Color.rgb(122, 222, 114)
        canvas.drawCircle(x - size * 0.22f + sway, groundY - size * 1.62f, size * 0.30f, paint)
    }

    private fun drawBench(canvas: Canvas, cx: Float, groundY: Float, bw: Float) {
        val bh = bw * 0.30f
        paint.color = Color.rgb(58, 40, 32)
        canvas.drawRect(cx - bw * 0.42f, groundY - bh * 0.35f, cx - bw * 0.34f, groundY + bh * 0.16f, paint)
        canvas.drawRect(cx + bw * 0.34f, groundY - bh * 0.35f, cx + bw * 0.42f, groundY + bh * 0.16f, paint)
        paint.color = Color.rgb(188, 116, 58)
        canvas.drawRoundRect(RectF(cx - bw * 0.5f, groundY - bh * 0.92f, cx + bw * 0.5f, groundY - bh * 0.62f), 8f, 8f, paint)
        canvas.drawRoundRect(RectF(cx - bw * 0.5f, groundY - bh * 0.54f, cx + bw * 0.5f, groundY - bh * 0.30f), 8f, 8f, paint)
    }

    private fun drawRoom(canvas: Canvas, w: Float, h: Float, parallaxX: Float, t: Float) {
        val shift = -parallaxX * w * 0.045f

        paint.shader = LinearGradient(0f, 0f, 0f, h * 0.62f, Color.rgb(255, 236, 212), Color.rgb(246, 204, 168), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h * 0.62f, paint)
        paint.shader = null

        paint.color = Color.argb(30, 214, 145, 108)
        var sx = shift % (w * 0.09f)
        while (sx < w + w * 0.09f) {
            canvas.drawRect(sx, 0f, sx + w * 0.032f, h * 0.62f, paint)
            sx += w * 0.09f
        }

        paint.color = Color.rgb(248, 242, 232)
        canvas.drawRect(0f, h * 0.59f, w, h * 0.625f, paint)

        paint.shader = LinearGradient(0f, h * 0.625f, 0f, h, Color.rgb(198, 134, 82), Color.rgb(132, 82, 44), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.625f, w, h, paint)
        paint.shader = null
        strokePaint.color = Color.argb(65, 92, 52, 24); strokePaint.strokeWidth = 2.5f
        for (i in 1..6) {
            val y = h * (0.625f + i * 0.062f)
            canvas.drawLine(0f, y, w, y, strokePaint)
        }

        val winRect = RectF(w * 0.12f + shift, h * 0.16f, w * 0.42f + shift, h * 0.44f)
        paint.color = Color.rgb(144, 220, 255)
        canvas.drawRoundRect(winRect, 14f, 14f, paint)
        drawCloud(canvas, winRect.centerX() - winRect.width() * 0.14f, winRect.top + winRect.height() * 0.36f, winRect.width() * 0.15f)
        strokePaint.color = Color.rgb(255, 250, 244); strokePaint.strokeWidth = w * 0.018f
        canvas.drawRoundRect(winRect, 14f, 14f, strokePaint)
        canvas.drawLine(winRect.centerX(), winRect.top, winRect.centerX(), winRect.bottom, strokePaint)
        canvas.drawLine(winRect.left, winRect.centerY(), winRect.right, winRect.centerY(), strokePaint)

        // Warm sunlit volumetric beam through window!
        val beam = Path().apply {
            moveTo(winRect.left, winRect.bottom)
            lineTo(winRect.right, winRect.bottom)
            lineTo(winRect.right + w * 0.34f, h * 0.90f)
            lineTo(winRect.left + w * 0.10f, h * 0.90f)
            close()
        }
        paint.shader = LinearGradient(winRect.centerX(), winRect.bottom, winRect.right + w * 0.15f, h * 0.90f, Color.argb(65, 255, 248, 198), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawPath(beam, paint)
        paint.shader = null

        // Bookshelf / framed art + wall clock
        val clockX = w * 0.62f + shift
        val clockY = h * 0.17f
        val cr = w * 0.055f
        paint.color = Color.WHITE
        canvas.drawCircle(clockX, clockY, cr, paint)
        strokePaint.color = Color.rgb(122, 82, 52); strokePaint.strokeWidth = 5f
        canvas.drawCircle(clockX, clockY, cr, strokePaint)
        val handA = (t * 0.5f)
        canvas.drawLine(clockX, clockY, clockX + cos(handA) * cr * 0.6f, clockY + sin(handA) * cr * 0.6f, strokePaint)

        val artRect = RectF(w * 0.56f + shift, h * 0.28f, w * 0.86f + shift, h * 0.44f)
        paint.color = Color.rgb(255, 248, 232)
        canvas.drawRoundRect(artRect, 8f, 8f, paint)
        paint.color = Color.rgb(255, 118, 152)
        canvas.drawCircle(artRect.centerX(), artRect.centerY(), artRect.height() * 0.28f, paint)
        strokePaint.color = Color.rgb(138, 92, 54); strokePaint.strokeWidth = w * 0.014f
        canvas.drawRoundRect(artRect, 8f, 8f, strokePaint)

        // Cozy oval rug
        paint.color = Color.rgb(255, 122, 158)
        canvas.drawOval(RectF(w * 0.14f + shift * 0.4f, h * 0.69f, w * 0.86f + shift * 0.4f, h * 0.90f), paint)
        paint.color = Color.rgb(255, 206, 218)
        canvas.drawOval(RectF(w * 0.21f + shift * 0.4f, h * 0.72f, w * 0.79f + shift * 0.4f, h * 0.87f), paint)
    }

    private fun drawStage(canvas: Canvas, w: Float, h: Float, parallaxX: Float, t: Float) {
        val shift = -parallaxX * w * 0.04f

        paint.shader = LinearGradient(0f, 0f, 0f, h * 0.65f, Color.rgb(28, 14, 52), Color.rgb(78, 22, 82), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val sway1 = sin(t * 1.1f) * w * 0.07f
        val sway2 = cos(t * 0.9f) * w * 0.07f
        drawSpotlight(canvas, w * 0.24f, 0f, w * 0.36f + sway1 + shift, h * 0.86f, Color.argb(85, 255, 224, 120))
        drawSpotlight(canvas, w * 0.76f, 0f, w * 0.64f + sway2 + shift, h * 0.86f, Color.argb(78, 120, 210, 255))

        // Floating golden dust motes under spotlight
        paint.color = Color.argb(120, 255, 238, 178)
        for (i in 0 until 8) {
            val mx = w * (0.18f + (i * 0.09f)) + sin(t * 1.2f + i) * 14f
            val my = h * ((0.18f + i * 0.07f + t * 0.03f) % 0.62f)
            canvas.drawCircle(mx, my, w * 0.005f, paint)
        }

        paint.shader = LinearGradient(0f, h * 0.62f, 0f, h, Color.rgb(168, 104, 56), Color.rgb(78, 40, 20), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.62f, w, h, paint)
        paint.shader = null
        paint.color = Color.rgb(255, 214, 78)
        canvas.drawRect(0f, h * 0.618f, w, h * 0.634f, paint)

        // Pleated velvet curtains with golden tiebacks
        paint.shader = LinearGradient(0f, 0f, w * 0.14f, 0f, Color.rgb(142, 16, 44), Color.rgb(208, 34, 72), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w * 0.14f + shift * 0.3f, h * 0.80f, paint)
        paint.shader = LinearGradient(w * 0.86f, 0f, w, 0f, Color.rgb(208, 34, 72), Color.rgb(142, 16, 44), Shader.TileMode.CLAMP)
        canvas.drawRect(w * 0.86f + shift * 0.3f, 0f, w, h * 0.80f, paint)
        paint.shader = null
        paint.color = Color.rgb(255, 206, 72)
        canvas.drawRect(0f, h * 0.44f, w * 0.14f + shift * 0.3f, h * 0.46f, paint)
        canvas.drawRect(w * 0.86f + shift * 0.3f, h * 0.44f, w, h * 0.46f, paint)

        paint.color = Color.rgb(186, 28, 62)
        val valance = Path().apply {
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.12f)
            quadTo(w * 0.75f, h * 0.18f, w * 0.50f, h * 0.10f)
            quadTo(w * 0.25f, h * 0.18f, 0f, h * 0.12f); close()
        }
        canvas.drawPath(valance, paint)

        // Chasing marquee bulbs
        for (i in 0 until 12) {
            val bx = w * (0.06f + i * 0.08f)
            val by = h * 0.055f
            val on = ((i + (t * 4f).toInt()) % 3) != 0
            paint.color = if (on) Color.rgb(255, 236, 134) else Color.argb(110, 255, 206, 98)
            canvas.drawCircle(bx, by, w * 0.015f, paint)
        }
    }

    private fun drawSpotlight(canvas: Canvas, topX: Float, topY: Float, botX: Float, botY: Float, color: Int) {
        val beam = Path().apply {
            moveTo(topX - 18f, topY); lineTo(topX + 18f, topY)
            lineTo(botX + 205f, botY); lineTo(botX - 205f, botY); close()
        }
        paint.shader = LinearGradient(topX, topY, botX, botY, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawPath(beam, paint)
        paint.shader = null
    }

    private fun drawBeach(canvas: Canvas, w: Float, h: Float, parallaxX: Float, t: Float) {
        val farShift = -parallaxX * w * 0.03f
        val midShift = -parallaxX * w * 0.06f

        paint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.50f,
            intArrayOf(Color.rgb(66, 174, 255), Color.rgb(255, 198, 136), Color.rgb(255, 138, 114)),
            floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h * 0.52f, paint)
        paint.shader = null

        val sunX = w * 0.50f + farShift
        val sunY = h * 0.34f
        paint.shader = RadialGradient(sunX, sunY, w * 0.22f, Color.argb(220, 255, 232, 132), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(sunX, sunY, w * 0.22f, paint)
        paint.shader = null
        paint.color = Color.rgb(255, 232, 118)
        canvas.drawCircle(sunX, sunY, w * 0.095f, paint)

        // Drifting seagulls
        strokePaint.color = Color.argb(210, 48, 42, 62); strokePaint.strokeWidth = 3f
        for (i in 0..1) {
            val gx = ((t * (18 + i * 7) + i * w * 0.5f) % (w * 1.2f)) - w * 0.1f
            val gy = h * (0.16f + i * 0.06f) + sin(t * 4f + i) * 5f
            canvas.drawArc(RectF(gx - 14f, gy - 8f, gx, gy + 8f), 200f, 140f, false, strokePaint)
            canvas.drawArc(RectF(gx, gy - 8f, gx + 14f, gy + 8f), 200f, 140f, false, strokePaint)
        }

        paint.shader = LinearGradient(0f, h * 0.46f, 0f, h * 0.66f, Color.rgb(22, 148, 224), Color.rgb(48, 208, 232), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.46f, w, h * 0.67f, paint)
        paint.shader = null

        // Sun shimmer lines on water
        paint.color = Color.argb(130, 255, 240, 178)
        for (i in 0..3) {
            val sy = h * (0.49f + i * 0.032f)
            val sw = w * (0.16f - i * 0.02f)
            val ox = sin(t * 3f + i) * 10f
            canvas.drawRoundRect(RectF(sunX - sw + ox, sy, sunX + sw + ox, sy + 5f), 4f, 4f, paint)
        }

        val waveOffset = sin(t * 2.2f) * h * 0.013f
        paint.color = Color.argb(200, 255, 255, 255)
        val foam = Path().apply {
            moveTo(0f, h * 0.64f + waveOffset)
            quadTo(w * 0.25f, h * 0.61f + waveOffset, w * 0.5f, h * 0.64f - waveOffset)
            quadTo(w * 0.75f, h * 0.67f - waveOffset, w, h * 0.63f + waveOffset)
            lineTo(w, h * 0.68f); lineTo(0f, h * 0.68f); close()
        }
        canvas.drawPath(foam, paint)

        paint.shader = LinearGradient(0f, h * 0.64f, 0f, h, Color.rgb(255, 228, 152), Color.rgb(224, 178, 102), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.64f, w, h, paint)
        paint.shader = null

        drawPalmTree(canvas, w * 0.14f + midShift, h * 0.69f, w * 0.17f, sin(t * 1.5f) * 3f)

        val ux = w * 0.80f + midShift
        val uy = h * 0.65f
        strokePaint.color = Color.rgb(122, 86, 56); strokePaint.strokeWidth = w * 0.016f
        canvas.drawLine(ux, uy - w * 0.22f, ux, uy + w * 0.06f, strokePaint)
        paint.color = Color.rgb(255, 88, 128)
        canvas.drawArc(RectF(ux - w * 0.14f, uy - w * 0.27f, ux + w * 0.14f, uy - w * 0.06f), 180f, 180f, true, paint)
        paint.color = Color.WHITE
        canvas.drawArc(RectF(ux - w * 0.07f, uy - w * 0.27f, ux + w * 0.07f, uy - w * 0.06f), 180f, 180f, true, paint)

        // Cheerful beach ball
        val bx = w * 0.66f + midShift * 0.6f
        val by = h * 0.72f
        val br = w * 0.042f
        paint.color = Color.WHITE; canvas.drawCircle(bx, by, br, paint)
        paint.color = Color.rgb(255, 88, 128); canvas.drawArc(RectF(bx - br, by - br, bx + br, by + br), 0f, 120f, true, paint)
        paint.color = Color.rgb(52, 168, 255); canvas.drawArc(RectF(bx - br, by - br, bx + br, by + br), 180f, 120f, true, paint)
    }

    private fun drawPalmTree(canvas: Canvas, x: Float, groundY: Float, size: Float, sway: Float) {
        strokePaint.color = Color.rgb(142, 92, 48); strokePaint.strokeWidth = size * 0.18f; strokePaint.strokeCap = Paint.Cap.ROUND
        val trunk = Path().apply {
            moveTo(x, groundY)
            quadTo(x + size * 0.16f, groundY - size * 0.8f, x + size * 0.30f + sway, groundY - size * 1.55f)
        }
        canvas.drawPath(trunk, strokePaint)
        strokePaint.strokeCap = Paint.Cap.BUTT

        val topX = x + size * 0.30f + sway
        val topY = groundY - size * 1.55f
        paint.color = Color.rgb(52, 168, 72)
        listOf(-140f, -90f, -35f, 15f, 165f).forEach { deg ->
            canvas.save()
            canvas.translate(topX, topY)
            canvas.rotate(deg + sway)
            canvas.drawOval(RectF(0f, -size * 0.14f, size * 0.92f, size * 0.14f), paint)
            canvas.restore()
        }
    }
}
