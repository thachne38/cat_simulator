package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

object MiniGames {

    enum class FishingSpot {
        FARM_POND,
        OCEAN_BEACH
    }

    /**
     * 1) Timing-Bar Fishing Mini-game (playable at Farm Pond & Sunny Coast Beach).
     */
    fun showFishingTimingGame(
        context: Context,
        farm: FarmState,
        spot: FishingSpot,
        onRewardGold: (Int) -> Unit,
        onFinished: (String) -> Unit
    ) {
        val title = if (spot == FishingSpot.FARM_POND) "🎣 Câu Cá Ao Làng" else "🏖️ Câu Kho Báu Biển Xanh"
        val handle = MintUi.createDialog(
            context = context,
            title = title,
            subtitleBadge = "Cần câu Lv.${farm.fishingRodLevel}",
            maxWidthDp = 470f
        )

        val tvHint = MintUi.infoBox(
            context,
            "Canh lúc phao câu 🐟 chạy vào vùng Xanh Lá (Trúng) hoặc Vàng Giữa (Tuyệt Hảo ×2) rồi bấm GIẬT CẦN!"
        )
        handle.body.addView(tvHint)

        val rodLvl = farm.fishingRodLevel.coerceIn(1, 3)
        val greenHalfSpan = 0.14f + (rodLvl - 1) * 0.055f // 0.28 -> 0.39 -> 0.50 total width
        val goldHalfSpan = 0.052f + (rodLvl - 1) * 0.018f
        val zoneCenter = 0.32f + Random.nextFloat() * 0.36f

        var cursorPos = 0.08f
        var cursorDir = 1f
        var stopped = false
        var lastTick = SystemClock.uptimeMillis()

        val barView = object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val rect = RectF()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val now = SystemClock.uptimeMillis()
                val dt = ((now - lastTick).coerceIn(0L, 50L)) / 1000f
                lastTick = now

                if (!stopped) {
                    val speed = if (spot == FishingSpot.OCEAN_BEACH) 0.92f else 0.78f
                    cursorPos += cursorDir * speed * dt
                    if (cursorPos >= 0.96f) {
                        cursorPos = 0.96f
                        cursorDir = -1f
                    } else if (cursorPos <= 0.04f) {
                        cursorPos = 0.04f
                        cursorDir = 1f
                    }
                }

                val pad = MintUi.dp(context, 14f).toFloat()
                val trackTop = height * 0.30f
                val trackBot = height * 0.74f
                val trackW = (width - pad * 2).coerceAtLeast(20f)
                val radius = (trackBot - trackTop) / 2f

                // Outer water bar
                paint.style = Paint.Style.FILL
                paint.color = 0xFFB2EBF2.toInt()
                rect.set(pad, trackTop, pad + trackW, trackBot)
                canvas.drawRoundRect(rect, radius, radius, paint)

                // Green Sweet Spot
                val gLeft = pad + (zoneCenter - greenHalfSpan).coerceIn(0f, 1f) * trackW
                val gRight = pad + (zoneCenter + greenHalfSpan).coerceIn(0f, 1f) * trackW
                paint.color = 0xFF66BB6A.toInt()
                rect.set(gLeft, trackTop, gRight, trackBot)
                canvas.drawRoundRect(rect, radius * 0.6f, radius * 0.6f, paint)

                // Gold Perfect Center
                val pLeft = pad + (zoneCenter - goldHalfSpan).coerceIn(0f, 1f) * trackW
                val pRight = pad + (zoneCenter + goldHalfSpan).coerceIn(0f, 1f) * trackW
                paint.color = 0xFFFFCA28.toInt()
                rect.set(pLeft, trackTop, pRight, trackBot)
                canvas.drawRoundRect(rect, radius * 0.4f, radius * 0.4f, paint)

                // White outline around bar
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = MintUi.dp(context, 2.5f).toFloat()
                paint.color = Color.WHITE
                rect.set(pad, trackTop, pad + trackW, trackBot)
                canvas.drawRoundRect(rect, radius, radius, paint)

                // Moving Bobber Marker
                val cx = pad + cursorPos * trackW
                val cy = (trackTop + trackBot) / 2f
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                canvas.drawCircle(cx, cy, radius * 0.92f, paint)
                paint.color = MintUi.MINT_PRIMARY
                canvas.drawCircle(cx, cy, radius * 0.76f, paint)

                paint.color = Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = radius * 1.05f
                canvas.drawText(if (spot == FishingSpot.OCEAN_BEACH) "🦀" else "🐟", cx, cy + radius * 0.36f, paint)

                if (!stopped) postInvalidateOnAnimation()
            }
        }

        handle.body.addView(
            barView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MintUi.dp(context, 86f)).apply {
                topMargin = MintUi.dp(context, 8f)
            }
        )

        handle.footer.visibility = View.VISIBLE
        handle.footer.gravity = Gravity.CENTER
        val pullBtn = MintUi.pillButton(
            context = context,
            label = "🎣 GIẬT CẦN NGAY!",
            fillColor = MintUi.MINT_PRIMARY,
            textColor = Color.WHITE,
            textSizeSp = 15f
        ) {
            if (stopped) return@pillButton
            stopped = true
            barView.invalidate()

            val diff = abs(cursorPos - zoneCenter)
            val summary = when {
                diff <= goldHalfSpan -> {
                    if (spot == FishingSpot.FARM_POND) {
                        val caught = farm.catchFish(bonusMultiplier = 2)
                        onRewardGold(15)
                        "🌟 TUYỆT HẢO! Câu đúp ×2 ${caught.icon} ${caught.title} + 15 🪙!"
                    } else {
                        val sea = farm.catchOceanTreasure(perfectHit = true)
                        onRewardGold(25)
                        "🌟 TUYỆT HẢO! Bắt trúng kho báu biển ${sea.icon} ${sea.title} + 25 🪙!"
                    }
                }
                diff <= greenHalfSpan -> {
                    if (spot == FishingSpot.FARM_POND) {
                        val caught = farm.catchFish(bonusMultiplier = 1)
                        "✅ Câu trúng 1 ${caught.icon} ${caught.title} (+${caught.xpReward} XP)!"
                    } else {
                        val sea = farm.catchOceanTreasure(perfectHit = false)
                        "✅ Bắt được 1 ${sea.icon} ${sea.title} (+${sea.xpReward} XP)!"
                    }
                }
                else -> {
                    farm.addXp(5)
                    "💦 Hụt mất một nhịp rồi (+5 XP)! Lần sau canh giữa vùng xanh nhé."
                }
            }
            farm.tickWeatherCycle()
            tvHint.text = summary
            handle.footer.removeAllViews()
            handle.footer.addView(
                MintUi.pillButton(context, "🔄 Thả Câu Tiếp", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                    handle.dismiss()
                    showFishingTimingGame(context, farm, spot, onRewardGold, onFinished)
                }
            )
            handle.footer.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 8f), 1))
            handle.footer.addView(
                MintUi.pillButton(context, "✅ Thu Chiến Lợi Phẩm", MintUi.MINT_PRIMARY, Color.WHITE) {
                    handle.dismiss()
                    onFinished(summary)
                }
            )
        }
        handle.footer.addView(pullBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        handle.show()
    }

    /**
     * 2) 12-Second Reflex Butterfly & Forest Critter Catch Mini-game in Mushroom Forest.
     */
    fun showButterflyCatchGame(
        context: Context,
        farm: FarmState,
        onRewardGold: (Int) -> Unit,
        onFinished: (String) -> Unit
    ) {
        val handle = MintUi.createDialog(
            context = context,
            title = "🦋 Săn Bướm Rừng Nấm",
            subtitleBadge = "12 giây",
            maxWidthDp = 500f
        )

        val tvStatus = MintUi.infoBox(
            context,
            "Chạm nhanh vào Bướm 🦋, Đom đóm vàng ✨ và Chuột rừng 🐭 đang bay trong 12 giây!"
        )
        handle.body.addView(tvStatus)

        data class Critter(
            var u: Float,
            var v: Float,
            var vx: Float,
            var vy: Float,
            val kind: Int // 0 = 🦋, 1 = ✨ (+gold), 2 = 🐭 (+2 score)
        )

        val critters = MutableList(5) { idx ->
            Critter(
                u = 0.15f + Random.nextFloat() * 0.70f,
                v = 0.20f + Random.nextFloat() * 0.60f,
                vx = (if (Random.nextBoolean()) 1f else -1f) * (0.18f + Random.nextFloat() * 0.18f),
                vy = (if (Random.nextBoolean()) 1f else -1f) * (0.14f + Random.nextFloat() * 0.16f),
                kind = idx % 3
            )
        }

        var score = 0
        var butterflies = 0
        var bonusGold = 0
        val startMs = SystemClock.uptimeMillis()
        val durationMs = 12_000L
        var lastMs = startMs
        var ended = false

        fun finishRound() {
            if (ended) return
            ended = true
            val totalGold = 20 + score * 5 + bonusGold
            val xp = 18 + score * 4
            farm.totalButterfliesCaught += butterflies
            if (score >= 5) {
                farm.goods[AnimalProduct.WILD_HONEY] = (farm.goods[AnimalProduct.WILD_HONEY] ?: 0) + 1
            }
            if (score >= 9) {
                farm.goods[AnimalProduct.FOREST_MUSHROOM] = (farm.goods[AnimalProduct.FOREST_MUSHROOM] ?: 0) + 1
            }
            farm.addXp(xp)
            onRewardGold(totalGold)

            val extraGoods = buildString {
                if (score >= 5) append(" + 1 🍯 Mật ong")
                if (score >= 9) append(" + 1 🍄 Nấm sáng")
            }
            val summary = "🎉 Bắt được $butterflies 🦋 (Điểm: $score) → Nhận +$totalGold 🪙 +$xp XP$extraGoods!"
            tvStatus.text = summary

            handle.footer.visibility = View.VISIBLE
            handle.footer.removeAllViews()
            handle.footer.addView(
                MintUi.pillButton(context, "🔄 Chơi Lại", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                    handle.dismiss()
                    showButterflyCatchGame(context, farm, onRewardGold, onFinished)
                }
            )
            handle.footer.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 8f), 1))
            handle.footer.addView(
                MintUi.pillButton(context, "✅ Hoàn Tất", MintUi.MINT_PRIMARY, Color.WHITE) {
                    handle.dismiss()
                    onFinished(summary)
                }
            )
        }

        val arena = object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val rect = RectF()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val now = SystemClock.uptimeMillis()
                val dt = ((now - lastMs).coerceIn(0L, 50L)) / 1000f
                lastMs = now
                val remMs = (durationMs - (now - startMs)).coerceAtLeast(0L)

                if (!ended) {
                    for (c in critters) {
                        c.u += c.vx * dt
                        c.v += c.vy * dt
                        if (c.u < 0.08f || c.u > 0.92f) {
                            c.vx = -c.vx
                            c.u = c.u.coerceIn(0.08f, 0.92f)
                        }
                        if (c.v < 0.16f || c.v > 0.86f) {
                            c.vy = -c.vy
                            c.v = c.v.coerceIn(0.16f, 0.86f)
                        }
                    }
                    if (remMs == 0L) finishRound()
                }

                // Forest clearing backdrop
                rect.set(0f, 0f, width.toFloat(), height.toFloat())
                val r = MintUi.dp(context, 18f).toFloat()
                paint.style = Paint.Style.FILL
                paint.color = 0xFFD7F5E3.toInt()
                canvas.drawRoundRect(rect, r, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = MintUi.dp(context, 2f).toFloat()
                paint.color = Color.WHITE
                canvas.drawRoundRect(rect, r, r, paint)

                // Decorative mushrooms
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = MintUi.dp(context, 20f).toFloat()
                canvas.drawText("🍄", width * 0.12f, height * 0.90f, paint)
                canvas.drawText("🌿", width * 0.50f, height * 0.92f, paint)
                canvas.drawText("🍄", width * 0.88f, height * 0.90f, paint)

                // Timer & Score header inside arena
                paint.color = MintUi.TEXT_PRIMARY
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSize = MintUi.dp(context, 13f).toFloat()
                canvas.drawText(
                    "⏱️ ${(remMs + 999L) / 1000L}s   •   🦋 Đã bắt: $butterflies   •   ⭐ Điểm: $score",
                    width / 2f,
                    MintUi.dp(context, 20f).toFloat(),
                    paint
                )

                // Critters
                val iconPx = min(width, height) * 0.19f
                paint.textSize = iconPx
                for ((i, c) in critters.withIndex()) {
                    val cx = c.u * width
                    val cy = c.v * height + sin(now / 140.0 + i).toFloat() * 5f
                    val emoji = when (c.kind) {
                        0 -> "🦋"
                        1 -> "✨"
                        else -> "🐭"
                    }
                    canvas.drawText(emoji, cx, cy + iconPx * 0.32f, paint)
                }

                if (!ended) postInvalidateOnAnimation()
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN && !ended) {
                    val hitRadius = min(width, height) * 0.16f
                    val hitIdx = critters.indexOfFirst { c ->
                        hypot(event.x - c.u * width, event.y - c.v * height) <= hitRadius
                    }
                    if (hitIdx >= 0) {
                        val hit = critters[hitIdx]
                        when (hit.kind) {
                            0 -> {
                                butterflies += 1
                                score += 1
                            }
                            1 -> {
                                butterflies += 1
                                score += 1
                                bonusGold += 8
                            }
                            else -> {
                                score += 2
                            }
                        }
                        critters[hitIdx] = Critter(
                            u = 0.12f + Random.nextFloat() * 0.76f,
                            v = 0.20f + Random.nextFloat() * 0.62f,
                            vx = (if (Random.nextBoolean()) 1f else -1f) * (0.22f + Random.nextFloat() * 0.20f),
                            vy = (if (Random.nextBoolean()) 1f else -1f) * (0.16f + Random.nextFloat() * 0.20f),
                            kind = Random.nextInt(3)
                        )
                        invalidate()
                        return true
                    }
                }
                return true
            }
        }

        handle.body.addView(
            arena,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MintUi.dp(context, 165f)).apply {
                topMargin = MintUi.dp(context, 8f)
            }
        )
        handle.show()
    }

    /**
     * 3) Village Cat Fashion & Beauty Show Mini-game at the Plaza Stage.
     */
    fun showCatFashionShowDialog(
        context: Context,
        farm: FarmState,
        furColor: CatFurColor,
        hat: CatOutfit?,
        glasses: CatOutfit?,
        neck: CatOutfit?,
        back: CatOutfit?,
        dirtiness: Int,
        happiness: Int,
        onRewardGold: (Int) -> Unit,
        onOpenWardrobe: () -> Unit,
        onFinished: (String) -> Unit
    ) {
        data class ThemeSpec(val title: String, val favored: Set<CatOutfit>)
        val themes = listOf(
            ThemeSpec("👑 Phong Cách Hoàng Gia Lấp Lánh", setOf(CatOutfit.CROWN, CatOutfit.HERO_CAPE, CatOutfit.GOLD_BELL)),
            ThemeSpec("🌸 Dạo Bước Nắng Xuân", setOf(CatOutfit.STRAW_HAT, CatOutfit.BUNNY_EARS, CatOutfit.RED_BOW)),
            ThemeSpec("✨ Đêm Hội Phép Thuật", setOf(CatOutfit.WITCH_HAT, CatOutfit.ANGEL_WINGS, CatOutfit.ROUND_GLASSES, CatOutfit.COOL_SUNGLASSES))
        )
        val theme = themes[(farm.fashionShowWins + farm.level) % themes.size]

        val handle = MintUi.createDialog(
            context = context,
            title = "🏆 Sân Khấu Mèo Đẹp Làng Mèo",
            subtitleBadge = "Cúp Vàng: ${farm.fashionShowWins}",
            maxWidthDp = 500f
        )

        val tvInfo = MintUi.infoBox(
            context,
            "Chủ đề kỳ này: ${theme.title}\nBan giám khảo (🐻 Bác Gấu • 🐰 Cô Thỏ • 🐱 Bà Mèo) chấm dựa trên Độ sạch, Độ vui vẻ & Trang phục!"
        )
        handle.body.addView(tvInfo)

        // Runway Stage Preview rendering the player's actual dressed-up cat!
        val catBmp = BitmapFactory.decodeResource(context.resources, R.drawable.cat_sits_still)
        val stageView = object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            private val catPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = furColor.colorFilter
            }
            private val catRect = RectF()
            private val stageRect = RectF()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val r = MintUi.dp(context, 18f).toFloat()
                stageRect.set(0f, 0f, width.toFloat(), height.toFloat())
                paint.style = Paint.Style.FILL
                paint.color = 0xFFFFF7E2.toInt()
                canvas.drawRoundRect(stageRect, r, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = MintUi.dp(context, 2f).toFloat()
                paint.color = Color.WHITE
                canvas.drawRoundRect(stageRect, r, r, paint)

                // Red carpet oval
                paint.style = Paint.Style.FILL
                paint.color = 0xFFFFCDD2.toInt()
                val cx = width / 2f
                val floorY = height * 0.84f
                canvas.drawOval(cx - width * 0.24f, floorY - 16f, cx + width * 0.24f, floorY + 14f, paint)

                val size = min(width, height) * 0.72f
                catRect.set(cx - size / 2f, floorY - size + size * 0.08f, cx + size / 2f, floorY + size * 0.08f)
                CatFashionRenderer.drawBackOutfit(canvas, catRect, CatState.IDLE, false, back)
                canvas.drawBitmap(catBmp, null, catRect, catPaint)
                CatFashionRenderer.drawFrontOutfits(canvas, catRect, CatState.IDLE, false, neck, glasses, hat)

                paint.color = MintUi.TEXT_GOLD
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSize = MintUi.dp(context, 14f).toFloat()
                canvas.drawText("✨ 🎬 ✨", cx, height * 0.18f, paint)
            }
        }
        handle.body.addView(
            stageView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MintUi.dp(context, 128f)).apply {
                topMargin = MintUi.dp(context, 8f)
            }
        )

        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(context, "👕 Đổi Đồ Mèo", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                handle.dismiss()
                onOpenWardrobe()
            }
        )
        handle.footer.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 8f), 1))
        handle.footer.addView(
            MintUi.pillButton(context, "🌟 Trình Diễn Chấm Điểm!", MintUi.MINT_PRIMARY, Color.WHITE) {
                val equipped = listOfNotNull(hat, glasses, neck, back)
                val cleanScore = ((100 - dirtiness).coerceIn(0, 100) / 100f) * 3.0f
                val happyScore = (happiness.coerceIn(0, 100) / 100f) * 2.4f
                val outfitBase = (equipped.size * 0.85f).coerceAtMost(2.8f)
                val themeMatch = equipped.count { it in theme.favored } * 0.75f
                val divaBonus = if (CompanionCatSpec.SAKURA_PRINCESS in farm.adoptedCompanions) 1.2f else 0f
                val furBonus = if (furColor != CatFurColor.ORANGE) 0.4f else 0.2f

                val rawScore = (cleanScore + happyScore + outfitBase + themeMatch + divaBonus + furBonus).coerceIn(4.5f, 10.0f)
                val roundedTenths = (rawScore * 10).toInt() / 10f
                val wonCup = roundedTenths >= 8.0f

                val goldPrize = if (wonCup) 170 + (roundedTenths * 12).toInt() else 70
                val xpPrize = if (wonCup) 65 else 25
                if (wonCup) farm.fashionShowWins += 1
                farm.addXp(xpPrize)
                onRewardGold(goldPrize)

                val verdict = if (wonCup) {
                    "🏆 XUẤT SẮC ($roundedTenths / 10 điểm)! Đạt Cúp Vàng Lễ Hội → Thưởng +$goldPrize 🪙 +$xpPrize XP!"
                } else {
                    "👏 Đạt $roundedTenths / 10 điểm (Cần ≥ 8.0 để lấy Cúp Vàng) → Nhận giải Khuyến khích +$goldPrize 🪙! Mẹo: Tắm sạch cho mèo & đeo thêm phụ kiện hợp chủ đề nhé."
                }
                tvInfo.text = verdict

                handle.footer.removeAllViews()
                handle.footer.addView(
                    MintUi.pillButton(context, "✅ Nhận Giải Thưởng", MintUi.MINT_PRIMARY, Color.WHITE) {
                        handle.dismiss()
                        onFinished(verdict)
                    }
                )
            }
        )
        handle.show()
    }
}
