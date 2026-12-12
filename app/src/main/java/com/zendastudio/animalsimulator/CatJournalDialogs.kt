package com.zendastudio.animalsimulator

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Space
import android.widget.TextView
import com.zendastudio.animalsimulator.presentation.CatJournalViewModel
import java.io.File

object CatJournalDialogs {

    fun showHouseholdAndAlbumDialog(
        context: Context,
        cats: List<CatProfile>,
        activeCatId: Long,
        unlockedMoments: Set<CatMoment>,
        initialTab: Int = 0, // 0 = Đàn mèo, 1 = Album khoảnh khắc
        onSelectCat: (CatProfile) -> Unit,
        onRenameCat: (CatProfile, String) -> Unit,
        onGoParkWithCat: (CatProfile) -> Unit
    ) {
        val viewModel = CatJournalViewModel(
            catsProvider = { cats },
            initialActiveCatId = activeCatId,
            unlockedMoments = unlockedMoments,
            initialTab = initialTab,
            onRenamePersist = onRenameCat
        )

        val handle = MintUi.createDialog(
            context = context,
            title = "🐾 Sổ Tay Đàn Mèo & Kỷ Niệm",
            subtitleBadge = "${cats.size} bé • 📸 ${unlockedMoments.size}/${CatMoment.entries.size}",
            maxWidthDp = 530f
        )

        val unsubscribe = viewModel.uiState.observe { state ->
            handle.setBadge("${state.catCount} bé • 📸 ${state.unlockedMoments.size}/${CatMoment.entries.size}")
            handle.renderInPlace(preserveScroll = state.preserveScroll) { body, _ ->
                val tabRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                val tabCatsBtn = MintUi.pillButton(
                    context = context,
                    label = "🐱 Đàn Mèo Nhà Bạn (${state.catCount})",
                    fillColor = if (state.selectedTab == 0) MintUi.MINT_PRIMARY else MintUi.MINT_SECONDARY,
                    textColor = if (state.selectedTab == 0) Color.WHITE else MintUi.TEXT_PRIMARY,
                    textSizeSp = 13f
                ) {
                    SoundManager.playPop()
                    viewModel.onSelectTab(0)
                }
                val tabAlbumBtn = MintUi.pillButton(
                    context = context,
                    label = "📸 Khoảnh Khắc (${state.unlockedMoments.size}/${CatMoment.entries.size})",
                    fillColor = if (state.selectedTab == 1) MintUi.MINT_PRIMARY else MintUi.MINT_SECONDARY,
                    textColor = if (state.selectedTab == 1) Color.WHITE else MintUi.TEXT_PRIMARY,
                    textSizeSp = 13f
                ) {
                    SoundManager.playPop()
                    viewModel.onSelectTab(1)
                }
                tabRow.addView(tabCatsBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                tabRow.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 8f), 1))
                tabRow.addView(tabAlbumBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                body.addView(tabRow)

                if (!state.feedback.isNullOrBlank()) {
                    body.addView(
                        MintUi.infoBox(context, state.feedback).apply {
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(MintUi.TEXT_PRIMARY)
                            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 8f) }
                        }
                    )
                }

                if (state.selectedTab == 0) {
                    body.addView(
                        MintUi.infoBox(
                            context,
                            "Mỗi bé mèo lớn dần theo từng ngày thực tế và tình yêu thương chăm sóc hàng ngày. Dắt mèo ra 🌳 Công Viên để làm quen và đón thêm các bé mèo con đi lạc nhé!"
                        ).apply {
                            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 8f) }
                        }
                    )
                    val now = System.currentTimeMillis()
                    viewModel.cats.forEach { cat ->
                        val stage = cat.lifeStage(now)
                        val days = cat.ageDays(now)
                        val weightStr = CatGrowth.formatWeight(days, cat.personality == CatPersonality.FOODIE)
                        val growthPct = CatGrowth.progressToNextStagePercent(cat.adoptedAtMs, now, cat.carePoints)
                        val isSelected = cat.id == state.activeCatId

                        val card = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            background = MintUi.cardDrawable(
                                context,
                                if (isSelected) MintUi.CARD_READY else MintUi.CARD_WHITE,
                                if (isSelected) MintUi.MINT_PRIMARY else Color.WHITE,
                                18f,
                                if (isSelected) 2.3f else 2f
                            )
                            setPadding(MintUi.dp(context, 12f), MintUi.dp(context, 10f), MintUi.dp(context, 12f), MintUi.dp(context, 10f))
                        }

                        val topRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val iv = ImageView(context).apply {
                            val baseBmp = CatBreedSprites.getPortraitBitmap(context.assets, cat.breed)
                            setImageBitmap(
                                CatFashionRenderer.renderEquippedPortrait(
                                    baseBmp = baseBmp,
                                    breed = cat.breed,
                                    furColor = cat.furColor,
                                    backOutfit = cat.equippedBack,
                                    neckOutfit = cat.equippedNeck,
                                    glassesOutfit = cat.equippedGlasses,
                                    hatOutfit = cat.equippedHat
                                )
                            )
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            colorFilter = null
                            background = MintUi.cardDrawable(context, 0xFFEAFBF5.toInt(), Color.WHITE, 14f, 1.5f)
                            val pad = MintUi.dp(context, if (stage == CatLifeStage.BABY_KITTEN) 10f else 4f)
                            setPadding(pad, pad, pad, pad)
                        }
                        topRow.addView(iv, LinearLayout.LayoutParams(MintUi.dp(context, 58f), MintUi.dp(context, 58f)).apply {
                            marginEnd = MintUi.dp(context, 10f)
                        })

                        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                        col.addView(TextView(context).apply {
                            text = "${cat.breed.flag} ${cat.name}  •  ${cat.breed.title}"
                            textSize = 14.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(MintUi.TEXT_PRIMARY)
                        })
                        col.addView(TextView(context).apply {
                            text = "${stage.icon} ${stage.title} (Ngày $days • $weightStr)  •  ${cat.personality.icon} ${cat.personality.title}\nKhoái khẩu: ${cat.favoriteMeal.icon} ${cat.favoriteMeal.title}  •  Phòng: ${cat.room.icon} ${cat.room.title}"
                            textSize = 11.8f
                            setTextColor(MintUi.TEXT_SECONDARY)
                            setLineSpacing(0f, 1.16f)
                        })

                        val nextStage = stage.nextStage()
                        if (nextStage != null) {
                            val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                                max = 100
                                progress = growthPct
                                progressTintList = ColorStateList.valueOf(MintUi.MINT_PRIMARY)
                            }
                            col.addView(pb, LinearLayout.LayoutParams(-1, MintUi.dp(context, 8f)).apply {
                                topMargin = MintUi.dp(context, 5f)
                            })
                            col.addView(TextView(context).apply {
                                text = "Tiến độ lên ${nextStage.icon} ${nextStage.title}: $growthPct% (Mốc Ngày ${nextStage.minDay})"
                                textSize = 11f
                                setTextColor(MintUi.TEXT_SECONDARY)
                            })
                        } else {
                            col.addView(TextView(context).apply {
                                text = "👑 Đã trưởng thành khỏe mạnh • Gắn bó ${days} ngày"
                                textSize = 11.5f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(MintUi.TEXT_GOLD)
                            }.apply { setPadding(0, MintUi.dp(context, 3f), 0, 0) })
                        }

                        topRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                        card.addView(topRow)

                        val actionRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.END
                        }
                        actionRow.addView(
                            MintUi.pillButton(context, "✏️ Đổi tên", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 12.5f) {
                                showRenameDialog(context, cat) { newName ->
                                    viewModel.onRenameCat(cat, newName)
                                }
                            }
                        )
                        actionRow.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 6f), 1))
                        actionRow.addView(
                            MintUi.pillButton(context, "🔍 Xem bé", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 12.5f) {
                                handle.dismiss()
                                onSelectCat(cat)
                            }
                        )
                        actionRow.addView(Space(context), LinearLayout.LayoutParams(MintUi.dp(context, 6f), 1))
                        actionRow.addView(
                            MintUi.pillButton(context, "🌳 Đi Công Viên", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 12.5f) {
                                handle.dismiss()
                                onGoParkWithCat(cat)
                            }
                        )
                        card.addView(actionRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 8f) })

                        body.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 8f) })
                    }
                } else {
                    val savedPhotos = PhotoAlbumManager.loadSavedPhotos(context)
                    if (savedPhotos.isNotEmpty()) {
                        body.addView(MintUi.sectionLabel(context, "📷 Ảnh Chụp Polaroid (${savedPhotos.size})"))
                        val photoScroll = HorizontalScrollView(context).apply {
                            isHorizontalScrollBarEnabled = false
                        }
                        val strip = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            setPadding(MintUi.dp(context, 2f), MintUi.dp(context, 4f), MintUi.dp(context, 2f), MintUi.dp(context, 6f))
                        }
                        savedPhotos.forEach { file ->
                            val bmp = BitmapFactory.decodeFile(file.absolutePath)
                            if (bmp != null) {
                                val thumb = ImageView(context).apply {
                                    setImageBitmap(bmp)
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    background = MintUi.cardDrawable(context, Color.WHITE, 0xFFD2ECE5.toInt(), 12f, 1.5f)
                                    setPadding(MintUi.dp(context, 3f), MintUi.dp(context, 3f), MintUi.dp(context, 3f), MintUi.dp(context, 3f))
                                    setOnClickListener {
                                        SoundManager.playPop()
                                        showFullPolaroidDialog(context, file)
                                    }
                                }
                                strip.addView(thumb, LinearLayout.LayoutParams(MintUi.dp(context, 132f), MintUi.dp(context, 102f)).apply {
                                    marginEnd = MintUi.dp(context, 8f)
                                })
                            }
                        }
                        photoScroll.addView(strip)
                        body.addView(photoScroll)
                    }

                    body.addView(MintUi.sectionLabel(context, "✨ Cột Mốc Kỷ Niệm"))
                    body.addView(
                        MintUi.infoBox(
                            context,
                            "Những khoảnh khắc đáng nhớ khi nuôi đàn mèo từ lúc còn đỏ hỏn uống sữa cho tới ngày trưởng thành (Bấm nút 📷 ở màn chính để chụp thêm ảnh Polaroid!):"
                        ).apply {
                            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 4f) }
                        }
                    )
                    CatMoment.entries.forEach { m ->
                        val unlocked = m in state.unlockedMoments
                        MintUi.addActionRowCard(
                            context = context,
                            parent = body,
                            iconText = if (unlocked) m.icon else "🔒",
                            titleText = m.title,
                            subtitleText = if (unlocked) m.caption else "Hãy chăm sóc, vuốt ve và dắt mèo dạo chơi để bắt gặp khoảnh khắc này.",
                            trailingBadge = if (unlocked) "📸 Đã lưu" else "Chưa mở",
                            highlighted = unlocked
                        )
                    }
                }
            }
        }

        handle.addOnDismissListener(unsubscribe)
        handle.show()
    }

    private fun showFullPolaroidDialog(context: Context, file: File) {
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
        val handle = MintUi.createDialog(
            context = context,
            title = "📷 Kỷ Niệm Polaroid",
            maxWidthDp = 460f
        )
        val iv = ImageView(context).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = MintUi.cardDrawable(context, Color.WHITE, 0xFFD2ECE5.toInt(), 14f, 1.5f)
            setPadding(MintUi.dp(context, 6f), MintUi.dp(context, 6f), MintUi.dp(context, 6f), MintUi.dp(context, 6f))
        }
        handle.body.addView(iv, LinearLayout.LayoutParams(-1, -2))
        handle.show()
    }

    private fun showRenameDialog(context: Context, cat: CatProfile, onSaved: (String) -> Unit) {
        val handle = MintUi.createDialog(
            context = context,
            title = "✏️ Đặt Tên Cho Mèo Cưng",
            subtitleBadge = cat.furColor.icon,
            maxWidthDp = 400f
        )
        val input = EditText(context).apply {
            setText(cat.name)
            hint = "Nhập tên bé mèo..."
            textSize = 15f
            setTextColor(MintUi.TEXT_PRIMARY)
            filters = arrayOf(InputFilter.LengthFilter(18))
            background = MintUi.cardDrawable(context, MintUi.CARD_WHITE, MintUi.MINT_PRIMARY, 14f, 2f)
            setPadding(MintUi.dp(context, 14f), MintUi.dp(context, 10f), MintUi.dp(context, 14f), MintUi.dp(context, 10f))
        }
        handle.body.addView(MintUi.infoBox(context, "Đặt tên gọi thân thương cho bé (tối đa 18 ký tự):"))
        handle.body.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(context, 8f) })
        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(context, "💾 Lưu Tên", MintUi.MINT_PRIMARY, Color.WHITE) {
                val trimmed = input.text?.toString()?.trim().orEmpty()
                if (trimmed.isNotEmpty()) {
                    onSaved(trimmed)
                }
                handle.dismiss()
            }
        )
        handle.show()
    }

    fun showAwayWelcomeBackDialog(context: Context, summary: OfflineCatDiary.AwaySummary) {
        val hours = summary.awayMinutes / 60
        val mins = summary.awayMinutes % 60
        val timeText = if (hours > 0) "${hours}h ${mins}p" else "${mins} phút"

        val handle = MintUi.createDialog(
            context = context,
            title = "💌 Lúc Bạn Vắng Nhà ($timeText)",
            subtitleBadge = "🏡 Chào mừng về",
            maxWidthDp = 460f
        )
        handle.body.addView(
            MintUi.infoBox(
                context,
                "Nghe tiếng mở cửa, đàn mèo chạy ùa ra mừng bạn trở về! Đây là những gì tụi nhỏ đã làm lúc ở nhà:"
            )
        )
        summary.notes.forEach { line ->
            MintUi.addActionRowCard(
                context = context,
                parent = handle.body,
                iconText = "🐾",
                titleText = line,
                highlighted = true
            )
        }
        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(context, "💕 Ôm Đàn Mèo Ngay!", MintUi.MINT_PRIMARY, Color.WHITE) {
                handle.dismiss()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        handle.show()
    }

    fun showGrowthCelebrationDialog(context: Context, cat: CatProfile, newStage: CatLifeStage) {
        val handle = MintUi.createDialog(
            context = context,
            title = "🎊 ${cat.name} Đã Lớn Khôn!",
            subtitleBadge = "${newStage.icon} Ngày ${cat.ageDays()}",
            maxWidthDp = 440f
        )
        val desc = when (newStage) {
            CatLifeStage.TEEN_KITTEN ->
                "Chú mèo sữa bé xíu ngày nào giờ đã thành ${newStage.icon} Mèo Nhỡ Tinh Nghịch (${CatGrowth.formatWeight(cat.ageDays())})! Bé chạy nhảy nhanh nhẹn và rất thích đi dạo Công Viên."
            CatLifeStage.ADULT ->
                "Thật xúc động! ${cat.name} nay đã chính thức trở thành ${newStage.icon} Mèo Trưởng Thành (${CatGrowth.formatWeight(cat.ageDays())}) khỏe mạnh, bộ lông óng mượt nhờ bàn tay chăm sóc của bạn!"
            CatLifeStage.BABY_KITTEN -> ""
        }
        handle.body.addView(MintUi.infoBox(context, desc))
        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(context, "📸 Lưu Vào Album Kỷ Niệm", MintUi.MINT_PRIMARY, Color.WHITE) {
                handle.dismiss()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        handle.show()
    }
}
