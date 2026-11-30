package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import kotlin.math.*

class FarmScreen(context: Context, private val avatarRes: Int, private val state: FarmState, private val gold: () -> Int,
    private val onPlant: (Int, FarmCrop) -> Boolean, private val onChanged: () -> Unit,
    private val onExit: () -> Unit) : FrameLayout(context) {
    private lateinit var scene: Field
    private lateinit var hint: TextView
    private lateinit var action: Button

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private var panel: View? = null
    private var parentPanel: (() -> Unit)? = null
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f

    init {
        scene = Field(context)
        addView(scene)
        hint = TextView(context).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(0xdb50351f.toInt()); gravity = Gravity.CENTER
            setPadding(16,4,16,4); textSize = 13f
            visibility = View.GONE
        }
        addView(hint, FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        stick.contentDescription = "Điều khiển nhân vật 360 độ"
        stick.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                stickX = if (panel == null) dx else 0f
                stickY = if (panel == null) dy else 0f
                scene.tx = scene.farmerX
                scene.ty = scene.farmerY
                scene.invalidate()
            }
        }
        addView(stick)
        action = button("") { scene.interact() }
        addView(action, FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (context.resources.displayMetrics.density*27).toInt()
        })
        notice("Chạm vào luống để đưa nhân vật đến đó.")
        scene.updateAction()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val side = minOf(dp(134), (h * .32f).toInt())
        (stick.layoutParams as LayoutParams).apply {
            width = side; height = side
            gravity = Gravity.BOTTOM or Gravity.LEFT
            bottomMargin = (h * .18f).toInt()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun notice(message: String) {
        hint.text = message
        hint.visibility = View.VISIBLE
        hint.removeCallbacks(clearHint)
        hint.postDelayed(clearHint, 3500)
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

    private fun surface(fill: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(2), 0xff94673e.toInt())
    }

    private fun button(label: String, tint: Int = 0xffbfe396.toInt(), click: () -> Unit) =
        Button(context).apply {
            text = label
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xff49341d.toInt())
            backgroundTintList = null
            val colors = StateListDrawable().apply {
                addState(intArrayOf(-android.R.attr.state_enabled), surface(0xffd3c8af.toInt()))
                addState(intArrayOf(), surface(tint))
            }
            background = RippleDrawable(ColorStateList.valueOf(0x335c4630), colors, null)
            setPadding(dp(10),dp(4),dp(10),dp(4))
            setOnClickListener { click() }
        }

    private fun line(value: String) = TextView(context).apply {
        text = value; textSize = 16f; setTextColor(0xff55341e.toInt())
        setPadding(dp(4),dp(5),dp(4),dp(5))
    }

    fun back() {
        val parent = parentPanel
        when {
            parent != null -> parent()
            panel != null -> closePanel()
            else -> onExit()
        }
    }

    private fun closePanel() {
        panel?.let { removeView(it) }
        panel = null
        parentPanel = null
    }

    private fun sheet(title: String, parent: (() -> Unit)? = null): LinearLayout {
        closePanel()
        parentPanel = parent
        stickX = 0f; stickY = 0f
        scene.tx = scene.farmerX; scene.ty = scene.farmerY
        val shade = FrameLayout(context).apply {
            setBackgroundColor(0x77503927)
            setOnClickListener { closePanel() }
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            setPadding(dp(14),dp(10),dp(14),dp(14))
            background = surface(0xffffefcf.toInt())
        }
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(line(title).apply { textSize = 20f; setTypeface(null,Typeface.BOLD) },
            LinearLayout.LayoutParams(0,-2,1f))
        heading.addView(button(if (parent == null) "✕" else "❮",0xfff5c98c.toInt()) { back() }.apply {
            contentDescription = if (parent == null) "Đóng" else "Quay lại"
        })
        card.addView(heading)
        val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        card.addView(ScrollView(context).apply { addView(rows) })
        shade.addView(card, LayoutParams(minOf(width-dp(20),dp(420)),-2,Gravity.CENTER))
        panel = shade
        addView(shade,LayoutParams(-1,-1))
        return rows
    }

    private data class Tile(val icon: String, val name: String, val open: () -> Unit)

    private fun grid(rows: LinearLayout, tiles: List<Tile>) {
        tiles.chunked(3).forEach { group ->
            val row = LinearLayout(context)
            group.forEach { tile ->
                val cell = button(tile.icon,0xffffdc9a.toInt(),tile.open).apply {
                    textSize = 30f
                    contentDescription = tile.name
                }
                row.addView(cell,LinearLayout.LayoutParams(0,dp(68),1f).apply { setMargins(dp(3),dp(4),dp(3),dp(4)) })
            }
            repeat(3-group.size) { row.addView(Space(context),LinearLayout.LayoutParams(0,1,1f)) }
            rows.addView(row)
        }
    }

    private fun seeds(index: Int? = null) {
        grid(sheet(if (index == null) "Hạt giống" else "Gieo hạt"), FarmCrop.entries.map { crop ->
            Tile(crop.icon,crop.title) {
                val rows = sheet("${crop.icon} ${crop.title}") { seeds(index) }
                rows.addView(line("${crop.seedPrice} vàng  •  ${crop.growSeconds / 60} phút"))
                rows.addView(button(if (index == null) "Chọn hạt" else "Gieo hạt") {
                    closePanel()
                    if (index == null) {
                        scene.queuedSeed = crop
                        notice("Đã chọn ${crop.title}. Đến luống đã cuốc để gieo.")
                    } else {
                        notice(if (onPlant(index,crop)) "Đã gieo ${crop.title}." else "Không thể gieo hạt.")
                        scene.updateAction()
                    }
                }.apply { isEnabled = gold() >= crop.seedPrice })
            }
        })
    }

    private fun inventory() {
        val crops = FarmCrop.entries.map { crop ->
            Tile(crop.icon,crop.title) { sheet("${crop.icon} ${crop.title}",::inventory).addView(line("Trong kho: ${state.produce[crop] ?: 0}")) }
        }
        val meals = FarmMeal.entries.map { meal ->
            Tile(meal.icon,meal.title) { recipe(meal,parent = ::inventory) }
        }
        grid(sheet("Kho đồ"), crops + meals)
    }

    private fun kitchen() {
        grid(sheet("Nhà Bếp"), FarmMeal.entries.map { meal -> Tile(meal.icon,meal.title) { recipe(meal) } })
    }

    private fun recipe(meal: FarmMeal, feedback: String? = null, parent: () -> Unit = ::kitchen) {
        val rows = sheet("${meal.icon} ${meal.title}",parent)
        rows.addView(line("Nguyên liệu"))
        grid(rows,meal.ingredients.map { (crop,needed) ->
            Tile(crop.icon,crop.title) {
                sheet("${crop.icon} ${crop.title}") { recipe(meal,parent = parent) }
                    .addView(line("Cần $needed  •  Đang có ${state.produce[crop] ?: 0}"))
            }
        })
        rows.addView(line(meal.ingredients.entries.joinToString("     ") { (crop, count) ->
            "${crop.icon} ${state.produce[crop] ?: 0}/$count"
        } + "   (có/cần)"))
        rows.addView(line(feedback ?: "Món trong kho: ${state.meals[meal] ?: 0}"))
        rows.addView(button("Nấu 1 phần") {
            if (state.cook(meal)) { onChanged(); recipe(meal,"Đã lưu ${meal.title} vào kho. Chạm bát ở nhà để thêm thức ăn.",parent) }
        }.apply { isEnabled = state.canCook(meal) })

    }

    private inner class Field(context: Context) : View(context) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fieldArt = BitmapFactory.decodeResource(resources,R.drawable.farm_landscape)
        val uiArt = BitmapFactory.decodeResource(resources,R.drawable.farm_interface)
        val farmer = BitmapFactory.decodeResource(resources,avatarRes,BitmapFactory.Options().apply { inSampleSize = 4 })
        private val toolbar = BitmapFactory.decodeResource(resources,R.drawable.farm_toolbar,
            BitmapFactory.Options().apply { inSampleSize = 2 })
        private val toolbarCenters = intArrayOf(113,311,1274,1429,1581)
        private val toolbarNames = listOf("Kho đồ","Cửa hàng","Trồng cây","Chế biến","Nhiệm vụ")
        private val motion = FarmerAnimator(resources,avatarRes,farmer)
        val beds = listOf(.36f to .46f,.235f to .545f,.466f to .535f,.345f to .635f,.584f to .62f,.463f to .727f)
        var queuedSeed: FarmCrop? = null
        var facingRight = false
        fun walkTo(i: Int) {
            val point = targets()[i]
            tx = point.first; ty = point.second
            invalidate()
        }
        fun quest() = "Trồng đủ 6 luống (" + state.plots.count { it != null } + "/6)"
        fun hudTap(u: Float,v: Float): Boolean {
            if (v < .12f && u > .90f) { onExit(); return true }
            if (u in .61f.. .93f && v in .10f.. .46f) { pointToKitchen(); return true }
            when {
                u < .23f && v in .18f.. .33f || u > .90f && v > .81f -> sheet("Nhiệm vụ vườn").addView(line(quest()))
                u < .13f && v > .81f -> inventory()
                u in .135f.. .24f && v > .81f -> seeds()
                u in .715f.. .807f && v > .81f -> walkTo(state.plots.indices.firstOrNull { state.plots[it] == null } ?: 0)
                u in .81f.. .90f && v > .81f -> pointToKitchen()
                else -> return false
            }
            return true
        }
        private var inCheckpoint = false
        private fun pointToKitchen() {
            notice("Đi qua cổng và bước vào vòng tròn trước Nhà Bếp.")
            tx = FarmMap.KITCHEN_X / FarmMap.WIDTH
            ty = FarmMap.KITCHEN_Y / FarmMap.HEIGHT
        }
        var farmerX = 1030f / FarmMap.WIDTH
        var farmerY = 716f / FarmMap.HEIGHT
        var tx = farmerX
        var ty = farmerY
        var last = 0L
        var swingEnd = 0L
        var workingPlot = -1
        var lastLabel = ""
        fun targets() = beds
        fun distance(a: Float,b: Float) = hypot((a-farmerX)*width,(b-farmerY)*height)
        fun nearest(): Int {
            val points = targets()
            val i = points.indices.minByOrNull { distance(points[it].first,points[it].second) } ?: return -1
            return if (distance(points[i].first,points[i].second) < min(width,height)*.12f) i else -1
        }
        fun updateAction() {
            val i = nearest()
            val label = when {
                workingPlot >= 0 -> "Đang cuốc đất…"
                i < 0 -> "Đi đến gần để tương tác"
                state.plots[i] != null -> {
                    val sec = state.plots[i]!!.remainingSeconds(System.currentTimeMillis())
                    if (sec == 0L) "Thu hoạch" else "Cây đang lớn • ${sec}s"
                }
                i in state.tilled -> "Gieo hạt"
                else -> "Cuốc đất"
            }
            if (lastLabel != label) {
                action.visibility = if (i >= 0) View.VISIBLE else View.GONE
                action.text = label
                action.isEnabled = i >= 0 && workingPlot < 0 && !label.startsWith("Cây đang")
                lastLabel = label
            }
        }
        fun interact() {
            val i = nearest()
            if (i < 0 || workingPlot >= 0) return
            tx=farmerX; ty=farmerY
            when {
                state.plots[i] != null -> state.harvest(i,System.currentTimeMillis())?.let {
                    onChanged(); notice("Thu được ${FarmState.HARVEST_YIELD} ${it.title}.")
                }
                i in state.tilled -> {
                    val seed = queuedSeed
                    if (seed == null) seeds(i) else {
                        notice(if (onPlant(i,seed)) "Đã gieo ${seed.title}." else "Không đủ vàng.")
                        queuedSeed = null
                    }
                }
                else -> { workingPlot=i; swingEnd=SystemClock.uptimeMillis()+650 }
            }
            updateAction(); invalidate()
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_UP && workingPlot < 0) {
                performClick()
                if (hudTap(e.x/width,e.y/height)) return true
                tx=(e.x/width).coerceIn(.06f,.94f); ty=(e.y/height).coerceIn(.28f,.94f)
                invalidate()
            }
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }

        private fun drawHud(c: Canvas) {
            c.save()
            c.scale(width/1672f,height/941f)
            fun art(l:Int,t:Int,r:Int,b:Int) {
                paint.color=Color.WHITE
                c.drawBitmap(uiArt,Rect(l*uiArt.width/1672,t*uiArt.height/941,r*uiArt.width/1672,b*uiArt.height/941),
                    RectF(l.toFloat(),t.toFloat(),r.toFloat(),b.toFloat()),paint)
            }
            fun pill(l:Float,t:Float,r:Float,b:Float,color:Int) {
                paint.color=color; c.drawRoundRect(RectF(l,t,r,b),20f,20f,paint)
            }
            fun caption(value:String,x:Float,y:Float,size:Float,color:Int) {
                paint.color=color; paint.typeface=Typeface.DEFAULT_BOLD; paint.textAlign=Paint.Align.LEFT
                paint.textSize=size; c.drawText(value,x,y,paint)
            }
            val ink=0xff55341e.toInt()
            val cream=0xffffedca.toInt()
            pill(50f,29f,442f,116f,ink); pill(52f,26f,439f,111f,cream)
            pill(31f,19f,162f,148f,cream)
            paint.color = Color.WHITE
            c.drawBitmap(farmer,Rect(0,0,farmer.width,farmer.height/2),RectF(43f,21f,152f,145f),paint)
            caption("Nông trại",185f,70f,36f,ink)
            caption("Vườn của bạn",185f,99f,24f,ink)
            pill(496f,31f,735f,81f,0xe24e3828.toInt()); art(477,21,540,86)
            caption(gold().toString(),565f,69f,37f,Color.WHITE)
            pill(1508f,25f,1650f,95f,ink); pill(1510f,23f,1648f,89f,cream)
            caption("Về nhà",1524f,67f,31f,ink)
            run {
                art(27,174,374,315)
                pill(100f,234f,319f,300f,cream)
                caption("Trồng đủ 6 luống",102f,260f,23f,ink)
                caption("(${state.plots.count { it != null }} / 6)",103f,291f,23f,ink)
                toolbarCenters.forEachIndexed { i, center ->
                    val src = Rect(toolbar.width*i/5, toolbar.height*198/724,
                        toolbar.width*(i+1)/5, toolbar.height*515/724)
                    val dst = RectF(center-80f,770f,center+80f,887f)
                    paint.color = Color.WHITE
                    c.drawBitmap(toolbar,src,dst,paint)
                    paint.textAlign = Paint.Align.CENTER
                    paint.typeface = Typeface.DEFAULT_BOLD
                    paint.textSize = 28f
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 5f
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = ink
                    c.drawText(toolbarNames[i],center.toFloat(),910f,paint)
                    paint.style = Paint.Style.FILL
                    paint.color = cream
                    c.drawText(toolbarNames[i],center.toFloat(),910f,paint)
                }
            }
            c.restore()
        }

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis()
            val step = (now-last).coerceIn(0,50)*min(width,height)*.00053125f
            last=now
            val d=distance(tx,ty)
            val steering = panel == null && workingPlot < 0 && (stickX != 0f || stickY != 0f)
            val ratio = if (d > 1f) min(1f,step/d) else 0f
            val nextX = if (steering) farmerX + stickX*step/width else farmerX + (tx-farmerX)*ratio
            val nextY = if (steering) farmerY + stickY*step/height else farmerY + (ty-farmerY)*ratio
            val requested = nextX != farmerX || nextY != farmerY
            val previousX = farmerX
            val previousY = farmerY
            if (requested) {
                val result = FarmMap.move(farmerX*FarmMap.WIDTH, farmerY*FarmMap.HEIGHT,
                    (nextX-farmerX)*FarmMap.WIDTH, (nextY-farmerY)*FarmMap.HEIGHT, steering)
                val resolvedX = result.x / FarmMap.WIDTH
                val resolvedY = result.y / FarmMap.HEIGHT
                if (abs(resolvedX-farmerX) > .0001f) facingRight = resolvedX > farmerX
                farmerX = resolvedX
                farmerY = resolvedY
                if (steering || abs(nextX-farmerX) + abs(nextY-farmerY) > .000001f) {
                    tx = farmerX
                    ty = farmerY
                }
            }
            val atKitchen = distance(FarmMap.KITCHEN_X/FarmMap.WIDTH,FarmMap.KITCHEN_Y/FarmMap.HEIGHT) <=
                FarmMap.RADIUS * min(width/FarmMap.WIDTH,height/FarmMap.HEIGHT)
            if (atKitchen && !inCheckpoint && panel == null) {
                post { if (isAttachedToWindow && panel == null && inCheckpoint) kitchen() }
            }
            inCheckpoint = atKitchen
            if (workingPlot >= 0 && now >= swingEnd) {
                state.tilled.add(workingPlot); workingPlot=-1; onChanged(); notice("Đất đã tơi. Chọn Gieo hạt.")
            }
            fun box(l:Float,t:Float,r:Float,b:Float,color:Int) {
                paint.color=color; c.drawRect(l*width,t*height,r*width,b*height,paint)
            }
            val unit=min(width,height).toFloat()
            fun icon(s:String,a:Float,b:Float,size:Float) {
                paint.color=Color.WHITE; paint.textSize=unit*size; paint.textAlign=Paint.Align.CENTER
                c.drawText(s,a*width,b*height,paint)
            }
            paint.color=Color.WHITE
            val viewport = RectF(0f,0f,width.toFloat(),height.toFloat())
            c.drawBitmap(fieldArt,null,viewport,paint)
            val ringX = FarmMap.KITCHEN_X * width / FarmMap.WIDTH
            val ringY = FarmMap.KITCHEN_Y * height / FarmMap.HEIGHT
            val ringRadius = FarmMap.RADIUS * min(width/FarmMap.WIDTH,height/FarmMap.HEIGHT)
            paint.color = 0xaa579d6a.toInt()
            c.drawCircle(ringX,ringY,ringRadius,paint)
            paint.color = 0xffffedab.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = ringRadius*.12f
            c.drawCircle(ringX,ringY,ringRadius,paint)
            paint.style = Paint.Style.FILL
            icon("🍲",ringX/width,(ringY+ringRadius*.47f)/height,ringRadius*1.2f/unit)
            for ((i,pos) in beds.withIndex()) {
                val (a,b) = pos
                val plot = state.plots[i]
                if (plot != null) {
                    val left = plot.remainingSeconds(System.currentTimeMillis())
                    val symbol = if (left==0L) plot.crop.icon else if (left < plot.crop.growSeconds/2) "🌿" else "🌱"
                    for ((dx,dy) in listOf(-.035f to 0f, .032f to 0f, 0f to -.019f,0f to .024f))
                        icon(symbol,a+dx,b+dy,.041f)
                } else if (i in state.tilled) {
                    paint.color=0xaa674122.toInt(); paint.strokeWidth=unit*.006f
                    for (j in -1..1) c.drawLine((a-.038f)*width,(b+.016f+j*.016f)*height,
                        (a+.038f)*width,(b-.016f+j*.016f)*height,paint)
                }
            }
            paint.color=0x47704430; c.drawOval(farmerX*width-unit*.045f,farmerY*height-unit*.013f,farmerX*width+unit*.045f,farmerY*height+unit*.012f,paint)
            val feet = farmerY*height
            val h = unit*.18f
            motion.advance(hypot((farmerX-previousX)*width,(farmerY-previousY)*height)/h)
            motion.draw(c,farmerX*width,feet,h,facingRight)
            if(workingPlot>=0) {
                c.save(); c.rotate((sin(now/66.0)*38).toFloat(),farmerX*width,farmerY*height-unit*.05f)
                icon("⛏️",farmerX+.05f,farmerY-.02f,.08f); c.restore()
            }
            drawHud(c)
            updateAction()
            postInvalidateDelayed(if(steering || distance(tx,ty) > 1f || workingPlot>=0) 16L else 250L)
        }
    }
}


