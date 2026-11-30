package com.ivangames.frontline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Поверх GLSurfaceView: стики, кнопки, полоски, надписи. Также принимает касания. */
class HudView(ctx: Context, private val game: Game, private val onAction: (Int) -> Unit) : View(ctx), Runnable {
    private val d = resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rf = RectF()
    private val btnA = RectF()
    private val btnB = RectF()
    private var pressed = 0

    private var moveId = -1
    private var moveBX = 0f
    private var moveBY = 0f
    private var lookId = -1
    private var lookX = 0f
    private var lookY = 0f
    private var fireId = -1
    private var fireLX = 0f
    private var fireLY = 0f
    private var running = false

    // кнопки: 0 огонь, 1 прицел, 2 прыжок, 3 перезарядка, 4 присесть, 5 меню
    private val bx = FloatArray(12)
    private val by = FloatArray(12)
    private val br = FloatArray(12)
    private val pr = FloatArray(2)
    private val names = arrayOf("ОГОНЬ", "ПРИЦЕЛ", "ПРЫЖОК", "ПЕРЕЗАРЯДКА", "ПРИСЕСТЬ", "МЕНЮ", "ОРУЖИЕ", "ГРАНАТА", "ЛЕЧЕНИЕ", "РАЗВЕДКА", "КАМИКАДЗЕ", "ТАНК")

    private fun layout() {
        val w = width.toFloat()
        val h = height.toFloat()
        bx[0] = w - 85f * d; by[0] = h - 85f * d; br[0] = 44f * d
        bx[1] = w - 115f * d; by[1] = h - 170f * d; br[1] = 28f * d
        bx[2] = w - 48f * d; by[2] = h - 185f * d; br[2] = 26f * d
        bx[3] = w - 185f * d; by[3] = h - 110f * d; br[3] = 30f * d
        bx[4] = w - 170f * d; by[4] = h - 45f * d; br[4] = 28f * d
        bx[5] = 36f * d; by[5] = 36f * d; br[5] = 22f * d
        bx[6] = w - 250f * d; by[6] = h - 45f * d; br[6] = 26f * d
        bx[7] = w - 262f * d; by[7] = h - 118f * d; br[7] = 28f * d
        bx[8] = w - 330f * d; by[8] = h - 45f * d; br[8] = 26f * d
        bx[9] = w - 410f * d; by[9] = h - 45f * d; br[9] = 26f * d
        bx[10] = w - 330f * d; by[10] = h - 118f * d; br[10] = 28f * d
        bx[11] = w - 410f * d; by[11] = h - 118f * d; br[11] = 26f * d
    }

    private fun txt(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, al: Paint.Align) {
        pt.style = Paint.Style.FILL
        pt.textSize = size
        pt.textAlign = al
        pt.typeface = Typeface.DEFAULT_BOLD
        pt.color = 0xAA000000.toInt()
        c.drawText(s, x + 1.5f, y + 1.5f, pt)
        pt.color = col
        c.drawText(s, x, y, pt)
    }

    private fun fill(col: Int): Paint { pt.style = Paint.Style.FILL; pt.color = col; return pt }
    private fun stroke(col: Int, w: Float): Paint { pt.style = Paint.Style.STROKE; pt.color = col; pt.strokeWidth = w; return pt }

    private fun drawBtn(c: Canvas, i: Int, active: Boolean) {
        c.drawCircle(bx[i], by[i], br[i], fill(if (active) 0x88FFFFFF.toInt() else 0x44FFFFFF))
        c.drawCircle(bx[i], by[i], br[i], stroke(0xCCFFFFFF.toInt(), 2.5f * d))
        val size = if (i == 0) 13f * d else if (i == 3 || i == 6) 7.5f * d else 8.5f * d
        txt(c, names[i], bx[i], by[i] + size * 0.35f, size, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        layout()
        // красная вспышка при попадании
        if (game.hurtT > 0f) c.drawRect(0f, 0f, w, h, fill(((min(1f, game.hurtT / 0.7f) * 90f).toInt() shl 24) or 0xFF0000))
        if (game.hp < 30f && !game.me.dead) {
            val a = (30f + 25f * sin(game.time * 6f)).toInt()
            c.drawRect(0f, 0f, w, h, fill((a shl 24) or 0xFF0000))
        }
        // солнце летней карты (рисуется поверх, над небом)
        if (game.world.summer) {
            c.drawCircle(w - 60f * d, 150f * d, 60f * d, fill(0x33FFF3B0))
            c.drawCircle(w - 60f * d, 150f * d, 26f * d, fill(0xFFFFF59D.toInt()))
        }
        // прицел
        val cx = w / 2f
        val cy = h / 2f
        val gap = 5f * d
        val len = 8f * d
        val cc = if (game.ads > 0.5f) 0xFFFF4040.toInt() else 0xCCFFFFFF.toInt()
        c.drawLine(cx - gap - len, cy, cx - gap, cy, stroke(cc, 2f * d))
        c.drawLine(cx + gap, cy, cx + gap + len, cy, stroke(cc, 2f * d))
        c.drawLine(cx, cy - gap - len, cx, cy - gap, stroke(cc, 2f * d))
        c.drawLine(cx, cy + gap, cx, cy + gap + len, stroke(cc, 2f * d))
        c.drawCircle(cx, cy, 1.5f * d, fill(cc))
        if (game.hitMarkT > 0f) {
            val col = if (game.hitHead) 0xFFFF3030.toInt() else 0xFFFFFFFF.toInt()
            val o = 8f * d
            val q = 16f * d
            c.drawLine(cx - q, cy - q, cx - o, cy - o, stroke(col, 3f * d))
            c.drawLine(cx + q, cy - q, cx + o, cy - o, stroke(col, 3f * d))
            c.drawLine(cx - q, cy + q, cx - o, cy + o, stroke(col, 3f * d))
            c.drawLine(cx + q, cy + q, cx + o, cy + o, stroke(col, 3f * d))
        }
        // здоровье
        val hx = 72f * d
        val hy = 18f * d
        val hw = 150f * d
        val hh = 14f * d
        rf.set(hx, hy, hx + hw, hy + hh)
        c.drawRoundRect(rf, 5f * d, 5f * d, fill(0x99000000.toInt()))
        val fr = (game.hp / 100f).coerceIn(0f, 1f)
        rf.set(hx, hy, hx + hw * fr, hy + hh)
        c.drawRoundRect(rf, 5f * d, 5f * d, fill(if (fr > 0.5f) 0xFF66BB6A.toInt() else if (fr > 0.25f) 0xFFFFCA28.toInt() else 0xFFEF5350.toInt()))
        txt(c, "" + max(0, game.hp.toInt()), hx + 6f * d, hy + 11f * d, 11f * d, 0xFFFFFFFF.toInt(), Paint.Align.LEFT)
        if (game.netInfo.isNotEmpty()) txt(c, game.netInfo, hx, hy + hh + 16f * d, 11f * d, 0xFFFFFFFF.toInt(), Paint.Align.LEFT)
        // патроны
        txt(c, game.ammo.toString() + " / " + game.reserve, w - 20f * d, 34f * d, 18f * d, 0xFFFFFFFF.toInt(), Paint.Align.RIGHT)
        txt(c, game.weaponName, w - 20f * d, 52f * d, 11f * d, 0xFFFFE082.toInt(), Paint.Align.RIGHT)
        // счёт
        txt(c, "СВОИ " + game.aliveFriends + "   ВРАГИ " + game.aliveEnemies, w / 2f, 24f * d, 15f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        txt(c, "Убито: " + game.kills, w / 2f, 42f * d, 11f * d, 0xFFFFE082.toInt(), Paint.Align.CENTER)
        txt(c, "БЕЛЫЕ " + game.ticketsW + "   КРАСНЫЕ " + game.ticketsR, w / 2f, 62f * d, 13f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        // отметки разведанных врагов: видны через стены
        for (s in game.soldiers) {
            if (s.team != 1 || s.dead || s.revealT <= 0f) continue
            if (game.project(s.x, s.y + 1.0f, s.z, pr)) {
                c.drawCircle((pr[0] + 1f) / 2f * w, (1f - pr[1]) / 2f * h, 10f * d, stroke(0xFFFF5252.toInt(), 2f * d))
            }
        }
        if (game.msgT > 0f) txt(c, game.msg, w / 2f, h * 0.3f, 20f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        if (game.reloadT > 0f) {
            val p = 1f - game.reloadT / game.reloadMax
            rf.set(cx - 50f * d, cy + 40f * d, cx + 50f * d, cy + 46f * d)
            c.drawRoundRect(rf, 3f * d, 3f * d, fill(0x99000000.toInt()))
            rf.set(cx - 50f * d, cy + 40f * d, cx - 50f * d + 100f * d * p, cy + 46f * d)
            c.drawRoundRect(rf, 3f * d, 3f * d, fill(0xFFFFD54F.toInt()))
            txt(c, "ПЕРЕЗАРЯДКА", cx, cy + 62f * d, 12f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        }
        if (!game.me.dead && game.state == 0) {
            // левый стик
            val R = 52f * d
            if (moveId != -1) {
                c.drawCircle(moveBX, moveBY, R, fill(0x22FFFFFF))
                c.drawCircle(moveBX, moveBY, R, stroke(0x88FFFFFF.toInt(), 2f * d))
                c.drawCircle(moveBX + Input.moveX * R, moveBY - Input.moveY * R, 22f * d, fill(0xAAFFFFFF.toInt()))
            } else {
                c.drawCircle(95f * d, h - 95f * d, R, fill(0x18FFFFFF))
                c.drawCircle(95f * d, h - 95f * d, R, stroke(0x66FFFFFF, 2f * d))
                c.drawCircle(95f * d, h - 95f * d, 22f * d, fill(0x55FFFFFF))
            }
            if (game.seated) {
                drawBtn(c, 0, Input.fire)
                names[11] = "ВЫЙТИ"; drawBtn(c, 11, false)
                txt(c, game.tankInfo, w / 2f, h * 0.2f, 14f * d, 0xFFFFE082.toInt(), Paint.Align.CENTER)
            } else if (!game.piloting) {
                drawBtn(c, 0, Input.fire)
                drawBtn(c, 1, game.adsOnFlag)
                drawBtn(c, 2, false)
                drawBtn(c, 3, game.reloadT > 0f)
                drawBtn(c, 4, game.crouchFlag)
            } else {
                txt(c, "ТАП СПРАВА - " + (if (game.pilotKind == 1) "ПОДРЫВ" else "ОТПУСТИТЬ ДРОН"), w / 2f, h * 0.2f, 14f * d, 0xFFFFE082.toInt(), Paint.Align.CENTER)
                txt(c, "ПРОЧНОСТЬ ДРОНА: " + game.pilotHp, w / 2f, h * 0.2f + 18f * d, 12f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            }
        }
        if (!game.piloting && !game.seated) drawBtn(c, 5, false)
        if (!game.me.dead && game.state == 0 && !game.piloting && !game.seated) {
            drawBtn(c, 6, false)
            drawBtn(c, 7, false)
            drawBtn(c, 8, game.healPct > 0f)
            drawBtn(c, 9, game.scoutReady)
            drawBtn(c, 10, game.kamiLeft > 0)
            if (game.nearTank) { names[11] = "ТАНК"; drawBtn(c, 11, false) }
            txt(c, "x" + game.kamiLeft, bx[10], by[10] - br[10] - 4f * d, 12f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            if (!game.scoutReady) txt(c, "" + (game.scoutCd + 0.99f).toInt() + "с", bx[9], by[9] - br[9] - 4f * d, 12f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            txt(c, "x" + game.grenades, bx[7], by[7] - br[7] - 4f * d, 12f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            if (game.healPct > 0f) {
                rf.set(bx[8] - 40f * d, by[8] + br[8] + 6f * d, bx[8] - 40f * d + 80f * d * game.healPct, by[8] + br[8] + 11f * d)
                c.drawRoundRect(rf, 3f * d, 3f * d, fill(0xFF66BB6A.toInt()))
            }
            var wy = 70f * d
            if (game.legHurt) { txt(c, "НОГА РАНЕНА", w - 20f * d, wy, 11f * d, 0xFFEF9A9A.toInt(), Paint.Align.RIGHT); wy += 14f * d }
            if (game.armHurt) { txt(c, "РУКА РАНЕНА: ПРИЦЕЛ ДРОЖИТ", w - 20f * d, wy, 11f * d, 0xFFEF9A9A.toInt(), Paint.Align.RIGHT) }
        }
        if (Input.paused) overlay(c, w, h, "ПАУЗА", "", "ПРОДОЛЖИТЬ", "В МЕНЮ")
        else if (game.state == 1) overlay(c, w, h, "ПОБЕДА", "Убито врагов: " + game.kills, "ЗАНОВО", "В МЕНЮ")
        else if (game.state == 2) overlay(c, w, h, "ВЫ ПОГИБЛИ", "Убито врагов: " + game.kills, "ЗАНОВО", "В МЕНЮ")
        else if (game.state == 3) overlay(c, w, h, "ПОРАЖЕНИЕ", "Билеты армии исчерпаны", "ЗАНОВО", "В МЕНЮ")
    }

    private fun overlay(c: Canvas, w: Float, h: Float, title: String, sub: String, a: String, b: String) {
        c.drawRect(0f, 0f, w, h, fill(0xBB000000.toInt()))
        txt(c, title, w / 2f, h * 0.27f, min(38f * d, h * 0.11f), 0xFFC8B560.toInt(), Paint.Align.CENTER)
        if (sub.isNotEmpty()) txt(c, sub, w / 2f, h * 0.27f + 28f * d, 15f * d, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        val bw = min(300f * d, w * 0.5f)
        val bh = min(52f * d, h * 0.14f)
        btnA.set(w / 2f - bw / 2f, h * 0.45f, w / 2f + bw / 2f, h * 0.45f + bh)
        btnB.set(w / 2f - bw / 2f, h * 0.45f + bh + 14f * d, w / 2f + bw / 2f, h * 0.45f + bh * 2f + 14f * d)
        for (i in 0 until 2) {
            val r = if (i == 0) btnA else btnB
            c.drawRoundRect(r, 14f * d, 14f * d, fill(if (pressed == i + 1) 0xFF3E4A2E.toInt() else 0xFF2B3320.toInt()))
            c.drawRoundRect(r, 14f * d, 14f * d, stroke(0xFFC8B560.toInt(), 3f * d))
            txt(c, if (i == 0) a else b, r.centerX(), r.centerY() + 7f * d, min(19f * d, bh * 0.4f), 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        }
    }

    private var lookMoved = 0f
    private var lookDownT = 0L

    private fun overlayOn(): Boolean = Input.paused || game.state != 0

    private fun hitBtn(i: Int, x: Float, y: Float): Boolean = hypot(x - bx[i], y - by[i]) < br[i] + 8f * d

    private fun down(id: Int, x: Float, y: Float) {
        if (overlayOn()) {
            pressed = if (btnA.contains(x, y)) 1 else if (btnB.contains(x, y)) 2 else 0
            return
        }
        if (game.piloting || game.seated) {
            if (hitBtn(11, x, y)) { Input.evTank = true; return }
            if (game.seated && hitBtn(0, x, y)) { if (fireId == -1) { fireId = id; fireLX = x; fireLY = y; Input.fire = true }; return }
            // при управлении дроном или танком видны только джойстик; тап по правой части экрана = действие дрона
            if (x < width * 0.45f && y > height * 0.2f) {
                if (moveId == -1) { moveId = id; moveBX = x; moveBY = y; Input.moveX = 0f; Input.moveY = 0f }
            } else if (lookId == -1) {
                lookId = id; lookX = x; lookY = y; lookMoved = 0f; lookDownT = System.currentTimeMillis()
            }
            return
        }
        if (hitBtn(5, x, y)) { Input.paused = true; Input.clear(); moveId = -1; lookId = -1; fireId = -1; return }
        if (game.me.dead) return
        if (hitBtn(0, x, y)) { if (fireId == -1) { fireId = id; fireLX = x; fireLY = y; Input.fire = true }; return }
        if (hitBtn(1, x, y)) { Input.evAds = true; return }
        if (hitBtn(2, x, y)) { Input.evJump = true; return }
        if (hitBtn(3, x, y)) { Input.evReload = true; return }
        if (hitBtn(4, x, y)) { Input.evCrouch = true; return }
        if (hitBtn(6, x, y)) { Input.evSwap = true; return }
        if (hitBtn(7, x, y)) { Input.evGrenade = true; return }
        if (hitBtn(8, x, y)) { Input.evHeal = true; return }
        if (hitBtn(9, x, y)) { Input.evScout = true; return }
        if (hitBtn(10, x, y)) { Input.evKami = true; return }
        if (hitBtn(11, x, y)) { Input.evTank = true; return }
        if (x < width * 0.45f && y > height * 0.2f) {
            if (moveId == -1) { moveId = id; moveBX = x; moveBY = y; Input.moveX = 0f; Input.moveY = 0f }
        } else if (lookId == -1) {
            lookId = id; lookX = x; lookY = y
        }
    }

    private fun move(id: Int, x: Float, y: Float) {
        if (id == moveId) {
            val R = 52f * d
            var dx = (x - moveBX) / R
            var dy = (y - moveBY) / R
            val m = hypot(dx, dy)
            if (m > 1f) { dx /= m; dy /= m }
            Input.moveX = dx
            Input.moveY = -dy
        } else if (id == lookId) {
            lookMoved += hypot(x - lookX, y - lookY)
            Input.addLook(x - lookX, y - lookY)
            lookX = x; lookY = y
        } else if (id == fireId) {
            Input.addLook(x - fireLX, y - fireLY)
            fireLX = x; fireLY = y
        }
    }

    private fun up(id: Int, x: Float, y: Float) {
        if (overlayOn()) {
            val hit = if (btnA.contains(x, y)) 1 else if (btnB.contains(x, y)) 2 else 0
            if (hit != 0 && hit == pressed) {
                if (hit == 2) onAction(2)
                else if (game.state == 0) { Input.paused = false; Input.clear() }
                else onAction(1)
            }
            pressed = 0
            return
        }
        if (id == moveId) { moveId = -1; Input.moveX = 0f; Input.moveY = 0f }
        if (id == lookId) {
            if (game.piloting && lookMoved < 25f * d && System.currentTimeMillis() - lookDownT < 350L) {
                if (game.pilotKind == 1) Input.evDetonate = true else Input.evScout = true
            }
            lookId = -1
        }
        if (id == fireId) { fireId = -1; Input.fire = false }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_CANCEL -> {
                moveId = -1; lookId = -1; fireId = -1; pressed = 0
                Input.clear()
            }
        }
        return true
    }

    override fun run() {
        if (!running) return
        invalidate()
        postOnAnimation(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        postOnAnimation(this)
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }
}
