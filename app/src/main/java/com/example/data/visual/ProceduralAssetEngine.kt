package com.example.data.visual

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import com.example.data.MusicScoreResult
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin on-device procedural asset engine (zero network calls, zero external dependencies).
 * Synthesizes:
 * 1. Bounded tileable noise fields (Value, fBm, Ridged, Worley F2-F1, Domain Warp).
 * 2. PBR Texture Atlases (Albedo, Sobel Normal, Height, Roughness) as Android Bitmaps.
 * 3. Andrew Loomis + 8-Direction Turnaround Reference Sheets as crisp 4x2 Bitmaps.
 * 4. Varied offline playable MusicScoreResult compositions for AudioTrack synth & WAV export.
 * 5. Self-contained playable HTML5 Canvas 2D mobile games tailored by genre & seed.
 */
object ProceduralAssetEngine {

    private const val TILE_SIZE = 128

    // --- 1. Bounded Seeded Procedural Noise (Tile-Ready) ---

    private fun hash2d(ix: Int, iy: Int, seed: Long): Float {
        var h = (ix.toLong() * 374761393L) xor (iy.toLong() * 668265263L) xor seed
        h = (h xor (h ushr 13)) * 1274126177L
        h = h xor (h ushr 16)
        return ((h and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()).coerceIn(0f, 1f)
    }

    private fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    fun valueNoise2d(x: Float, y: Float, seed: Long, period: Int = 8): Float {
        val p = period.coerceAtLeast(1)
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = smoothstep(x - x0)
        val fy = smoothstep(y - y0)
        val wx0 = ((x0 % p) + p) % p
        val wx1 = (wx0 + 1) % p
        val wy0 = ((y0 % p) + p) % p
        val wy1 = (wy0 + 1) % p
        val a = hash2d(wx0, wy0, seed)
        val b = hash2d(wx1, wy0, seed)
        val c = hash2d(wx0, wy1, seed)
        val d = hash2d(wx1, wy1, seed)
        val ab = a + (b - a) * fx
        val cd = c + (d - c) * fx
        return (ab + (cd - ab) * fy).coerceIn(0f, 1f)
    }

    fun fbm2d(x: Float, y: Float, seed: Long, octaves: Int = 4, basePeriod: Int = 6): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        val count = octaves.coerceIn(1, 6)
        for (i in 0 until count) {
            sum += amp * valueNoise2d(x * freq, y * freq, seed + i * 1013L, (basePeriod * freq.toInt()).coerceAtLeast(2))
            norm += amp
            amp *= 0.5f
            freq *= 2f
        }
        return if (norm > 0f) (sum / norm).coerceIn(0f, 1f) else 0f
    }

    fun ridgedFbm2d(x: Float, y: Float, seed: Long, octaves: Int = 4, basePeriod: Int = 6): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        val count = octaves.coerceIn(1, 6)
        for (i in 0 until count) {
            val n = valueNoise2d(x * freq, y * freq, seed + i * 2029L, (basePeriod * freq.toInt()).coerceAtLeast(2))
            val ridge = 1f - abs(n * 2f - 1f)
            sum += amp * (ridge * ridge)
            norm += amp
            amp *= 0.5f
            freq *= 2f
        }
        return if (norm > 0f) (sum / norm).coerceIn(0f, 1f) else 0f
    }

    fun worleyEdge2d(x: Float, y: Float, seed: Long, period: Int = 5): Float {
        val p = period.coerceAtLeast(2)
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        var f1Sq = 9999f
        var f2Sq = 9999f
        for (dy in -1..1) {
            for (dx in -1..1) {
                val cx = ((xi + dx) % p + p) % p
                val cy = ((yi + dy) % p + p) % p
                val px = (xi + dx) + hash2d(cx, cy, seed)
                val py = (yi + dy) + hash2d(cx, cy, seed + 7919L)
                val ddx = px - x
                val ddy = py - y
                val distSq = ddx * ddx + ddy * ddy
                if (distSq < f1Sq) {
                    f2Sq = f1Sq
                    f1Sq = distSq
                } else if (distSq < f2Sq) {
                    f2Sq = distSq
                }
            }
        }
        return (sqrt(f2Sq) - sqrt(f1Sq)).coerceIn(0f, 1f)
    }

    fun domainWarpedNoise2d(x: Float, y: Float, seed: Long, basePeriod: Int = 5): Float {
        val qx = fbm2d(x, y, seed + 11L, 3, basePeriod)
        val qy = fbm2d(x + 1.7f, y + 3.1f, seed + 53L, 3, basePeriod)
        return fbm2d(x + (qx - 0.5f) * 1.35f, y + (qy - 0.5f) * 1.35f, seed + 97L, 4, basePeriod)
    }

    // --- 2. Tileable PBR Texture Sheet (Albedo | Sobel Normal | Height | Roughness) ---

    private data class PalettePair(val dark: Int, val mid: Int, val light: Int, val accent: Int)

    private val DEFAULT_PALETTES = listOf(
        PalettePair(0xFF101826.toInt(), 0xFF334155.toInt(), 0xFF94A3B8.toInt(), 0xFF22D3EE.toInt()),
        PalettePair(0xFF1E1B24.toInt(), 0xFF5B4B6B.toInt(), 0xFFC4B5FD.toInt(), 0xFFF59E0B.toInt()),
        PalettePair(0xFF1A211E.toInt(), 0xFF3F5E53.toInt(), 0xFF9AB8AC.toInt(), 0xFF34D399.toInt()),
        PalettePair(0xFF241B18.toInt(), 0xFF6D4C41.toInt(), 0xFFD7B59C.toInt(), 0xFF38BDF8.toInt())
    )

    private val GAME_PALETTES = listOf(
        Triple("#0B0E14", "#22D3EE", "#F59E0B"),
        Triple("#0D1318", "#34D399", "#FB7185"),
        Triple("#120E1D", "#A78BFA", "#38BDF8"),
        Triple("#18120D", "#FB923C", "#2DD4BF"),
        Triple("#0B1120", "#60A5FA", "#FACC15")
    )

    private fun pickPalette(prompt: String, seed: Long): PalettePair {
        val low = prompt.lowercase()
        return when {
            "desert" in low || "sand" in low || "gurun" in low ->
                PalettePair(0xFF4A2E1B.toInt(), 0xFFB8743B.toInt(), 0xFFEBC387.toInt(), 0xFF38BDF8.toInt())
            "jungle" in low || "forest" in low || "moss" in low || "hutan" in low ->
                PalettePair(0xFF13261B.toInt(), 0xFF2D6A4F.toInt(), 0xFF74C69D.toInt(), 0xFFF4A261.toInt())
            "water" in low || "ocean" in low || "ice" in low || "laut" in low ->
                PalettePair(0xFF0A1D2E.toInt(), 0xFF0E7490.toInt(), 0xFF67E8F9.toInt(), 0xFFF8FAFC.toInt())
            "lava" in low || "fire" in low || "magma" in low || "api" in low ->
                PalettePair(0xFF1F1111.toInt(), 0xFF9A2A1A.toInt(), 0xFFFB923C.toInt(), 0xFFFDE047.toInt())
            "neon" in low || "cyber" in low || "sci" in low ->
                PalettePair(0xFF0B0E14.toInt(), 0xFF1E293B.toInt(), 0xFF22D3EE.toInt(), 0xFFF43F5E.toInt())
            else -> DEFAULT_PALETTES[SeededRng(seed).nextInt(DEFAULT_PALETTES.size)]
        }
    }

    private fun packRgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val r = (ar + (((b ushr 16) and 0xFF) - ar) * f).toInt().coerceIn(0, 255)
        val g = (ag + (((b ushr 8) and 0xFF) - ag) * f).toInt().coerceIn(0, 255)
        val bl = (ab + ((b and 0xFF) - ab) * f).toInt().coerceIn(0, 255)
        return packRgb(r, g, bl)
    }

    fun renderTextureSheetBitmap(prompt: String, seed: Long, size: Int = TILE_SIZE): Bitmap {
        val s = size.coerceIn(64, 256)
        val palette = pickPalette(prompt, seed)
        val rng = SeededRng(seed)
        val mode = rng.nextInt(3)
        val scale = (4 + rng.nextInt(4)).toFloat()
        val height = FloatArray(s * s)

        for (y in 0 until s) {
            val ny = (y.toFloat() / s) * scale
            for (x in 0 until s) {
                val nx = (x.toFloat() / s) * scale
                val h = when (mode) {
                    0 -> fbm2d(nx, ny, seed, 4, scale.toInt()) * 0.65f +
                        worleyEdge2d(nx, ny, seed + 17L, scale.toInt()) * 0.35f
                    1 -> ridgedFbm2d(nx, ny, seed, 4, scale.toInt())
                    else -> domainWarpedNoise2d(nx, ny, seed, scale.toInt())
                }
                height[y * s + x] = h.coerceIn(0f, 1f)
            }
        }

        val sheet = createBitmap(s * 2, s * 2)
        val pixels = IntArray((s * 2) * (s * 2))
        val stride = s * 2

        for (y in 0 until s) {
            val ym = (y - 1 + s) % s
            val yp = (y + 1) % s
            for (x in 0 until s) {
                val xm = (x - 1 + s) % s
                val xp = (x + 1) % s
                val h = height[y * s + x]

                // Quadrant 1 (Top-Left): Albedo
                val albedo = if (h < 0.5f) {
                    lerpColor(palette.dark, palette.mid, h * 2f)
                } else {
                    lerpColor(palette.mid, palette.light, (h - 0.5f) * 2f)
                }
                pixels[y * stride + x] = albedo

                // Quadrant 2 (Top-Right): Sobel Tangent-Space Normal Map
                val tl = height[ym * s + xm]
                val tc = height[ym * s + x]
                val tr = height[ym * s + xp]
                val ml = height[y * s + xm]
                val mr = height[y * s + xp]
                val bl = height[yp * s + xm]
                val bc = height[yp * s + x]
                val br = height[yp * s + xp]
                val gx = ((tr + 2f * mr + br) - (tl + 2f * ml + bl)) * 2.4f
                val gy = ((bl + 2f * bc + br) - (tl + 2f * tc + tr)) * 2.4f
                val gz = 1f
                val invLen = 1f / sqrt(gx * gx + gy * gy + gz * gz)
                val nr = ((-gx * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val ng = ((-gy * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val nb = ((gz * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                pixels[y * stride + (s + x)] = packRgb(nr, ng, nb)

                // Quadrant 3 (Bottom-Left): Height Map
                val hv = (h * 255f).toInt().coerceIn(0, 255)
                pixels[(s + y) * stride + x] = packRgb(hv, hv, hv)

                // Quadrant 4 (Bottom-Right): Inverted Roughness (ORM G channel style)
                val rough = ((1f - h * 0.72f).coerceIn(0.15f, 0.95f) * 255f).toInt()
                pixels[(s + y) * stride + (s + x)] = packRgb(rough, rough, rough)
            }
        }
        sheet.setPixels(pixels, 0, stride, 0, 0, stride, s * 2)

        val canvas = Canvas(sheet)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 11, 14, 20) }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (s * 0.085f).coerceAtLeast(10f)
        }
        val badgeRect = RectF()
        val labelH = textPaint.textSize + 8f
        val labels = arrayOf(
            "ALBEDO" to (6f to 6f),
            "NORMAL" to (s + 6f to 6f),
            "HEIGHT" to (6f to s + 6f),
            "ROUGHNESS" to (s + 6f to s + 6f)
        )
        for ((label, pos) in labels) {
            val w = textPaint.measureText(label) + 10f
            badgeRect.set(pos.first, pos.second, pos.first + w, pos.second + labelH)
            canvas.drawRoundRect(badgeRect, 6f, 6f, badgeBg)
            canvas.drawText(label, pos.first + 5f, pos.second + textPaint.textSize + 2f, textPaint)
        }
        return sheet
    }

    // --- 3. Andrew Loomis + 8-Direction Turnaround Reference Sheet Bitmap ---

    fun renderLoomis8DirSheetBitmap(
        prompt: String,
        angle: CameraAngle,
        seed: Long
    ): Bitmap {
        val cols = 4
        val rows = 2
        val cellW = 224
        val cellH = 256
        val bmp = createBitmap(cols * cellW, rows * cellH)
        val canvas = Canvas(bmp)
        val palette = pickPalette(prompt, seed)
        canvas.drawColor(Color.rgb(11, 14, 20))

        val pitchRad = angle.pitchDeg.toDouble() * PI / 180.0
        val pitchSin = sin(pitchRad).toFloat()
        val pitchCos = cos(pitchRad).toFloat().coerceAtLeast(0.32f)

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 24, 34)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 148, 163, 184)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 0, 0, 0)
            style = Paint.Style.FILL
        }
        val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lerpColor(palette.mid, Color.rgb(203, 213, 225), 0.35f)
            style = Paint.Style.FILL
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            style = Paint.Style.STROKE
            strokeWidth = 2.1f
            strokeCap = Paint.Cap.ROUND
        }
        val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            textSize = 15f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 11f
        }

        // Hoist reusable Paint/Path/RectF objects outside the 8-direction loop to avoid GC churn
        val armPaint = Paint(contourPaint).apply {
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
            color = silhouettePaint.color
        }
        val limbLine = Paint(linePaint).apply {
            strokeWidth = 1.6f
            color = Color.argb(180, 226, 232, 240)
        }
        val cellRect = RectF()
        val ovalRect = RectF()
        val torso = Path()
        val midline = Path()

        // Seeded minor proportion variation so distinct prompts feel alive
        val rng = SeededRng(seed)
        val shoulderWidthFactor = 0.88f + rng.nextFloat() * 0.24f
        val headScale = 23f + rng.nextFloat() * 3.5f

        Direction8.compassOrder.forEachIndexed { idx, dir ->
            val col = idx % cols
            val row = idx / cols
            val x0 = col * cellW.toFloat()
            val y0 = row * cellH.toFloat()
            val cx = x0 + cellW * 0.5f
            val footY = y0 + cellH - 30f

            // Cell card
            cellRect.set(x0 + 6f, y0 + 6f, x0 + cellW - 6f, y0 + cellH - 6f)
            canvas.drawRoundRect(cellRect, 14f, 14f, cellPaint)
            canvas.drawRoundRect(cellRect, 14f, 14f, borderPaint)

            // Camera horizon line derived from CameraAngle pitch
            val horizonY = (y0 + cellH * (0.48f + pitchSin * 0.36f)).coerceIn(y0 + 36f, footY - 8f)
            canvas.drawLine(x0 + 16f, horizonY, x0 + cellW - 16f, horizonY, guidePaint)

            val yawRad = dir.yawDeg.toDouble() * PI / 180.0
            val sinY = sin(yawRad).toFloat()
            val cosY = cos(yawRad).toFloat()
            val profileAbs = abs(sinY) // 1 = side profile (E/W), 0 = front/back (S/N)
            val facingFront = cosY < 0f // S = 180° has cosY = -1

            // Vertical compression from camera pitch
            val vScale = (0.76f + 0.24f * pitchCos)
            val bodyH = 154f * vScale
            val headR = headScale * (0.94f + 0.06f * vScale)
            val headCy = footY - bodyH + headR * 0.45f
            val neckY = headCy + headR * 1.15f
            val shoulderY = neckY + 12f * vScale
            val waistY = shoulderY + 46f * vScale
            val hipY = waistY + 16f * vScale
            val kneeY = hipY + 38f * vScale

            // Contact shadow ellipse scaled by camera angle
            val shadowW = 34f + (1f - pitchCos) * 14f
            val shadowH = 8f + abs(pitchSin) * 14f
            ovalRect.set(cx - shadowW, footY - shadowH * 0.5f, cx + shadowW, footY + shadowH * 0.5f)
            canvas.drawOval(ovalRect, shadowPaint)

            // Torso ribcage & pelvis Loomis masses
            val shoulderHalf = (16f + (1f - profileAbs) * 16f) * shoulderWidthFactor
            val hipHalf = (13f + (1f - profileAbs) * 11f)
            torso.reset()
            torso.moveTo(cx - shoulderHalf, shoulderY)
            torso.lineTo(cx + shoulderHalf, shoulderY)
            torso.lineTo(cx + hipHalf, waistY)
            torso.lineTo(cx + hipHalf * 1.05f, hipY)
            torso.lineTo(cx - hipHalf * 1.05f, hipY)
            torso.lineTo(cx - hipHalf, waistY)
            torso.close()
            canvas.drawPath(torso, silhouettePaint)
            canvas.drawPath(torso, contourPaint)

            // Arms with subtle depth separation per yaw
            val armOffset = shoulderHalf + 5f
            val armStride = sinY * 14f
            val drawBackArm = sinY >= 0f
            if (drawBackArm) {
                canvas.drawLine(cx - armOffset * 0.85f, shoulderY + 4f, cx - armOffset - armStride * 0.35f, waistY + 12f, armPaint)
            }
            canvas.drawLine(cx + armOffset * 0.85f, shoulderY + 4f, cx + armOffset + armStride * 0.35f, waistY + 12f, armPaint)
            if (!drawBackArm) {
                canvas.drawLine(cx - armOffset * 0.85f, shoulderY + 4f, cx - armOffset - armStride * 0.35f, waistY + 12f, armPaint)
            }

            // Legs grounded to baseline
            val legSpread = (8f + (1f - profileAbs) * 7f)
            val legStride = sinY * 9f
            canvas.drawLine(cx - legSpread, hipY, cx - legSpread - legStride * 0.4f, kneeY, armPaint)
            canvas.drawLine(cx - legSpread - legStride * 0.4f, kneeY, cx - legSpread - legStride * 0.2f, footY, armPaint)
            canvas.drawLine(cx + legSpread, hipY, cx + legSpread + legStride * 0.4f, kneeY, armPaint)
            canvas.drawLine(cx + legSpread + legStride * 0.4f, kneeY, cx + legSpread + legStride * 0.2f, footY, armPaint)

            // Loomis cranial sphere + jaw + side-plane + brow/nose thirds
            canvas.drawCircle(cx, headCy, headR, silhouettePaint)
            canvas.drawCircle(cx, headCy, headR, contourPaint)

            // Center vertical facial midline (shifted by yaw sin, hidden on pure rear view)
            val midlineShift = -sinY * headR * 0.72f
            val browY = headCy + pitchSin * headR * 0.28f
            val noseY = browY + headR * 0.46f
            val chinY = noseY + headR * 0.42f

            if (facingFront || profileAbs > 0.35f) {
                // Brow & nose construction lines
                canvas.drawLine(cx - headR * 0.85f, browY, cx + headR * 0.85f, browY, linePaint)
                canvas.drawLine(cx - headR * 0.65f, noseY, cx + headR * 0.65f, noseY, guidePaint)
                // Curved facial midline
                midline.reset()
                midline.moveTo(cx + midlineShift * 0.6f, headCy - headR * 0.92f)
                midline.quadTo(cx + midlineShift, browY + 4f, cx + midlineShift * 0.78f, chinY)
                canvas.drawPath(midline, linePaint)
                // Jaw edge
                canvas.drawLine(cx + midlineShift * 0.78f, chinY, cx + midlineShift * 0.1f, headCy + headR * 0.88f, contourPaint)
            } else {
                // Occipital centerline for rear views (N, NE/NW rear hint)
                canvas.drawLine(cx, headCy - headR * 0.9f, cx, neckY, guidePaint)
                canvas.drawLine(cx - headR * 0.7f, headCy + headR * 0.1f, cx + headR * 0.7f, headCy + headR * 0.1f, guidePaint)
            }

            // Loomis flattened side-plane ellipse (visible on profile / 3/4 views)
            val sideOffset = sinY * headR * 0.56f
            val sideW = headR * (0.28f + profileAbs * 0.36f)
            val sideH = headR * 0.68f
            ovalRect.set(cx + sideOffset - sideW, headCy - sideH * 0.5f, cx + sideOffset + sideW, headCy + sideH * 0.5f)
            canvas.drawOval(ovalRect, limbLine)

            // Center-of-gravity plumb line & pelvis tilt tick
            canvas.drawLine(cx - shoulderHalf * 0.8f, shoulderY + 18f, cx + shoulderHalf * 0.8f, shoulderY + 18f, guidePaint)
            canvas.drawText("${dir.label} · ${dir.yawDeg}°", x0 + 14f, y0 + 26f, textPaint)
            canvas.drawText("${angle.label} ${angle.pitchDeg}°", x0 + 14f, y0 + cellH - 13f, subPaint)
        }
        return bmp
    }

    // --- 4. Procedural Offline Music Composer (8 Scales · 7 Progressions · Seeded Contour) ---

    private data class ScaleDef(val name: String, val abcKey: String, val intervals: IntArray, val chords: List<String>)

    private val SCALES = listOf(
        ScaleDef("A minor", "Am", intArrayOf(0, 2, 3, 5, 7, 8, 10), listOf("Am", "F", "C", "G")),
        ScaleDef("D Dorian", "Ddor", intArrayOf(0, 2, 3, 5, 7, 9, 10), listOf("Dm", "G", "Em", "Am")),
        ScaleDef("E Phrygian", "Eph", intArrayOf(0, 1, 3, 5, 7, 8, 10), listOf("Em", "F", "Dm", "Em")),
        ScaleDef("F Lydian", "Flyd", intArrayOf(0, 2, 4, 6, 7, 9, 11), listOf("F", "G", "Em", "Am")),
        ScaleDef("C major", "C", intArrayOf(0, 2, 4, 5, 7, 9, 11), listOf("C", "G", "Am", "F")),
        ScaleDef("G harmonic minor", "Gm", intArrayOf(0, 2, 3, 5, 7, 8, 11), listOf("Gm", "Eb", "Cm", "D7")),
        ScaleDef("D minor pentatonic", "Dm", intArrayOf(0, 3, 5, 7, 10), listOf("Dm", "C", "Bb", "C")),
        ScaleDef("E Hirajoshi", "Em", intArrayOf(0, 2, 3, 7, 8), listOf("Em", "Bm", "C", "Em"))
    )

    private val ROOT_MIDI = mapOf(
        "A minor" to 57, "D Dorian" to 62, "E Phrygian" to 64, "F Lydian" to 65,
        "C major" to 60, "G harmonic minor" to 55, "D minor pentatonic" to 62, "E Hirajoshi" to 64
    )

    private val NOTE_NAMES = arrayOf("C", "^C", "D", "^D", "E", "F", "^F", "G", "^G", "A", "^A", "B")
    private val MOOD_ADJECTIVES = listOf("Neon Pulse", "Warm Horizon", "Crystal Drift", "Shadow Step", "Dawn Echo", "Velvet Drive", "Iron Orbit", "Bamboo Breeze")

    fun composeOfflineMusicScore(
        prompt: String,
        seed: Long = PromptCraftEngine.nextVariationSeed("music_offline", prompt)
    ): MusicScoreResult {
        val rng = SeededRng(seed)
        val low = prompt.lowercase()
        val scale = when {
            "cyber" in low || "neon" in low || "synth" in low -> SCALES[if (rng.nextInt(2) == 0) 0 else 5]
            "horror" in low || "dark" in low || "gelap" in low -> SCALES[if (rng.nextInt(2) == 0) 2 else 5]
            "japan" in low || "samurai" in low || "asia" in low -> SCALES[7]
            "ambient" in low || "calm" in low || "tenang" in low -> SCALES[if (rng.nextInt(2) == 0) 1 else 3]
            "happy" in low || "ceria" in low || "bright" in low -> SCALES[4]
            else -> rng.pick(SCALES)
        }
        val bpm = when {
            "fast" in low || "race" in low || "action" in low || "balap" in low -> 128 + rng.nextInt(36)
            "calm" in low || "ambient" in low || "sleep" in low || "tenang" in low -> 72 + rng.nextInt(26)
            else -> 92 + rng.nextInt(44)
        }.coerceIn(60, 180)

        val root = ROOT_MIDI[scale.name] ?: 60
        val noteCount = 12 + rng.nextInt(5)
        var stepIdx = rng.nextInt(scale.intervals.size)
        val freqs = mutableListOf<Double>()
        val abcNotes = mutableListOf<String>()

        for (i in 0 until noteCount) {
            if (i > 0) {
                val leap = when (rng.nextInt(5)) {
                    0 -> -2
                    1 -> -1
                    2 -> 1
                    3 -> 2
                    else -> 0
                }
                stepIdx = (stepIdx + leap).coerceIn(0, scale.intervals.size * 2 - 1)
            }
            val octShift = stepIdx / scale.intervals.size
            val deg = stepIdx % scale.intervals.size
            val midi = (root + scale.intervals[deg] + octShift * 12).coerceIn(50, 81)
            val hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
            freqs.add((kotlin.math.round(hz * 100.0) / 100.0).coerceIn(130.0, 1047.0))
            val nName = NOTE_NAMES[midi % 12]
            abcNotes.add(if (midi >= 72) nName.lowercase() else nName)
        }

        val barText = abcNotes.chunked(4).joinToString(" | ") { it.joinToString(" ") }
        val chordList = scale.chords.toMutableList()
        for (i in chordList.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = chordList[i]
            chordList[i] = chordList[j]
            chordList[j] = tmp
        }
        val chordText = chordList.joinToString(" - ")
        val titleBase = prompt.trim().take(22).ifBlank { rng.pick(MOOD_ADJECTIVES) }
        val mood = rng.pick(MOOD_ADJECTIVES)

        val abc = """
            X:1
            T:$titleBase
            M:4/4
            L:1/8
            Q:1/4=$bpm
            K:${scale.abcKey}
            $barText |]
        """.trimIndent()

        return MusicScoreResult(
            title = titleBase,
            key = scale.name,
            bpm = bpm,
            mood = mood,
            chords = chordText,
            abcNotation = abc,
            notesHz = freqs
        )
    }

    // --- 5. Offline Playable HTML5 Canvas 2D Game Generator (Zero External Assets) ---

    fun buildProceduralGameHtml(
        genre: GameGenre,
        prompt: String,
        seed: Long = PromptCraftEngine.nextVariationSeed("game_offline", prompt)
    ): String {
        val rng = SeededRng(seed)
        val (bgHex, primaryHex, accentHex) = rng.pick(GAME_PALETTES)
        val rawTitle = prompt.trim().take(24).ifBlank { "${genre.label} Pulse" }
        val safeTitle = rawTitle
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val safeKey = "forge_best_${genre.id}_${abs(seed % 100000L)}"
        val speedScale = "%.2f".format(java.util.Locale.US, 0.90 + rng.nextDouble() * 0.45)
        val spawnBase = "%.2f".format(java.util.Locale.US, 0.72 + rng.nextDouble() * 0.42)
        val modeTag = genre.id

        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
<title>$safeTitle</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0;-webkit-tap-highlight-color:transparent;user-select:none}
  html,body{width:100%;height:100%;overflow:hidden;background:$bgHex;color:#F8FAFC;font-family:system-ui,-apple-system,sans-serif}
  canvas{display:block;width:100%;height:100%;touch-action:none}
  .hud{position:fixed;inset:0;pointer-events:none;display:flex;flex-direction:column;justify-content:space-between;padding:14px}
  .row{display:flex;justify-content:space-between;align-items:center;gap:8px}
  .pill{background:rgba(15,23,42,.72);border:1px solid rgba(255,255,255,.14);border-radius:999px;padding:6px 12px;font-size:13px;font-variant-numeric:tabular-nums}
  .icon-btn{pointer-events:auto;min-width:44px;min-height:44px;border-radius:12px;border:1px solid rgba(255,255,255,.18);background:rgba(15,23,42,.78);color:#F8FAFC;font-size:15px;font-weight:600}
  .overlay{position:fixed;inset:0;display:flex;align-items:center;justify-content:center;background:rgba(5,8,14,.74);padding:20px}
  .card{width:min(340px,100%);background:rgba(17,24,39,.94);border:1px solid rgba(255,255,255,.14);border-radius:20px;padding:24px;text-align:center}
  h1{font-size:24px;letter-spacing:.3px;color:$primaryHex;margin-bottom:6px}
  p{font-size:13px;color:#CBD5E1;margin-bottom:18px;line-height:1.45}
  .cta{width:100%;min-height:48px;border:none;border-radius:14px;background:$primaryHex;color:#061018;font-weight:700;font-size:15px;letter-spacing:.4px}
  .hidden{display:none}
</style>
</head>
<body>
<canvas id="c"></canvas>
<div class="hud">
  <div class="row">
    <div class="pill">SCORE <b id="score">0</b> · BEST <b id="best">0</b></div>
    <div style="display:flex;gap:6px">
      <div class="pill" id="lives">♥♥♥</div>
      <button class="icon-btn" id="muteBtn" aria-label="Toggle sound">♪</button>
      <button class="icon-btn" id="pauseBtn" aria-label="Pause">❚❚</button>
    </div>
  </div>
  <div class="row" style="justify-content:center">
    <div class="pill" id="hint">${genre.label} · Drag or Keys</div>
  </div>
</div>
<div class="overlay" id="titleOverlay">
  <div class="card">
    <h1>$safeTitle</h1>
    <p>${genre.label} Edition · Drag anywhere to steer, tap for burst. Survive & stack combos.</p>
    <button class="cta" id="startBtn">Play</button>
  </div>
</div>
<div class="overlay hidden" id="endOverlay">
  <div class="card">
    <h1 id="endTitle">Game Over</h1>
    <p id="endStats">Score 0 · Best 0</p>
    <button class="cta" id="retryBtn">Play Again</button>
  </div>
</div>
<script>
(()=>{
  const MODE="$modeTag",SPEED_K=$speedScale,SPAWN_K=$spawnBase,BEST_KEY="$safeKey";
  const BG="$bgHex",PRIMARY="$primaryHex",ACCENT="$accentHex";
  const cv=document.getElementById("c"),ctx=cv.getContext("2d");
  const scoreEl=document.getElementById("score"),bestEl=document.getElementById("best"),livesEl=document.getElementById("lives");
  const titleOv=document.getElementById("titleOverlay"),endOv=document.getElementById("endOverlay"),endStats=document.getElementById("endStats");
  let w=360,h=640,dpr=1,state="title",score=0,best=Number(localStorage.getItem(BEST_KEY)||0),lives=3,muted=false;
  let px=180,py=500,vx=0,vy=0,targetX=180,targetY=500,dragging=false,combo=0,hitstop=0,shake=0,spawnT=0,shotT=0,elapsed=0;
  let entities=[],particles=[],bullets=[],stars=[];
  const keys={};
  let audioCtx=null;

  function beep(freq,dur,type){
    if(muted)return;
    try{
      if(!audioCtx)audioCtx=new (window.AudioContext||window.webkitAudioContext)();
      if(audioCtx.state==="suspended")audioCtx.resume();
      const o=audioCtx.createOscillator(),g=audioCtx.createGain();
      o.type=type||"triangle";o.frequency.value=freq;
      g.gain.setValueAtTime(0.08,audioCtx.currentTime);
      g.gain.exponentialRampToValueAtTime(0.001,audioCtx.currentTime+dur);
      o.connect(g);g.connect(audioCtx.destination);o.start();o.stop(audioCtx.currentTime+dur);
    }catch(_){}
  }

  function resize(){
    dpr=Math.min(window.devicePixelRatio||1,2);
    w=window.innerWidth;h=window.innerHeight;
    cv.width=Math.floor(w*dpr);cv.height=Math.floor(h*dpr);
    ctx.setTransform(dpr,0,0,dpr,0,0);
    if(stars.length===0){
      for(let i=0;i<36;i++)stars.push({x:Math.random()*w,y:Math.random()*h,s:1+Math.random()*2,v:22+Math.random()*55});
    }
  }
  resize();
  window.addEventListener("resize",resize);
  window.addEventListener("blur",()=>{Object.keys(keys).forEach(k=>keys[k]=false);dragging=false;});
  bestEl.textContent=best;

  function burst(x,y,col,n){
    for(let i=0;i<n && particles.length<90;i++){
      const a=Math.random()*Math.PI*2,sp=40+Math.random()*190;
      particles.push({x,y,vx:Math.cos(a)*sp,vy:Math.sin(a)*sp,life:0.35+Math.random()*0.3,col,r:2+Math.random()*3});
    }
  }

  function reset(){
    score=0;lives=3;combo=0;hitstop=0;shake=0;spawnT=0;shotT=0;elapsed=0;
    entities=[];particles=[];bullets=[];
    px=w*0.5;py=MODE==="platformer"?h*0.72:h*0.78;
    targetX=px;targetY=py;vx=0;vy=0;
    scoreEl.textContent="0";livesEl.textContent="♥♥♥";
    titleOv.classList.add("hidden");endOv.classList.add("hidden");
    state="playing";
    beep(440,0.09,"sine");
  }

  function endGame(){
    state="over";
    if(score>best){best=score;localStorage.setItem(BEST_KEY,String(best));}
    bestEl.textContent=best;
    endStats.textContent="Score "+score+" · Best "+best;
    endOv.classList.remove("hidden");
    beep(150,0.28,"sawtooth");
  }

  function spawn(){
    const isOrb=Math.random()<(MODE==="shooter"?0.28:0.42);
    const r=isOrb?12:14+Math.random()*12;
    const x=MODE==="racing"?(w*0.18+Math.random()*w*0.64):(r+Math.random()*(w-r*2));
    const speed=(130+elapsed*5.5+Math.random()*65)*SPEED_K;
    entities.push({x,y:-r*2,vx:(MODE==="rpg"?(Math.random()-0.5)*70:0),vy:speed,r,kind:isOrb?"orb":"hazard",rot:Math.random()*6.28});
  }

  function pointerMove(cx,cy){targetX=cx;targetY=MODE==="racing"?h*0.80:Math.max(h*0.2,Math.min(h*0.88,cy));}
  cv.addEventListener("pointerdown",e=>{dragging=true;pointerMove(e.clientX,e.clientY);if(state==="playing"&&(MODE==="platformer"||MODE==="puzzle"))vy=-390;});
  cv.addEventListener("pointermove",e=>{if(dragging)pointerMove(e.clientX,e.clientY);});
  window.addEventListener("pointerup",()=>dragging=false);
  window.addEventListener("keydown",e=>{keys[e.code]=true;if(e.code==="Space"&&state==="playing"&&(MODE==="platformer"||MODE==="puzzle"))vy=-410;if(e.code==="Enter"&&state!=="playing")reset();if(e.code==="Escape"&&state==="playing")state="paused";else if(e.code==="Escape"&&state==="paused")state="playing";});
  window.addEventListener("keyup",e=>keys[e.code]=false);
  document.getElementById("startBtn").onclick=reset;
  document.getElementById("retryBtn").onclick=reset;
  document.getElementById("muteBtn").onclick=e=>{muted=!muted;e.target.textContent=muted?"×":"♪";};
  document.getElementById("pauseBtn").onclick=()=>{if(state==="playing")state="paused";else if(state==="paused")state="playing";};

  let last=performance.now();
  function frame(now){
    const rawDt=(now-last)/1000;last=now;
    const dt=Math.min(Math.max(rawDt,0.001),0.05);
    requestAnimationFrame(frame);

    if(hitstop>0){hitstop-=dt;render();return;}
    if(state==="playing"){
      elapsed+=dt;
      const moveSp=310*SPEED_K;
      if(keys.ArrowLeft||keys.KeyA)targetX-=moveSp*dt;
      if(keys.ArrowRight||keys.KeyD)targetX+=moveSp*dt;
      if((keys.ArrowUp||keys.KeyW)&&MODE!=="racing")targetY-=moveSp*dt;
      if((keys.ArrowDown||keys.KeyS)&&MODE!=="racing")targetY+=moveSp*dt;
      targetX=Math.max(22,Math.min(w-22,targetX));
      px+=(targetX-px)*Math.min(1,dt*14);

      if(MODE==="platformer"){
        vy+=880*dt;py+=vy*dt;
        const floor=h*0.76;
        if(py>floor){py=floor;vy=0;}
      }else{
        py+=(targetY-py)*Math.min(1,dt*12);
      }

      spawnT-=dt;
      if(spawnT<=0){spawn();spawnT=Math.max(0.24,SPAWN_K-elapsed*0.012);}

      if(MODE==="shooter"){
        shotT-=dt;
        if(shotT<=0){bullets.push({x:px,y:py-22,vy:-520});shotT=0.22;beep(680,0.04,"square");}
      }

      for(let i=bullets.length-1;i>=0;i--){
        const b=bullets[i];b.y+=b.vy*dt;
        if(b.y<-16)bullets.splice(i,1);
      }

      for(let i=entities.length-1;i>=0;i--){
        const e=entities[i];e.x+=e.vx*dt;e.y+=e.vy*dt;e.rot+=dt*2.4;
        if(e.x<e.r||e.x>w-e.r)e.vx*=-1;
        let dead=false;
        for(let j=bullets.length-1;j>=0;j--){
          const b=bullets[j],dx=b.x-e.x,dy=b.y-e.y,rr=e.r+6;
          if(dx*dx+dy*dy<rr*rr){
            bullets.splice(j,1);dead=true;score+=15;combo++;
            burst(e.x,e.y,ACCENT,10);beep(520+combo*12,0.05,"triangle");break;
          }
        }
        if(dead){entities.splice(i,1);scoreEl.textContent=score;continue;}
        const pdx=px-e.x,pdy=py-e.y,pr=e.r+18;
        if(pdx*pdx+pdy*pdy<pr*pr){
          entities.splice(i,1);
          if(e.kind==="orb"){
            combo++;score+=10+Math.min(combo*2,30);
            burst(e.x,e.y,PRIMARY,10);beep(480+Math.min(combo*30,360),0.08,"sine");
          }else{
            lives--;combo=0;hitstop=0.055;shake=9;
            burst(px,py,"#FB7185",16);beep(180,0.16,"sawtooth");
            livesEl.textContent="♥".repeat(Math.max(0,lives));
            if(lives<=0)endGame();
          }
          scoreEl.textContent=score;
          continue;
        }
        if(e.y>h+e.r*2)entities.splice(i,1);
      }
      for(let i=particles.length-1;i>=0;i--){
        const p=particles[i];p.x+=p.vx*dt;p.y+=p.vy*dt;p.life-=dt;
        if(p.life<=0)particles.splice(i,1);
      }
      shake=Math.max(0,shake-dt*34);
    }
    stars.forEach(s=>{s.y+=s.v*dt;if(s.y>h){s.y=-4;s.x=Math.random()*w;}});
    render();
  }

  function render(){
    ctx.save();
    if(shake>0.2)ctx.translate((Math.random()-0.5)*shake,(Math.random()-0.5)*shake);
    ctx.fillStyle=BG;ctx.fillRect(-16,-16,w+32,h+32);
    if(MODE==="racing"){
      ctx.fillStyle="rgba(255,255,255,.04)";
      ctx.fillRect(w*0.14,0,w*0.72,h);
      ctx.strokeStyle="rgba(255,255,255,.16)";
      ctx.setLineDash([22,22]);ctx.lineDashOffset=-elapsed*260*SPEED_K;
      ctx.beginPath();ctx.moveTo(w*0.5,0);ctx.lineTo(w*0.5,h);ctx.stroke();ctx.setLineDash([]);
    }
    ctx.fillStyle="rgba(255,255,255,.28)";
    stars.forEach(s=>ctx.fillRect(s.x,s.y,s.s,s.s));

    bullets.forEach(b=>{ctx.fillStyle=ACCENT;ctx.fillRect(b.x-2.5,b.y-8,5,14);});
    entities.forEach(e=>{
      ctx.save();ctx.translate(e.x,e.y);ctx.rotate(e.rot);
      if(e.kind==="orb"){
        ctx.fillStyle=ACCENT;ctx.beginPath();ctx.arc(0,0,e.r,0,Math.PI*2);ctx.fill();
        ctx.fillStyle="#FFFFFF";ctx.beginPath();ctx.arc(-e.r*0.28,-e.r*0.28,e.r*0.24,0,Math.PI*2);ctx.fill();
      }else{
        ctx.fillStyle="#F43F5E";ctx.fillRect(-e.r*0.85,-e.r*0.85,e.r*1.7,e.r*1.7);
      }
      ctx.restore();
    });
    particles.forEach(p=>{ctx.globalAlpha=Math.max(0,p.life);ctx.fillStyle=p.col;ctx.fillRect(p.x,p.y,p.r,p.r);});
    ctx.globalAlpha=1;

    ctx.save();ctx.translate(px,py);
    ctx.fillStyle=PRIMARY;
    ctx.beginPath();ctx.moveTo(0,-20);ctx.lineTo(16,16);ctx.lineTo(0,9);ctx.lineTo(-16,16);ctx.closePath();ctx.fill();
    ctx.restore();
    if(state==="paused"){
      ctx.fillStyle="rgba(5,8,14,0.52)";ctx.fillRect(0,0,w,h);
      ctx.fillStyle="#F8FAFC";ctx.font="700 26px system-ui,-apple-system,sans-serif";ctx.textAlign="center";
      ctx.fillText("PAUSED",w*0.5,h*0.5);
    }
    ctx.restore();
  }
  requestAnimationFrame(frame);
})();
</script>
</body>
</html>"""
    }
}
