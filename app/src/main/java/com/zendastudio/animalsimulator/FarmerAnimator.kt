package com.zendastudio.animalsimulator

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.floor

/** Feet stay anchored; only distance actually travelled advances the gait. */
internal class FarmerAnimator(resources: Resources, avatar: Int, private val idle: Bitmap) {
    companion object {
        /** Unified player movement speed in fractions of min(screenWidth, screenHeight) per second. */
        const val UNIFIED_SCREEN_SPEED = 0.28f

        /** Unified joystick placement (~2.8–3cm from bottom-left corner, clear of side menus). */
        const val JOYSTICK_SIZE_DP = 128
        const val JOYSTICK_MARGIN_LEFT_LAND_DP = 78
        const val JOYSTICK_MARGIN_BOTTOM_LAND_DP = 38
        const val JOYSTICK_MARGIN_LEFT_PORT_DP = 42
        const val JOYSTICK_MARGIN_BOTTOM_PORT_DP = 46
    }
    private val female = avatar == R.drawable.farmer_female
    private val sheet = BitmapFactory.decodeResource(resources,
        if (female) R.drawable.farmer_female_motion else R.drawable.farmer_male_motion,
        BitmapFactory.Options().apply { inSampleSize = 2 })
    private val frames = Array(8) { i ->
        Rect((i%4)*sheet.width/4,(i/4)*sheet.height/2,
            (i%4+1)*sheet.width/4,(i/4+1)*sheet.height/2)
    }
    // Per-pose foot baselines and horizontal centers in the original atlas cells.
    private val feet = if (female) intArrayOf(467,462,462,459,471,471,473,477)
        else intArrayOf(409,413,406,414,421,421,419,423)
    private val centers = if (female) intArrayOf(201,201,194,198,200,190,184,196)
        else intArrayOf(233,243,242,242,238,225,218,235)
    private val dest = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var phase = 0f
    private var walking = false

    fun advance(bodyLengths: Float) {
        walking = bodyLengths > .00005f
        if (walking) phase = (phase + bodyLengths * 9f) % 4f else phase = 0f
    }

    fun draw(canvas: Canvas,x: Float,y: Float,height: Float,right: Boolean,lift: Float = 0f,
             handling: Boolean = false) {
        val step = floor(phase).toInt()
        val pose = when {
            handling && lift < .38f -> 4
            handling && lift < .82f -> 5
            lift > 0f -> if (walking && step >= 2) 7 else 6
            walking -> step
            else -> -1
        }
        canvas.save()
        if (right) canvas.scale(-1f,1f,x,y)
        if (pose < 0) {
            val width = height*idle.width/idle.height
            dest.set(x-width/2,y-height,x+width/2,y)
            canvas.drawBitmap(idle,null,dest,paint)
        } else {
            val scale = height / (if (female) 454f else 407f)
            val w = if (female) 384f else 443.5f
            val h = if (female) 512f else 443.5f
            val left = x-centers[pose]*scale
            val top = y-feet[pose]*scale
            dest.set(left,top,left+w*scale,top+h*scale)
            canvas.drawBitmap(sheet,frames[pose],dest,paint)
        }
        canvas.restore()
    }
}
