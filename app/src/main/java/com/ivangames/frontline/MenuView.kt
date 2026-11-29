package com.ivangames.frontline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

class MenuView(ctx: Context, private val onStart: () -> Unit) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val prefs = ctx.getSharedPreferences("frontline", Context.MODE_PRIVATE)
    private val btn = Array(3) { RectF() }
    private var pressed = -1
    private val sensNames = arrayOf("НИЗКАЯ", "СРЕДНЯЯ", "ВЫСОКАЯ")

    private fun txt(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int) {
        pt.style = Paint.Style.FILL
        pt.textSize = size
        pt.textAlign = Paint.Align.CENTER
        pt.typeface = Typeface.DEFAULT_BOLD
        pt.color = 0xAA000000.toInt()
        c.drawText(s, x + 2f, y + 2f, pt)
        pt.color = col
        c.drawText(s, x, y, pt)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(0xFF1E261A.toInt())
        pt.style = Paint.Style.FILL
        pt.color = 0xFF2B3320.toInt()
        c.drawRect(0f, h * 0.72f, w, h, pt)
        txt(c, "FRONTLINE", w / 2f, h * 0.22f, minOf(56f * d, h * 0.17f), 0xFFC8B560.toInt())
        txt(c, "Шутер от первого лица", w / 2f, h * 0.22f + 24f * d, 14f * d, 0xFFB8B8A0.toInt())
        val bw = minOf(w * 0.5f, 320f * d)
        val bh = h * 0.13f
        val sens = prefs.getInt("sens", 1).coerceIn(0, 2)
        val labels = arrayOf("В БОЙ", Cfg.volLabel(), "ЧУВСТВИТЕЛЬНОСТЬ: " + sensNames[sens])
        for (i in 0 until 3) {
            val top = h * 0.4f + i * (bh + 12f * d)
            btn[i].set(w / 2f - bw / 2f, top, w / 2f + bw / 2f, top + bh)
            pt.style = Paint.Style.FILL
            pt.color = if (pressed == i) 0xFF3E4A2E.toInt() else 0xFF2B3320.toInt()
            c.drawRoundRect(btn[i], 14f * d, 14f * d, pt)
            pt.style = Paint.Style.STROKE
            pt.strokeWidth = 3f * d
            pt.color = 0xFFC8B560.toInt()
            c.drawRoundRect(btn[i], 14f * d, 14f * d, pt)
            txt(c, labels[i], w / 2f, btn[i].centerY() + 7f * d, minOf(19f * d, bh * 0.38f), 0xFFFFFFFF.toInt())
        }
        txt(c, "Рекорд убийств: " + prefs.getInt("best", 0), w / 2f, h - 12f * d, 12f * d, 0xFFB8B8A0.toInt())
    }

    private fun hit(x: Float, y: Float): Int {
        for (i in 0 until 3) if (btn[i].contains(x, y)) return i
        return -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = hit(e.x, e.y); invalidate() }
            MotionEvent.ACTION_UP -> {
                val p = hit(e.x, e.y)
                if (p == pressed && p >= 0) {
                    Snd.play(Snd.CLICK, 0.6f)
                    when (p) {
                        0 -> onStart()
                        1 -> Cfg.nextVol(context)
                        else -> prefs.edit().putInt("sens", (prefs.getInt("sens", 1) + 1) % 3).apply()
                    }
                }
                pressed = -1
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { pressed = -1; invalidate() }
        }
        return true
    }
}
