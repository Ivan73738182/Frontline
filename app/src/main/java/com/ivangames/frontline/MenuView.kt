package com.ivangames.frontline

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.widget.EditText

/** Главное меню (page 0), настройки (page 1), мультиплеер (page 2). */
class MenuView(ctx: Context,
               private val onStart: (Int) -> Unit,
               private val onHost: () -> Unit,
               private val onJoin: (String) -> Unit) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val prefs = ctx.getSharedPreferences("frontline", Context.MODE_PRIVATE)
    private val btn = Array(3) { RectF() }
    private var pressed = -1
    private var page = 0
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

    private fun labels(): Array<String> = when (page) {
        0 -> arrayOf("ИГРАТЬ", "МУЛЬТИПЛЕЕР", "НАСТРОЙКИ")
        1 -> arrayOf(Cfg.volLabel(), "ЧУВСТВИТЕЛЬНОСТЬ: " + sensNames[prefs.getInt("sens", 1).coerceIn(0, 2)], "НАЗАД")
        3 -> arrayOf("ЗИМНЯЯ КАРТА", "ЛЕТНЯЯ КАРТА", "НАЗАД")
        else -> arrayOf("СОЗДАТЬ ИГРУ", "ПОДКЛЮЧИТЬСЯ", "НАЗАД")
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(0xFF1E261A.toInt())
        pt.style = Paint.Style.FILL
        pt.color = 0xFF2B3320.toInt()
        c.drawRect(0f, h * 0.72f, w, h, pt)
        txt(c, "FRONTLINE", w / 2f, h * 0.22f, minOf(56f * d, h * 0.17f), 0xFFC8B560.toInt())
        val sub = when (page) {
            0 -> "Шутер от первого лица"
            1 -> "Настройки"
            3 -> "Выберите карту"
            else -> "Одна Wi-Fi сеть. Ваш IP: " + localIp()
        }
        txt(c, sub, w / 2f, h * 0.22f + 24f * d, 14f * d, 0xFFB8B8A0.toInt())
        val bw = minOf(w * 0.5f, 340f * d)
        val bh = h * 0.13f
        val lb = labels()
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
            txt(c, lb[i], w / 2f, btn[i].centerY() + 7f * d, minOf(19f * d, bh * 0.38f), 0xFFFFFFFF.toInt())
        }
        if (page == 0) txt(c, "Рекорд убийств: " + prefs.getInt("best", 0), w / 2f, h - 12f * d, 12f * d, 0xFFB8B8A0.toInt())
    }

    private fun hit(x: Float, y: Float): Int {
        for (i in 0 until 3) if (btn[i].contains(x, y)) return i
        return -1
    }

    /** Ввод IP хоста. Последний введённый адрес запоминается. */
    private fun askIp() {
        val et = EditText(context)
        et.setText(prefs.getString("ip", ""))
        et.hint = "например 192.168.1.20"
        AlertDialog.Builder(context)
            .setTitle("IP хоста")
            .setView(et)
            .setPositiveButton("ПОДКЛЮЧИТЬСЯ") { _, _ ->
                val ip = et.text.toString().trim()
                if (ip.isNotEmpty()) {
                    prefs.edit().putString("ip", ip).apply()
                    onJoin(ip)
                }
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = hit(e.x, e.y); invalidate() }
            MotionEvent.ACTION_UP -> {
                val p = hit(e.x, e.y)
                if (p == pressed && p >= 0) {
                    Snd.play(Snd.CLICK, 0.6f)
                    when (page) {
                        0 -> when (p) {
                            0 -> page = 3
                            1 -> page = 2
                            2 -> page = 1
                        }
                        3 -> when (p) {
                            0 -> onStart(0)
                            1 -> onStart(1)
                            2 -> page = 0
                        }
                        1 -> when (p) {
                            0 -> Cfg.nextVol(context)
                            1 -> prefs.edit().putInt("sens", (prefs.getInt("sens", 1) + 1) % 3).apply()
                            2 -> page = 0
                        }
                        else -> when (p) {
                            0 -> onHost()
                            1 -> askIp()
                            2 -> page = 0
                        }
                    }
                }
                pressed = -1
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { pressed = -1; invalidate() }
        }
        return true
    }

    /** Кнопка «назад» по системной клавише: из вложенных экранов в главное меню. */
    fun back(): Boolean {
        if (page != 0) { page = 0; invalidate(); return true }
        return false
    }
}
