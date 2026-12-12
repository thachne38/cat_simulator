package com.zendastudio.animalsimulator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-realism Botanical Farm Renderer:
 * 1. Normal-mapped, multi-octave procedural soil tile bitmaps (cached for locked 60 FPS):
 *    - DRY_UNTILLED: natural pale limestone-gray dry earth with mineral grit, micro-cracks & pebbles
 *    - TILLED_DRY: rich plowed chestnut loam with 3D sunlit furrow ridges & dark earth clods
 *    - PLANTED_DRY: fertile garden loam cradling crops
 *    - PLANTED_WET: deep moist espresso loam with glistening dampness in sunlit crests
 * 2. All 12 `FarmCrop` species hand-sculpted across 3 realistic botanical growth stages
 *    (zero cartoon green circles, zero text emojis!).
 */
object FarmBotanicalRenderer {

    enum class SoilVisualState {
        DRY_UNTILLED,
        TILLED_DRY,
        PLANTED_DRY,
        PLANTED_WET
    }

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    // Dedicated opaque gradient paint so translucent highlights/shadows never fade subsequent gradients!
    private val gradFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x521B1008, 0x241B1008, 0x001B1008),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // 2 natural tile variants per soil state so flush adjacent plots never look copy-pasted
    private val soilTileCache = HashMap<Int, Bitmap>(12)

    private fun getSoilTileBitmap(state: SoilVisualState, variant: Int): Bitmap {
        val key = state.ordinal * 4 + (variant and 1)
        soilTileCache[key]?.let { if (!it.isRecycled) return it }
        val bmp = synthesizeSoilTileBitmap(state, variant and 1)
        soilTileCache[key] = bmp
        return bmp
    }

    /**
     * Synthesizes a 176×128 normal-mapped realistic soil tile bitmap using multi-octave fBm
     * + sinusoidal plowed furrow heightfields + Lambertian top-left sunlight + pebble crumbs.
     */
    private fun synthesizeSoilTileBitmap(state: SoilVisualState, variant: Int): Bitmap {
        val w = 176
        val h = 128
        val seedBase = 3100 + state.ordinal * 419 + variant * 173
        val heightField = FloatArray(w * h)
        val pebbleMask = FloatArray(w * h)

        val isPlowed = state != SoilVisualState.DRY_UNTILLED
        val isWet = state == SoilVisualState.PLANTED_WET

        for (y in 0 until h) {
            val v = y.toFloat() / h
            for (x in 0 until w) {
                val u = x.toFloat() / w
                // Multi-scale earth undulation + soil clods + fine sand grit
                val macro = ProceduralNoise.fbmTileable(u, v, 4, 3, 3, seedBase)
                val clods = ProceduralNoise.fbmTileable(u, v, 14, 10, 2, seedBase + 53)
                val grit = ProceduralNoise.hash2D(x, y, seedBase + 97)

                var z = macro * 0.40f + clods * 0.42f + grit * 0.18f

                if (isPlowed) {
                    // 3 organic slightly-wavy raised plowed furrow mounds across the plot
                    val waveWarp = (macro - 0.5f) * 0.16f
                    val furrowPhase = (v * 3.0f + waveWarp) * 2f * PI.toFloat()
                    val furrow = (sin(furrowPhase - PI.toFloat() * 0.5f) * 0.5f + 0.5f)
                    // Soft fade near left/right plot margins so furrows end naturally inside bed
                    val edgeFadeX = (minOf(u, 1f - u) / 0.10f).coerceIn(0f, 1f)
                    val edgeFadeY = (minOf(v, 1f - v) / 0.08f).coerceIn(0f, 1f)
                    val furrowMask = edgeFadeX * edgeFadeY
                    val furrowAmp = if (state == SoilVisualState.TILLED_DRY) 0.82f else 0.62f
                    z = z * 0.55f + furrow * furrowAmp * furrowMask
                } else {
                    // Dry resting soil: subtle weathered cracks + fine surface pebbles
                    val crackNoise = abs(ProceduralNoise.fbmTileable(u, v, 6, 5, 3, seedBase + 211) - 0.5f)
                    if (crackNoise < 0.022f) {
                        z -= (0.022f - crackNoise) * 9.0f
                    }
                }

                // Scattered realistic pebbles / dry loam crumbs
                val peb = ProceduralNoise.smoothValueNoise(u * 28f, v * 20f, 28, 20, seedBase + 317)
                if (peb > 0.86f) {
                    val pAmt = (peb - 0.86f) / 0.14f
                    z += pAmt * 0.24f
                    pebbleMask[y * w + x] = pAmt
                }
                heightField[y * w + x] = z
            }
        }

        val pixels = IntArray(w * h)
        // Top-left warm sunlit light direction (matches park_grass_tile.png & farm buildings!)
        val lx = -0.52f
        val ly = -0.68f
        val lz = 0.52f

        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0)
            val yp = (y + 1).coerceAtMost(h - 1)
            val edgeDistY = minOf(y, h - 1 - y)
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(w - 1)
                val edgeDistX = minOf(x, w - 1 - x)

                val idx = y * w + x
                val hVal = heightField[idx]
                val dx = (heightField[y * w + xp] - heightField[y * w + xm]) * 3.8f
                val dy = (heightField[yp * w + x] - heightField[ym * w + x]) * 3.8f
                val invLen = 1f / sqrt(dx * dx + dy * dy + 1f)
                val nx = -dx * invLen
                val ny = -dy * invLen
                val nz = invLen

                val diffuse = (nx * lx + ny * ly + nz * lz).coerceIn(0f, 1f)
                // Ambient occlusion inside deep furrow valleys & recessed tile edges
                val valleyAo = (0.68f + hVal * 0.42f).coerceIn(0.62f, 1.15f)
                val rimDist = minOf(edgeDistX, edgeDistY)
                val borderAo = if (rimDist < 6) 0.78f + (rimDist / 6f) * 0.22f else 1f
                val light = (0.58f + diffuse * 0.66f) * valleyAo * borderAo

                val peb = pebbleMask[idx]
                var r: Float
                var g: Float
                var b: Float
                when (state) {
                    SoilVisualState.DRY_UNTILLED -> {
                        // Authentic sunlit pale ash-gray / dry sandy-white resting earth!
                        r = 218f * light + peb * 18f
                        g = 221f * light + peb * 16f
                        b = 214f * light + peb * 14f
                    }
                    SoilVisualState.TILLED_DRY -> {
                        // Rich freshly-plowed warm chestnut garden loam!
                        r = 148f * light + peb * 28f
                        g = 98f * light + peb * 18f
                        b = 62f * light + peb * 12f
                    }
                    SoilVisualState.PLANTED_DRY -> {
                        // Deep fertile humus brown earth!
                        r = 128f * light + peb * 18f
                        g = 82f * light + peb * 12f
                        b = 49f * light + peb * 8f
                    }
                    SoilVisualState.PLANTED_WET -> {
                        // Moist dark espresso earth with subtle glistening wet specular reflection!
                        val spec = (diffuse * diffuse * diffuse * diffuse) * 28f
                        r = 86f * light + spec * 0.95f
                        g = 52f * light + spec * 0.92f
                        b = 31f * light + spec * 1.05f
                    }
                }

                // Subtle rounded outer corner alpha so flush tiles meet cleanly with soft earth seam
                var alpha = 255
                if (edgeDistX == 0 && edgeDistY == 0) alpha = 0
                else if (edgeDistX + edgeDistY <= 2) alpha = 155

                pixels[idx] = Color.argb(
                    alpha,
                    r.toInt().coerceIn(0, 255),
                    g.toInt().coerceIn(0, 255),
                    b.toInt().coerceIn(0, 255)
                )
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Draws a weathered natural timber & stone border framing an unlocked 3×2 rectangular plot zone
     * so the soil beds sit organically embedded into the lush grass meadow.
     */
    fun drawUnlockedZoneBorder(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        scale: Float
    ) {
        val pad = 3.5f * scale
        // Soft ground ambient occlusion shadow into surrounding meadow grass
        fill.color = 0x421D2816
        canvas.drawRoundRect(left - pad * 0.6f, top + pad * 0.3f, right + pad * 1.1f, bottom + pad * 1.5f, 8f * scale, 8f * scale, fill)

        // Weathered rustic garden timber curb (textured oak/walnut wood)
        gradFill.shader = RealisticMaterialEngine.shaderFor(RealisticMaterialEngine.MaterialKind.WALNUT_WOOD)
        canvas.drawRoundRect(left - pad, top - pad, right + pad, bottom + pad, 6f * scale, 6f * scale, gradFill)
        gradFill.shader = null

        // Sunlit upper-left bevel highlight + deep lower-right edge shade
        stroke.strokeWidth = 2.0f * scale
        stroke.color = 0x55EED9BE
        canvas.drawLine(left - pad + 4f * scale, top - pad + 1f * scale, right + pad - 4f * scale, top - pad + 1f * scale, stroke)
        canvas.drawLine(left - pad + 1f * scale, top - pad + 4f * scale, left - pad + 1f * scale, bottom + pad - 4f * scale, stroke)
        stroke.color = 0x662B1A0E
        canvas.drawLine(left - pad + 4f * scale, bottom + pad - 1f * scale, right + pad - 4f * scale, bottom + pad - 1f * scale, stroke)
        canvas.drawLine(right + pad - 1f * scale, top - pad + 4f * scale, right + pad - 1f * scale, bottom + pad - 4f * scale, stroke)

        // Subtle dark soil trench inside curb
        fill.color = 0x883A2718.toInt()
        canvas.drawRoundRect(left + 1f * scale, top + 1f * scale, right - 1f * scale, bottom - 1f * scale, 4f * scale, 4f * scale, fill)

        // Tiny mossy grass tufts tucking organically along outer corners so the bed belongs in the meadow
        val tufts = arrayOf(
            left - pad to top + 12f * scale,
            right + pad to top + 18f * scale,
            left + 22f * scale to bottom + pad,
            right - 26f * scale to bottom + pad
        )
        for ((idx, pt) in tufts.withIndex()) {
            val tx = pt.first
            val ty = pt.second
            fill.color = if (idx % 2 == 0) 0xFF4F7D38.toInt() else 0xFF639445.toInt()
            canvas.drawCircle(tx, ty, 3.6f * scale, fill)
            fill.color = 0xFF7CAD52.toInt()
            canvas.drawCircle(tx + 2.5f * scale, ty - 1.5f * scale, 2.4f * scale, fill)
        }
    }

    /**
     * Draws one realistic normal-lit rectangular soil tile.
     */
    fun drawSoilTile(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        plotIndex: Int,
        state: SoilVisualState,
        scale: Float
    ) {
        val bmp = getSoilTileBitmap(state, plotIndex % 2)
        rect.set(left, top, right, bottom)
        canvas.drawBitmap(bmp, null, rect, bmpPaint)

        // Crisp subtle recessed earth seam between flush adjacent tiles
        stroke.strokeWidth = (1.3f * scale).coerceAtLeast(0.8f)
        stroke.color = when (state) {
            SoilVisualState.DRY_UNTILLED -> 0x668C9892
            SoilVisualState.TILLED_DRY -> 0x773D2411
            SoilVisualState.PLANTED_DRY -> 0x77341E0E
            SoilVisualState.PLANTED_WET -> 0x881F1007.toInt()
        }
        canvas.drawRoundRect(rect, 2.5f * scale, 2.5f * scale, stroke)
    }

    /**
     * Draws 4 staggered, organically swaying realistic botanical crop clusters on a planted plot
     * (zero cartoon circles, zero emoji text!).
     */
    fun drawPlantedCrops(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plotIndex: Int,
        crop: FarmCrop,
        stage: Int, // 0 = sprout, 1 = growing lush plant, 2 = ripe harvest-ready!
        watered: Boolean,
        ready: Boolean,
        scale: Float,
        nowMs: Long
    ) {
        val tSec = nowMs / 1000f
        // 4 natural staggered positions arranged neatly along the soil furrows
        val spots = arrayOf(
            Triple(-27f, -11f, 0.94f),
            Triple(23f, -13f, 0.98f),
            Triple(-21f, 14f, 1.03f),
            Triple(27f, 12f, 0.96f)
        )

        for ((idx, spot) in spots.withIndex()) {
            val seed = plotIndex * 17 + idx * 31
            val jitterX = (ProceduralNoise.hash2D(seed, 1) - 0.5f) * 6f
            val jitterY = (ProceduralNoise.hash2D(seed, 2) - 0.5f) * 4f
            val px = cx + (spot.first + jitterX) * scale
            val py = cy + (spot.second + jitterY) * scale
            val ps = scale * spot.third
            val sway = sin(tSec * 2.15f + seed * 0.7f) * (if (stage == 0) 0.9f else 2.2f) * ps

            when (stage) {
                0 -> drawStage0Sprout(canvas, px, py, crop, ps, sway)
                1 -> drawStage1Growing(canvas, px, py, crop, ps, sway)
                else -> drawStage2Ripe(canvas, px, py, crop, ps, sway, tSec, seed)
            }
        }

        // Glistening morning-dew moisture droplets on watered growing crops (replaces emoji "💧")
        if (watered && !ready) {
            for (d in 0..3) {
                val dx = cx + (-28f + d * 18f) * scale
                val dy = cy + (if (d % 2 == 0) -14f else 6f) * scale
                val shimmer = 0.65f + 0.35f * sin(tSec * 3.8f + d * 1.4f)
                fill.color = Color.argb((190 * shimmer).toInt(), 168, 232, 255)
                canvas.drawCircle(dx, dy, 2.5f * scale, fill)
                fill.color = Color.argb((235 * shimmer).toInt(), 255, 255, 255)
                canvas.drawCircle(dx - 0.7f * scale, dy - 0.7f * scale, 1.0f * scale, fill)
            }
        }

        // Soft sunlit harvest motes gently rising from ripe produce
        if (ready) {
            for (m in 0..2) {
                val phase = ((tSec * 0.55f + plotIndex * 0.23f + m * 0.33f) % 1f)
                val mx = cx + (-22f + m * 22f + sin(tSec * 2.5f + m).toFloat() * 4f) * scale
                val my = cy - (10f + phase * 26f) * scale
                val a = (sin(phase * PI.toFloat()) * 210f).toInt().coerceIn(0, 255)
                fill.color = Color.argb(a, 255, 245, 170)
                canvas.drawCircle(mx, my, (1.8f + (1f - phase) * 1.3f) * scale, fill)
            }
        }
    }

    // =========================================================================
    //  STAGE 0: TENDER BOTANICAL SPROUTS EMERGING FROM SOIL MOUNDS
    // =========================================================================

    private fun drawStage0Sprout(
        canvas: Canvas,
        x: Float,
        y: Float,
        crop: FarmCrop,
        s: Float,
        sway: Float
    ) {
        // Tiny mounded dark earth ring where sprout pushed through
        drawPlantShadow(canvas, x, y + 1.5f * s, 9f * s, 4f * s)
        fill.color = 0xFF4B2B15.toInt()
        canvas.drawOval(x - 6.5f * s, y - 2.2f * s, x + 6.5f * s, y + 2.8f * s, fill)

        val isGrassLike = crop == FarmCrop.CAT_GRASS || crop == FarmCrop.OATS || crop == FarmCrop.CORN || crop == FarmCrop.TULIP
        if (isGrassLike) {
            // 3 delicate tapered grass/grain shoots curving softly
            for (k in -1..1) {
                val tipX = x + k * 5.2f * s + sway * 0.9f
                val tipY = y - (11f + (1 - abs(k)) * 3.5f) * s
                drawCurvedBlade(canvas, x + k * 1.5f * s, y, tipX, tipY, 2.2f * s, if (k == 0) 0xFF7CB342.toInt() else 0xFF558B2F.toInt())
            }
        } else {
            // Arched tender stem + twin sunlit cotyledon leaves with delicate midrib
            stroke.color = 0xFF558B2F.toInt()
            stroke.strokeWidth = 1.9f * s
            path.reset()
            path.moveTo(x, y)
            path.quadTo(x + sway * 0.3f, y - 6f * s, x + sway * 0.7f, y - 9.5f * s)
            canvas.drawPath(path, stroke)

            val topX = x + sway * 0.7f
            val topY = y - 9.5f * s
            drawVeinedLeaf(canvas, topX, topY, -34f, 8.2f * s, 4.4f * s, 0xFF689F38.toInt(), 0xFF9CCC65.toInt())
            drawVeinedLeaf(canvas, topX, topY, 34f, 8.6f * s, 4.5f * s, 0xFF7CB342.toInt(), 0xFFAED581.toInt())
        }
    }

    // =========================================================================
    //  STAGE 1: SPECIES-SPECIFIC YOUNG LEAFY FOLIAGE & EARLY BUDS
    // =========================================================================

    private fun drawStage1Growing(
        canvas: Canvas,
        x: Float,
        y: Float,
        crop: FarmCrop,
        s: Float,
        sway: Float
    ) {
        drawPlantShadow(canvas, x + 2f * s, y + 2f * s, 14f * s, 6f * s)
        when (crop) {
            FarmCrop.CAT_GRASS, FarmCrop.OATS -> {
                val blades = 7
                for (i in 0 until blades) {
                    val norm = (i / (blades - 1f)) * 2f - 1f
                    val tipX = x + norm * 14f * s + sway * (0.9f + abs(norm) * 0.4f)
                    val tipY = y - (18f - abs(norm) * 5f) * s
                    val col = if (i % 2 == 0) 0xFF4F8A32.toInt() else 0xFF78B243.toInt()
                    drawCurvedBlade(canvas, x + norm * 3f * s, y, tipX, tipY, 2.7f * s, col)
                }
            }
            FarmCrop.CORN -> {
                // Sturdy young maize stalk with 4 arching ribbon leaves
                stroke.color = 0xFF558B2F.toInt()
                stroke.strokeWidth = 3.4f * s
                canvas.drawLine(x, y, x + sway * 0.6f, y - 20f * s, stroke)
                drawVeinedLeaf(canvas, x, y - 8f * s, -48f + sway, 15f * s, 4.5f * s, 0xFF3E7A28.toInt(), 0xFF6BA642.toInt())
                drawVeinedLeaf(canvas, x, y - 9f * s, 48f + sway, 15f * s, 4.5f * s, 0xFF4A8C31.toInt(), 0xFF7AB84D.toInt())
                drawVeinedLeaf(canvas, x + sway * 0.4f, y - 16f * s, -24f + sway, 13f * s, 4f * s, 0xFF5A9C3A.toInt(), 0xFF8CC95B.toInt())
                drawVeinedLeaf(canvas, x + sway * 0.4f, y - 16f * s, 26f + sway, 13f * s, 4f * s, 0xFF63A640.toInt(), 0xFF96D164.toInt())
            }
            FarmCrop.CARROT -> {
                // Feathery carrot tops spreading cleanly from soil crown
                for (k in -2..2) {
                    val ang = k * 24f + sway * 2f
                    drawVeinedLeaf(canvas, x, y - 2f * s, ang, (14f - abs(k) * 1.5f) * s, 4.2f * s, 0xFF2E6B27.toInt(), 0xFF62A844.toInt())
                }
            }
            FarmCrop.SUNFLOWER, FarmCrop.TULIP, FarmCrop.GARDEN_ROSE -> {
                // Leafy garden stem with a peeking colored bud!
                stroke.color = 0xFF3E7B2C.toInt()
                stroke.strokeWidth = 2.6f * s
                canvas.drawLine(x, y, x + sway * 0.7f, y - 19f * s, stroke)
                drawVeinedLeaf(canvas, x, y - 7f * s, -45f, 11f * s, 5.5f * s, 0xFF366F28.toInt(), 0xFF5D9B41.toInt())
                drawVeinedLeaf(canvas, x, y - 8f * s, 45f, 11f * s, 5.5f * s, 0xFF3F7E2E.toInt(), 0xFF69A84B.toInt())
                val budCol = when (crop) {
                    FarmCrop.SUNFLOWER -> 0xFF7CB342.toInt()
                    FarmCrop.TULIP -> 0xFFEC7084.toInt()
                    else -> 0xFFD33B4E.toInt()
                }
                fill.color = budCol
                canvas.drawOval(x + sway * 0.7f - 3.6f * s, y - 24f * s, x + sway * 0.7f + 3.6f * s, y - 17f * s, fill)
                fill.color = 0xFF4CAF50.toInt()
                canvas.drawArc(x + sway * 0.7f - 4.0f * s, y - 22f * s, x + sway * 0.7f + 4.0f * s, y - 16f * s, 0f, 180f, true, fill)
            }
            else -> {
                // Broad veined bush/vine foliage (Pumpkin, Tomato, Strawberry, Sweet Potato, Royal Catnip)
                val leafBase = if (crop == FarmCrop.ROYAL_CATNIP) 0xFF4E8C74.toInt() else 0xFF2F6F28.toInt()
                val leafHi = if (crop == FarmCrop.ROYAL_CATNIP) 0xFF83C2AA.toInt() else 0xFF61A645.toInt()
                drawVeinedLeaf(canvas, x - 3f * s, y - 3f * s, -52f + sway, 13f * s, 6.8f * s, leafBase, leafHi)
                drawVeinedLeaf(canvas, x + 3f * s, y - 3f * s, 52f + sway, 13f * s, 6.8f * s, leafBase, leafHi)
                drawVeinedLeaf(canvas, x, y - 6f * s, -16f + sway, 14f * s, 6.8f * s, leafBase, leafHi)
                drawVeinedLeaf(canvas, x, y - 6f * s, 18f + sway, 14f * s, 6.8f * s, leafBase, leafHi)
                if (crop == FarmCrop.STRAWBERRY || crop == FarmCrop.TOMATO) {
                    // Tiny white/yellow garden blossoms signaling incoming fruit!
                    fill.color = if (crop == FarmCrop.TOMATO) 0xFFFFEB3B.toInt() else 0xFFFFFBF2.toInt()
                    canvas.drawCircle(x - 5f * s + sway * 0.5f, y - 13f * s, 2.3f * s, fill)
                    canvas.drawCircle(x + 6f * s + sway * 0.5f, y - 11f * s, 2.1f * s, fill)
                }
            }
        }
    }

    // =========================================================================
    //  STAGE 2: ALL 12 HARVEST-READY REALISTIC BOTANICAL CROPS!
    // =========================================================================

    private fun drawStage2Ripe(
        canvas: Canvas,
        x: Float,
        y: Float,
        crop: FarmCrop,
        s: Float,
        sway: Float,
        tSec: Float,
        seed: Int
    ) {
        drawPlantShadow(canvas, x + 2.5f * s, y + 2.5f * s, 16.5f * s, 7.2f * s)

        when (crop) {
            FarmCrop.CARROT -> {
                // Lush feathery carrot tops swaying in back
                for (k in -2..2) {
                    drawVeinedLeaf(canvas, x, y - 6f * s, k * 22f + sway * 1.6f, (16.5f - abs(k) * 1.4f) * s, 4.4f * s, 0xFF2D6B26.toInt(), 0xFF68B048.toInt())
                }
                // Plump ribbed sunlit orange carrot crown peeking right out of the dark earth!
                path.reset()
                path.moveTo(x - 7.5f * s, y - 7f * s)
                path.quadTo(x, y - 10.5f * s, x + 7.5f * s, y - 7f * s)
                path.quadTo(x + 6.0f * s, y + 2.5f * s, x, y + 5.5f * s)
                path.quadTo(x - 6.0f * s, y + 2.5f * s, x - 7.5f * s, y - 7f * s)
                path.close()
                gradFill.shader = LinearGradient(x - 7f * s, y - 8f * s, x + 7f * s, y + 4f * s, 0xFFFF9838.toInt(), 0xFFC9470C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(path, gradFill)
                gradFill.shader = null
                // Subtle horizontal carrot root grooves & specular sheen
                stroke.color = 0x558A2C06
                stroke.strokeWidth = 1.0f * s
                canvas.drawLine(x - 5.2f * s, y - 3.5f * s, x + 4.5f * s, y - 3.0f * s, stroke)
                canvas.drawLine(x - 3.8f * s, y + 0.5f * s, x + 3.2f * s, y + 0.8f * s, stroke)
                fill.color = 0x55FFE0B2
                canvas.drawOval(x - 5.2f * s, y - 7.2f * s, x - 1.2f * s, y - 2.0f * s, fill)
                // Front lush sprig
                drawVeinedLeaf(canvas, x, y - 8f * s, -12f + sway * 1.8f, 14f * s, 3.8f * s, 0xFF3B8532.toInt(), 0xFF81C756.toInt())
            }

            FarmCrop.CAT_GRASS -> {
                // Lush dense arching fountain of 11 realistic cat-grass blades
                val blades = 11
                for (i in 0 until blades) {
                    val norm = (i / (blades - 1f)) * 2f - 1f
                    val hMul = 1.0f - abs(norm) * 0.24f
                    val tipX = x + norm * 19f * s + sway * (1.2f + abs(norm) * 0.5f)
                    val tipY = y - 24f * hMul * s
                    val col = when (i % 3) {
                        0 -> 0xFF2F6F28.toInt()
                        1 -> 0xFF559B38.toInt()
                        else -> 0xFF83C64E.toInt()
                    }
                    drawCurvedBlade(canvas, x + norm * 4.5f * s, y + 1f * s, tipX, tipY, 3.0f * s, col)
                }
            }

            FarmCrop.SUNFLOWER -> {
                val headX = x + sway * 1.15f
                val headY = y - 25f * s
                // Sturdy leafy stalk
                stroke.color = 0xFF3E7A2A.toInt()
                stroke.strokeWidth = 3.2f * s
                path.reset()
                path.moveTo(x, y + 1f * s)
                path.quadTo(x + sway * 0.4f, y - 12f * s, headX, headY)
                canvas.drawPath(path, stroke)
                drawVeinedLeaf(canvas, x, y - 8f * s, -52f, 13f * s, 7f * s, 0xFF2F6B24.toInt(), 0xFF5EA13D.toInt())
                drawVeinedLeaf(canvas, x, y - 10f * s, 50f, 13f * s, 7f * s, 0xFF38792A.toInt(), 0xFF6CAE48.toInt())
                // Double-ring sunlit golden sunflower ray petals!
                val petals = 14
                for (p in 0 until petals) {
                    val ang = p * (360f / petals)
                    canvas.save()
                    canvas.translate(headX, headY)
                    canvas.rotate(ang)
                    fill.color = if (p % 2 == 0) 0xFFFFCA28.toInt() else 0xFFF5A615.toInt()
                    canvas.drawOval(-2.4f * s, -12.8f * s, 2.4f * s, -4.5f * s, fill)
                    canvas.restore()
                }
                // Textured spiral brown seed disk
                gradFill.shader = RadialGradient(headX - 2f * s, headY - 2f * s, 7f * s, 0xFF6D4226.toInt(), 0xFF3A1E0E.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(headX, headY, 6.2f * s, gradFill)
                gradFill.shader = null
                fill.color = 0x99FBC02D.toInt()
                for (d in 0..5) {
                    val a = d * 60.0 * PI / 180.0
                    canvas.drawCircle(headX + (cos(a) * 3.8f).toFloat() * s, headY + (sin(a) * 3.8f).toFloat() * s, 0.9f * s, fill)
                }
            }

            FarmCrop.OATS -> {
                // Graceful golden oat/wheat sheaf heavy with drooping sunlit grain ears
                for (k in -2..2) {
                    val baseX = x + k * 3.4f * s
                    val bend = k * 6.8f * s + sway * 1.4f
                    val topX = baseX + bend
                    val topY = y - (24f - abs(k) * 2.2f) * s
                    stroke.color = if (k % 2 == 0) 0xFFC59B3E.toInt() else 0xFF9F7E2F.toInt()
                    stroke.strokeWidth = 1.9f * s
                    path.reset()
                    path.moveTo(baseX, y + 1f * s)
                    path.quadTo(baseX + bend * 0.35f, y - 14f * s, topX, topY)
                    canvas.drawPath(path, stroke)
                    // Plump layered oat spikelets
                    for (g in 0..3) {
                        val t = g / 3.5f
                        val gx = topX - bend * 0.22f * t
                        val gy = topY + g * 2.8f * s
                        fill.color = if ((g + k) % 2 == 0) 0xFFF7D77E.toInt() else 0xFFD9A640.toInt()
                        canvas.drawOval(gx - 3.6f * s, gy - 1.6f * s, gx + 0.5f * s, gy + 1.6f * s, fill)
                        canvas.drawOval(gx - 0.5f * s, gy - 1.2f * s, gx + 3.6f * s, gy + 2.0f * s, fill)
                    }
                }
            }

            FarmCrop.CORN -> {
                // Tall leafy maize stalk + husked golden sweet corn cob + wispy silk tassel
                val topX = x + sway * 1.0f
                stroke.color = 0xFF4A822D.toInt()
                stroke.strokeWidth = 3.8f * s
                canvas.drawLine(x, y + 1f * s, topX, y - 26f * s, stroke)
                drawVeinedLeaf(canvas, x, y - 7f * s, -54f + sway, 17f * s, 5.2f * s, 0xFF336D23.toInt(), 0xFF60A13B.toInt())
                drawVeinedLeaf(canvas, x, y - 9f * s, 54f + sway, 17f * s, 5.2f * s, 0xFF3C7C29.toInt(), 0xFF6EAE46.toInt())
                drawVeinedLeaf(canvas, x + sway * 0.4f, y - 16f * s, -32f + sway, 15f * s, 4.6f * s, 0xFF458A30.toInt(), 0xFF7CBC52.toInt())
                // Plump golden corn cob tucked on stalk
                val cobX = x + 3.5f * s + sway * 0.6f
                val cobY = y - 16f * s
                gradFill.shader = LinearGradient(cobX - 4f * s, cobY - 8f * s, cobX + 5f * s, cobY + 4f * s, 0xFFFFEB6B.toInt(), 0xFFE39E18.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(cobX - 4.4f * s, cobY - 8.5f * s, cobX + 4.4f * s, cobY + 5.5f * s, gradFill)
                gradFill.shader = null
                // Crisp kernel row glint dots
                fill.color = 0xBBFFF9C4.toInt()
                for (r in -2..1) {
                    canvas.drawCircle(cobX - 1.4f * s, cobY + r * 2.6f * s, 0.9f * s, fill)
                    canvas.drawCircle(cobX + 1.4f * s, cobY + r * 2.6f * s, 0.9f * s, fill)
                }
                // Green husk clasping lower cob + golden silk tuft on top
                drawVeinedLeaf(canvas, cobX, cobY + 5f * s, -22f, 11f * s, 3.6f * s, 0xFF559B38.toInt(), 0xFF8BC34A.toInt())
                drawVeinedLeaf(canvas, cobX, cobY + 5f * s, 22f, 11f * s, 3.6f * s, 0xFF4C8E32.toInt(), 0xFF7CB342.toInt())
                stroke.color = 0xFFE6B84C.toInt()
                stroke.strokeWidth = 1.2f * s
                canvas.drawLine(cobX, cobY - 8f * s, cobX + 2.5f * s + sway * 0.5f, cobY - 12.5f * s, stroke)
                canvas.drawLine(cobX - 1f * s, cobY - 8f * s, cobX - 2.2f * s + sway * 0.5f, cobY - 12f * s, stroke)
            }

            FarmCrop.PUMPKIN -> {
                // Broad trailing scalloped pumpkin vine leaves
                drawVeinedLeaf(canvas, x - 6f * s, y - 3f * s, -62f + sway * 0.6f, 16f * s, 9f * s, 0xFF285F22.toInt(), 0xFF4F913A.toInt())
                drawVeinedLeaf(canvas, x + 7f * s, y - 4f * s, 56f + sway * 0.6f, 16f * s, 9f * s, 0xFF2E6B26.toInt(), 0xFF589C41.toInt())
                // Curled vine tendril
                stroke.color = 0xFF4F8E34.toInt()
                stroke.strokeWidth = 1.4f * s
                canvas.drawArc(x + 9f * s, y - 10f * s, x + 17f * s, y - 2f * s, 0f, 250f, false, stroke)
                // Multi-ribbed glossy sunlit pumpkin!
                val py = y - 6.5f * s
                gradFill.shader = RadialGradient(x - 4f * s, py - 4f * s, 14f * s, 0xFFFFA53B.toInt(), 0xFFB8460C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(x - 11.5f * s, py - 7.5f * s, x + 11.5f * s, py + 8.5f * s, gradFill)
                gradFill.shader = null
                // Pumpkin ribs shading
                stroke.color = 0x557A2906
                stroke.strokeWidth = 1.3f * s
                canvas.drawOval(x - 6.5f * s, py - 7.5f * s, x + 6.5f * s, py + 8.5f * s, stroke)
                canvas.drawLine(x, py - 7.5f * s, x, py + 8.5f * s, stroke)
                // Glossy sunlight sheen
                fill.color = 0x48FFF3D6
                canvas.drawOval(x - 7.5f * s, py - 5.2f * s, x - 2.5f * s, py - 0.5f * s, fill)
                // Gnarled woody stem
                stroke.color = 0xFF4E6B2B.toInt()
                stroke.strokeWidth = 2.8f * s
                path.reset()
                path.moveTo(x, py - 7f * s)
                path.quadTo(x + 1f * s, py - 12.5f * s, x + 4.5f * s, py - 12f * s)
                canvas.drawPath(path, stroke)
            }

            FarmCrop.TOMATO -> {
                // Slender wooden garden stake + bushy tomato foliage + glossy ruby tomato clusters
                stroke.color = 0xFF8D6542.toInt()
                stroke.strokeWidth = 2.6f * s
                canvas.drawLine(x + 2f * s, y + 1f * s, x + 2f * s, y - 24f * s, stroke)
                for (ang in listOf(-56f, -24f, 18f, 52f)) {
                    drawVeinedLeaf(canvas, x + sway * 0.4f, y - 10f * s, ang + sway, 14.5f * s, 6.2f * s, 0xFF2B6422.toInt(), 0xFF54993B.toInt())
                }
                val fruits = arrayOf(-6.5f to -11f, 5.5f to -14f, -1.5f to -6f, 7.5f to -7f)
                for ((fx, fy) in fruits) {
                    val tx = x + fx * s + sway * 0.6f
                    val ty = y + fy * s
                    gradFill.shader = RadialGradient(tx - 1.5f * s, ty - 1.5f * s, 5.5f * s, 0xFFFF5A47.toInt(), 0xFFB01815.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawCircle(tx, ty, 4.3f * s, gradFill)
                    gradFill.shader = null
                    fill.color = 0xAAFFFFFF.toInt()
                    canvas.drawCircle(tx - 1.4f * s, ty - 1.4f * s, 1.2f * s, fill)
                    // Tiny green star calyx on tomato crown
                    fill.color = 0xFF388E3C.toInt()
                    canvas.drawCircle(tx, ty - 3.6f * s, 1.3f * s, fill)
                }
            }

            FarmCrop.TULIP -> {
                // Blue-green waxy sword leaves cradling 2 silky cupped tulips
                drawCurvedBlade(canvas, x - 3f * s, y + 1f * s, x - 12f * s + sway, y - 19f * s, 4.2f * s, 0xFF3E8260.toInt())
                drawCurvedBlade(canvas, x + 3f * s, y + 1f * s, x + 12f * s + sway, y - 18f * s, 4.2f * s, 0xFF4E9470.toInt())
                val blooms = arrayOf(-4.5f to -20f, 5.2f to -23f)
                for ((idxB, bpt) in blooms.withIndex()) {
                    val bx = x + bpt.first * s + sway * 1.1f
                    val by = y + bpt.second * s
                    stroke.color = 0xFF47885D.toInt()
                    stroke.strokeWidth = 2.0f * s
                    canvas.drawLine(x + bpt.first * 0.3f * s, y, bx, by + 4f * s, stroke)
                    val outerCol = if (idxB == 0) 0xFFE94F6D.toInt() else 0xFFF3758B.toInt()
                    val innerCol = if (idxB == 0) 0xFFFFB4BE.toInt() else 0xFFFFD8CC.toInt()
                    // Overlapping cupped tulip petals
                    fill.color = outerCol
                    canvas.drawOval(bx - 5.5f * s, by - 5.5f * s, bx + 0.8f * s, by + 4.8f * s, fill)
                    canvas.drawOval(bx - 0.8f * s, by - 5.5f * s, bx + 5.5f * s, by + 4.8f * s, fill)
                    gradFill.shader = LinearGradient(bx, by - 6.5f * s, bx, by + 4.5f * s, innerCol, outerCol, Shader.TileMode.CLAMP)
                    canvas.drawOval(bx - 3.6f * s, by - 6.5f * s, bx + 3.6f * s, by + 4.8f * s, gradFill)
                    gradFill.shader = null
                }
            }

            FarmCrop.SWEET_POTATO -> {
                // Lush trailing purple-veined foliage + plump crimson-plum tubers peeking through loam
                for (ang in listOf(-60f, -22f, 20f, 58f)) {
                    drawVeinedLeaf(canvas, x, y - 7f * s, ang + sway, 14f * s, 7.2f * s, 0xFF336E2C.toInt(), 0xFF6BA848.toInt())
                }
                // Plump peeking sweet potato tubers
                gradFill.shader = LinearGradient(x - 10f * s, y - 5f * s, x + 8f * s, y + 5f * s, 0xFFB04A73.toInt(), 0xFF661E3B.toInt(), Shader.TileMode.CLAMP)
                canvas.save()
                canvas.rotate(-14f, x - 3f * s, y - 1f * s)
                canvas.drawOval(x - 11f * s, y - 5.5f * s, x + 5f * s, y + 3.5f * s, gradFill)
                canvas.restore()
                canvas.save()
                canvas.rotate(18f, x + 5f * s, y)
                canvas.drawOval(x - 2f * s, y - 4.2f * s, x + 10.5f * s, y + 4.2f * s, gradFill)
                canvas.restore()
                gradFill.shader = null
                fill.color = 0x44F8BBD0
                canvas.drawOval(x - 7f * s, y - 3.5f * s, x - 2f * s, y - 0.8f * s, fill)
            }

            FarmCrop.GARDEN_ROSE -> {
                // Lush dark emerald rose bush + 3 multi-layered velvet crimson & blush English roses
                for (ang in listOf(-66f, -34f, 0f, 34f, 66f)) {
                    drawVeinedLeaf(canvas, x, y - 9f * s, ang + sway * 0.8f, 15.5f * s, 6.8f * s, 0xFF1F5422.toInt(), 0xFF45873B.toInt())
                }
                val roses = arrayOf(Triple(-7f, -15f, 0xFFD32F48.toInt()), Triple(6.5f, -13f, 0xFFE84A67.toInt()), Triple(0f, -21f, 0xFFC61D3B.toInt()))
                for ((rx, ry, col) in roses) {
                    val bx = x + rx * s + sway * 0.9f
                    val by = y + ry * s
                    fill.color = col
                    canvas.drawCircle(bx, by, 5.4f * s, fill)
                    fill.color = RealisticMaterialEngine.blend(col, Color.WHITE, 0.32f)
                    canvas.drawCircle(bx - 0.8f * s, by - 0.8f * s, 3.6f * s, fill)
                    stroke.color = RealisticMaterialEngine.shadeWarm(col, 0.65f)
                    stroke.strokeWidth = 1.1f * s
                    canvas.drawArc(bx - 3.2f * s, by - 3.2f * s, bx + 3.2f * s, by + 3.2f * s, 20f, 240f, false, stroke)
                    canvas.drawArc(bx - 1.6f * s, by - 1.6f * s, bx + 1.6f * s, by + 1.6f * s, 160f, 220f, false, stroke)
                }
            }

            FarmCrop.STRAWBERRY -> {
                // Trifoliate serrated dark strawberry bush + white blossoms + ruby seeded strawberries!
                for (ang in listOf(-64f, -28f, 24f, 62f)) {
                    drawVeinedLeaf(canvas, x, y - 7f * s, ang + sway * 0.7f, 14.5f * s, 7.0f * s, 0xFF286324.toInt(), 0xFF569C3E.toInt())
                }
                // Tiny white blossom
                fill.color = Color.WHITE
                canvas.drawCircle(x + sway * 0.5f, y - 16f * s, 2.8f * s, fill)
                fill.color = 0xFFFFCA28.toInt()
                canvas.drawCircle(x + sway * 0.5f, y - 16f * s, 1.2f * s, fill)
                // Plump hanging ruby strawberries with tiny golden seeds
                val berries = arrayOf(-7.5f to -6.5f, 6.8f to -7.2f, 0.5f to -3.0f)
                for ((bxOff, byOff) in berries) {
                    val bx = x + bxOff * s + sway * 0.4f
                    val by = y + byOff * s
                    path.reset()
                    path.moveTo(bx - 4.0f * s, by - 2.5f * s)
                    path.quadTo(bx, by - 4.2f * s, bx + 4.0f * s, by - 2.5f * s)
                    path.quadTo(bx + 3.6f * s, by + 3.5f * s, bx, by + 5.2f * s)
                    path.quadTo(bx - 3.6f * s, by + 3.5f * s, bx - 4.0f * s, by - 2.5f * s)
                    path.close()
                    gradFill.shader = RadialGradient(bx - 1.2f * s, by - 1f * s, 6f * s, 0xFFFF4A5A.toInt(), 0xFFB01222.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawPath(path, gradFill)
                    gradFill.shader = null
                    fill.color = 0xCCFFE082.toInt()
                    canvas.drawCircle(bx - 1.3f * s, by + 0.2f * s, 0.7f * s, fill)
                    canvas.drawCircle(bx + 1.4f * s, by + 0.6f * s, 0.7f * s, fill)
                    canvas.drawCircle(bx, by + 2.4f * s, 0.7f * s, fill)
                    // Leafy green cap
                    fill.color = 0xFF3B8532.toInt()
                    canvas.drawOval(bx - 3.4f * s, by - 4.2f * s, bx + 3.4f * s, by - 1.4f * s, fill)
                }
            }

            FarmCrop.ROYAL_CATNIP -> {
                // Silvery-mint royal catnip foliage + vertical tiered lavender-violet flower spikes + soft golden shimmer
                for (ang in listOf(-60f, -26f, 24f, 60f)) {
                    drawVeinedLeaf(canvas, x, y - 7f * s, ang + sway * 0.8f, 15f * s, 6.8f * s, 0xFF3E7C68.toInt(), 0xFF82C9B0.toInt())
                }
                for (k in -1..1) {
                    val sx = x + k * 6.5f * s + sway * 1.1f
                    val baseTop = y - (19f + (1 - abs(k)) * 4.5f) * s
                    stroke.color = 0xFF4F8E78.toInt()
                    stroke.strokeWidth = 2.0f * s
                    canvas.drawLine(x + k * 2.5f * s, y - 5f * s, sx, baseTop, stroke)
                    // Tiered lavender-violet royal florets
                    for (tier in 0..3) {
                        val ty = baseTop + tier * 3.1f * s
                        val r = (3.4f - tier * 0.35f) * s
                        fill.color = if (tier % 2 == 0) 0xFF9C72E6.toInt() else 0xFFC8A6FF.toInt()
                        canvas.drawOval(sx - r * 1.15f, ty - r * 0.75f, sx + r * 1.15f, ty + r * 0.75f, fill)
                    }
                }
                val glow = 0.55f + 0.45f * sin(tSec * 4.2f + seed)
                fill.color = Color.argb((175 * glow).toInt(), 255, 244, 168)
                canvas.drawCircle(x + sway, y - 26f * s, 2.2f * s, fill)
            }
        }
    }

    // =========================================================================
    //  BOTANICAL DRAWING PRIMITIVES
    // =========================================================================

    private fun drawPlantShadow(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, shadowPaint)
        canvas.restore()
    }

    private fun drawCurvedBlade(
        canvas: Canvas,
        x0: Float,
        y0: Float,
        tipX: Float,
        tipY: Float,
        baseHalfW: Float,
        color: Int
    ) {
        val midX = (x0 + tipX) * 0.5f + (tipX - x0) * 0.14f
        val midY = (y0 + tipY) * 0.5f - abs(tipX - x0) * 0.12f
        path.reset()
        path.moveTo(x0 - baseHalfW, y0)
        path.quadTo(midX - baseHalfW * 0.45f, midY, tipX, tipY)
        path.quadTo(midX + baseHalfW * 0.45f, midY, x0 + baseHalfW, y0)
        path.close()
        gradFill.shader = LinearGradient(x0, y0, tipX, tipY, RealisticMaterialEngine.shadeWarm(color, 0.76f), RealisticMaterialEngine.blend(color, 0xFFDDF59A.toInt(), 0.25f), Shader.TileMode.CLAMP)
        canvas.drawPath(path, gradFill)
        gradFill.shader = null
    }

    private fun drawVeinedLeaf(
        canvas: Canvas,
        baseX: Float,
        baseY: Float,
        angleDeg: Float,
        length: Float,
        halfWidth: Float,
        darkColor: Int,
        lightColor: Int
    ) {
        canvas.save()
        canvas.translate(baseX, baseY)
        canvas.rotate(angleDeg)
        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(-halfWidth * 1.15f, -length * 0.30f, -halfWidth * 0.92f, -length * 0.76f, 0f, -length)
        path.cubicTo(halfWidth * 0.92f, -length * 0.76f, halfWidth * 1.15f, -length * 0.30f, 0f, 0f)
        path.close()
        gradFill.shader = LinearGradient(-halfWidth, -length, halfWidth, 0f, lightColor, darkColor, Shader.TileMode.CLAMP)
        canvas.drawPath(path, gradFill)
        gradFill.shader = null
        // Subtle translucent sunlit central leaf midrib vein
        stroke.color = 0x55E9F8B8
        stroke.strokeWidth = (halfWidth * 0.17f).coerceAtLeast(0.75f)
        canvas.drawLine(0f, -length * 0.10f, 0f, -length * 0.84f, stroke)
        canvas.restore()
    }
}
