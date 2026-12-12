package com.zendastudio.animalsimulator

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure-Kotlin deterministic 2D value & fractal Brownian motion (fBm) noise
 * used to synthesize seamless wood grain, stone marble veins, organic soil clods,
 * clay pores, and woven fabric textures with zero external image bloat.
 */
object ProceduralNoise {
    fun hash2D(ix: Int, iy: Int, seed: Int = 1337): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }

    fun smoothValueNoise(x: Float, y: Float, periodX: Int = 0, periodY: Int = 0, seed: Int = 1337): Float {
        val ix0 = floor(x).toInt()
        val iy0 = floor(y).toInt()
        val fx = x - ix0
        val fy = y - iy0
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)

        fun wrap(v: Int, p: Int): Int = if (p > 0) ((v % p) + p) % p else v

        val x0 = wrap(ix0, periodX)
        val x1 = wrap(ix0 + 1, periodX)
        val y0 = wrap(iy0, periodY)
        val y1 = wrap(iy0 + 1, periodY)

        val n00 = hash2D(x0, y0, seed)
        val n10 = hash2D(x1, y0, seed)
        val n01 = hash2D(x0, y1, seed)
        val n11 = hash2D(x1, y1, seed)

        val nx0 = n00 + (n10 - n00) * ux
        val nx1 = n01 + (n11 - n01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    fun fbmTileable(
        u: Float,
        v: Float,
        freqX: Int,
        freqY: Int,
        octaves: Int = 3,
        seed: Int = 1337
    ): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var fx = freqX
        var fy = freqY
        for (o in 0 until octaves) {
            sum += smoothValueNoise(u * fx, v * fy, fx, fy, seed + o * 97) * amp
            norm += amp
            amp *= 0.5f
            fx *= 2
            fy *= 2
        }
        return if (norm > 0f) sum / norm else 0.5f
    }
}

/**
 * Cached tileable surface material shaders (wood grain, woven linen, velvet micro-nap,
 * Carrara marble, porous terracotta clay, braided sisal rope, brushed metal) so every
 * piece of indoor furniture matches the architectural photorealism of the room rooms.
 */
object RealisticMaterialEngine {

    enum class MaterialKind {
        OAK_WOOD,
        WALNUT_WOOD,
        CEDAR_WOOD,
        WOVEN_LINEN,
        PLUSH_VELVET,
        CARRARA_MARBLE,
        TERRACOTTA_CLAY,
        SISAL_ROPE,
        WOVEN_RUG
    }

    private val shaderCache = HashMap<MaterialKind, BitmapShader>(12)

    fun shaderFor(kind: MaterialKind): BitmapShader {
        shaderCache[kind]?.let { return it }
        val bmp = generateMaterialBitmap(kind)
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        shaderCache[kind] = shader
        return shader
    }

    /**
     * Softly modulates a base ARGB color while preserving natural warmth (avoids dead gray shadows).
     */
    fun shadeWarm(color: Int, factor: Float, warmShift: Float = 0f): Int {
        val r = (Color.red(color) * factor + warmShift * 10f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor + warmShift * 4f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor - warmShift * 6f).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    fun blend(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val inv = 1f - k
        return Color.argb(
            (Color.alpha(c1) * inv + Color.alpha(c2) * k).toInt().coerceIn(0, 255),
            (Color.red(c1) * inv + Color.red(c2) * k).toInt().coerceIn(0, 255),
            (Color.green(c1) * inv + Color.green(c2) * k).toInt().coerceIn(0, 255),
            (Color.blue(c1) * inv + Color.blue(c2) * k).toInt().coerceIn(0, 255)
        )
    }

    private fun generateMaterialBitmap(kind: MaterialKind): Bitmap {
        val sz = 128
        val px = IntArray(sz * sz)
        when (kind) {
            MaterialKind.OAK_WOOD -> fillWoodTexture(
                px, sz,
                baseR = 204, baseG = 166, baseB = 122,
                grainR = 168, grainG = 128, grainB = 86,
                freqRings = 16f, seed = 101
            )
            MaterialKind.WALNUT_WOOD -> fillWoodTexture(
                px, sz,
                baseR = 126, baseG = 91, baseB = 67,
                grainR = 88, grainG = 60, grainB = 42,
                freqRings = 18f, seed = 202
            )
            MaterialKind.CEDAR_WOOD -> fillWoodTexture(
                px, sz,
                baseR = 194, baseG = 142, baseB = 98,
                grainR = 148, grainG = 98, grainB = 62,
                freqRings = 22f, seed = 303
            )
            MaterialKind.WOVEN_LINEN -> {
                for (y in 0 until sz) {
                    val v = y.toFloat() / sz
                    for (x in 0 until sz) {
                        val u = x.toFloat() / sz
                        val warp = sin(x * 1.57f) * 0.5f + 0.5f
                        val weft = sin(y * 1.57f) * 0.5f + 0.5f
                        val weave = if (((x / 2 + y / 2) and 1) == 0) warp else weft
                        val slub = ProceduralNoise.fbmTileable(u, v, 8, 8, 2, 404)
                        val lum = (232 + (weave - 0.5f) * 16f + (slub - 0.5f) * 18f).toInt().coerceIn(195, 252)
                        px[y * sz + x] = Color.argb(255, lum, (lum - 4).coerceIn(0, 255), (lum - 11).coerceIn(0, 255))
                    }
                }
            }
            MaterialKind.PLUSH_VELVET -> {
                for (y in 0 until sz) {
                    val v = y.toFloat() / sz
                    for (x in 0 until sz) {
                        val u = x.toFloat() / sz
                        val nap = ProceduralNoise.fbmTileable(u, v, 10, 10, 3, 505)
                        val fine = ProceduralNoise.hash2D(x, y, 509)
                        val lum = (224 + (nap - 0.5f) * 28f + (fine - 0.5f) * 12f).toInt().coerceIn(185, 250)
                        px[y * sz + x] = Color.argb(255, lum, lum, lum)
                    }
                }
            }
            MaterialKind.CARRARA_MARBLE -> {
                for (y in 0 until sz) {
                    val v = y.toFloat() / sz
                    for (x in 0 until sz) {
                        val u = x.toFloat() / sz
                        val turb = ProceduralNoise.fbmTileable(u, v, 4, 4, 4, 606)
                        val veinRaw = abs(sin(((u + v) * 2.0f + turb * 2.6f) * Math.PI.toFloat()))
                        val vein = (1f - veinRaw).let { it * it * it }
                        val base = (247 - vein * 42f - (turb - 0.5f) * 10f).toInt().coerceIn(185, 254)
                        px[y * sz + x] = Color.argb(255, base, base, (base + 2).coerceAtMost(255))
                    }
                }
            }
            MaterialKind.TERRACOTTA_CLAY -> {
                for (y in 0 until sz) {
                    val v = y.toFloat() / sz
                    for (x in 0 until sz) {
                        val u = x.toFloat() / sz
                        val mottle = ProceduralNoise.fbmTileable(u, v, 6, 6, 3, 707)
                        val pore = ProceduralNoise.hash2D(x, y, 711)
                        val d = (mottle - 0.5f) * 26f + (pore - 0.5f) * 14f
                        val r = (206 + d).toInt().coerceIn(145, 238)
                        val g = (120 + d * 0.72f).toInt().coerceIn(78, 165)
                        val b = (84 + d * 0.55f).toInt().coerceIn(52, 128)
                        px[y * sz + x] = Color.argb(255, r, g, b)
                    }
                }
            }
            MaterialKind.SISAL_ROPE -> {
                for (y in 0 until sz) {
                    for (x in 0 until sz) {
                        val band = sin(y * 0.78f) * 0.5f + 0.5f
                        val twist = sin((x * 0.42f + y * 0.28f)) * 0.5f + 0.5f
                        val fiber = ProceduralNoise.hash2D(x, y, 808)
                        val k = band * 0.55f + twist * 0.30f + fiber * 0.15f
                        val r = (176 + k * 52f).toInt().coerceIn(140, 238)
                        val g = (146 + k * 46f).toInt().coerceIn(115, 212)
                        val b = (108 + k * 38f).toInt().coerceIn(82, 168)
                        px[y * sz + x] = Color.argb(255, r, g, b)
                    }
                }
            }
            MaterialKind.WOVEN_RUG -> {
                for (y in 0 until sz) {
                    val v = y.toFloat() / sz
                    for (x in 0 until sz) {
                        val u = x.toFloat() / sz
                        val knot = sin(x * 1.05f) * cos(y * 1.05f) * 0.5f + 0.5f
                        val wool = ProceduralNoise.fbmTileable(u, v, 8, 8, 3, 909)
                        val lum = (222 + (knot - 0.5f) * 20f + (wool - 0.5f) * 24f).toInt().coerceIn(178, 250)
                        px[y * sz + x] = Color.argb(255, lum, (lum - 3).coerceIn(0, 255), (lum - 8).coerceIn(0, 255))
                    }
                }
            }
        }
        return Bitmap.createBitmap(px, sz, sz, Bitmap.Config.ARGB_8888)
    }

    private fun fillWoodTexture(
        px: IntArray,
        sz: Int,
        baseR: Int,
        baseG: Int,
        baseB: Int,
        grainR: Int,
        grainG: Int,
        grainB: Int,
        freqRings: Float,
        seed: Int
    ) {
        for (y in 0 until sz) {
            val v = y.toFloat() / sz
            for (x in 0 until sz) {
                val u = x.toFloat() / sz
                val warp = ProceduralNoise.fbmTileable(u, v, 2, 6, 3, seed)
                val ring = sin((v * freqRings + warp * 2.8f) * Math.PI.toFloat()) * 0.5f + 0.5f
                val fineFiber = ProceduralNoise.smoothValueNoise(u * 4f, v * 48f, 4, 48, seed + 17)
                val t = (ring * 0.72f + fineFiber * 0.28f).coerceIn(0f, 1f)
                val r = (baseR + (grainR - baseR) * t).toInt().coerceIn(0, 255)
                val g = (baseG + (grainG - baseG) * t).toInt().coerceIn(0, 255)
                val b = (baseB + (grainB - baseB) * t).toInt().coerceIn(0, 255)
                px[y * sz + x] = Color.argb(255, r, g, b)
            }
        }
    }
}
