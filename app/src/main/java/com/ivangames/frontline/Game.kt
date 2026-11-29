package com.ivangames.frontline

import android.opengl.GLES20
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class Part(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float,
           var life: Float, val maxLife: Float, val size: Float, val kind: Int)

class Game(val world: World, private val sensK: Float, private val sfx: (Int, Float, Float) -> Unit) {
    companion object {
        const val MAG = 30
        const val RELOAD_T = 2.3f
        const val SND_SHOT = 0
        const val SND_HIT = 2
        const val SND_CLICK = 3
    }

    private val rnd = Random(System.nanoTime())
    val soldiers = ArrayList<Soldier>()
    lateinit var me: Soldier
    private val parts = ArrayList<Part>()
    private val decX = FloatArray(260)
    private val decZ = FloatArray(260)
    private val decS = FloatArray(260)
    private var decN = 0
    private var decI = 0

    var aspect = 1.8f
    var yaw = 0f
    var pitch = 0f
    private var vy = 0f
    var onGround = true
    var ammo = MAG
    var reserve = 210
    var reloadT = 0f
    private var fireT = 0f
    private var flashT = 0f
    private var recoil = 0f
    var ads = 0f
    private var adsOn = false
    var crouch = 0f
    private var crouchOn = false
    private var bob = 0f
    private var moveLen = 0f
    private var regenT = 0f
    var hurtT = 0f
    var hurtAng = 0f
    var hitMarkT = 0f
    var hitHead = false
    var msg = ""
    var msgT = 0f
    var kills = 0
    var state = 0          // 0 бой, 1 победа, 2 погиб
    private var stateT = 0f
    var aliveFriends = 0
    var aliveEnemies = 0
    var time = 0f

    val dbgShots = IntArray(2)
    val dbgHits = IntArray(2)
    val dbgSee = IntArray(2)
    private val lookBuf = FloatArray(2)
    private val tmpP = FloatArray(2)
    private val hitOut = IntArray(1)

    val hp: Float get() = me.hp
    val adsOnFlag: Boolean get() = adsOn
    val crouchFlag: Boolean get() = crouchOn

    init { reset() }

    private fun rf(): Float = rnd.nextFloat()
    private fun rr(a: Float, b: Float): Float = a + rnd.nextFloat() * (b - a)

    fun reset() {
        soldiers.clear(); parts.clear()
        decN = 0; decI = 0
        me = Soldier(0f, -95f, 0, true)
        me.yaw = 0f
        soldiers.add(me)
        for (i in 0 until 6) {
            val s = Soldier(-17f + i * 7f + rr(-1f, 1f), -92f - rf() * 6f, 0, false)
            s.yaw = 0f; s.skin = rnd.nextInt(3); s.think = rf() * 0.3f
            tmpP[0] = s.x; tmpP[1] = s.z; world.resolve(tmpP, 0.5f, 0f); s.x = tmpP[0]; s.z = tmpP[1]
            soldiers.add(s)
        }
        for (i in 0 until 8) {
            val s = Soldier(-28f + i * 8f + rr(-1f, 1f), 92f + rf() * 6f, 1, false)
            s.yaw = PIF; s.skin = rnd.nextInt(3); s.think = rf() * 0.3f
            tmpP[0] = s.x; tmpP[1] = s.z; world.resolve(tmpP, 0.5f, 0f); s.x = tmpP[0]; s.z = tmpP[1]
            soldiers.add(s)
        }
        yaw = 0f; pitch = 0f; vy = 0f; onGround = true
        ammo = MAG; reserve = 210; reloadT = 0f; fireT = 0f; flashT = 0f; recoil = 0f
        ads = 0f; adsOn = false; crouch = 0f; crouchOn = false
        hurtT = 0f; hitMarkT = 0f; msg = ""; msgT = 0f; kills = 0; state = 0; stateT = 0f
        regenT = 0f; time = 0f
        Input.clear()
        msg = "ЗАЧИСТИ ТЕРРИТОРИЮ"; msgT = 3f
    }

    // ------------------------------------------------------------ логика

    fun update(dtIn: Float) {
        if (Input.paused) return
        val dt = min(dtIn, 0.05f)
        time += dt
        if (msgT > 0f) msgT -= dt
        if (hurtT > 0f) hurtT -= dt
        if (hitMarkT > 0f) hitMarkT -= dt
        if (flashT > 0f) flashT -= dt
        if (state == 0 && !me.dead) playerUpdate(dt)
        else { Input.takeLook(lookBuf); Input.evJump = false; Input.evReload = false; Input.evAds = false; Input.evCrouch = false }
        me.yaw = yaw
        for (s in soldiers) if (!s.isPlayer) botUpdate(s, dt)
        if (me.dead) {
            me.deadT += dt
        }
        updateParts(dt)
        var f = 0
        var e = 0
        for (s in soldiers) {
            if (s.dead) continue
            if (s.team == 0) f++ else e++
        }
        aliveFriends = f; aliveEnemies = e
        if (state == 0) {
            if (me.dead) { stateT += dt; if (stateT > 1.4f) state = 2 }
            else if (e == 0) { stateT += dt; if (stateT > 1.0f) state = 1 }
        }
    }

    private fun eyeH(): Float = 1.65f - 0.6f * crouch

    private fun playerUpdate(dt: Float) {
        Input.takeLook(lookBuf)
        val k = 0.0042f * sensK * (1f - 0.55f * ads)
        yaw -= lookBuf[0] * k
        pitch -= lookBuf[1] * k
        if (pitch > 1.45f) pitch = 1.45f
        if (pitch < -1.45f) pitch = -1.45f

        if (Input.evAds) { Input.evAds = false; adsOn = !adsOn }
        if (Input.evCrouch) { Input.evCrouch = false; crouchOn = !crouchOn }
        ads += ((if (adsOn) 1f else 0f) - ads) * min(1f, dt * 12f)
        crouch += ((if (crouchOn) 1f else 0f) - crouch) * min(1f, dt * 10f)

        var mx = Input.moveX
        var my = Input.moveY
        val len = hypot(mx, my)
        if (len > 1f) { mx /= len; my /= len }
        moveLen = min(1f, len)
        val sp = 4.4f * (1f - 0.5f * crouch) * (1f - 0.35f * ads)
        val fx = sin(yaw); val fz = cos(yaw)
        val rx = -cos(yaw); val rz = sin(yaw)
        tmpP[0] = me.x + (fx * my + rx * mx) * sp * dt
        tmpP[1] = me.z + (fz * my + rz * mx) * sp * dt
        world.resolve(tmpP, 0.4f, me.y)
        me.x = tmpP[0]; me.z = tmpP[1]

        val g = world.groundAt(me.x, me.z, me.y)
        if (Input.evJump) {
            Input.evJump = false
            if (onGround && crouch < 0.5f) { vy = 5.6f; onGround = false }
        }
        vy -= 14f * dt
        me.y += vy * dt
        if (me.y <= g && vy <= 0f) { me.y = g; vy = 0f; onGround = true } else if (me.y > g + 0.02f) onGround = false
        if (onGround) bob += moveLen * sp * dt * 2.2f
        recoil = max(0f, recoil - dt * 6f)

        // перезарядка
        if (Input.evReload) {
            Input.evReload = false
            if (reloadT <= 0f && ammo < MAG && reserve > 0) startReload()
        }
        if (reloadT > 0f) {
            reloadT -= dt
            if (reloadT <= 0f) {
                val take = min(MAG - ammo, reserve)
                ammo += take; reserve -= take
            }
        }
        fireT -= dt
        if (Input.fire && reloadT <= 0f && fireT <= 0f) {
            if (ammo > 0) shoot()
            else if (reserve > 0) startReload()
            else { fireT = 0.4f; sfx(SND_CLICK, 0.5f, 1f); msg = "НЕТ ПАТРОНОВ"; msgT = 1f }
        }
        // медленная регенерация
        if (regenT > 0f) regenT -= dt
        else if (me.hp < 100f) me.hp = min(100f, me.hp + 1.5f * dt)
        if (me.hitT > 0f) me.hitT -= dt
    }

    private fun startReload() {
        reloadT = RELOAD_T
        sfx(SND_CLICK, 0.7f, 0.8f)
    }

    private fun shoot() {
        ammo--
        fireT = 0.095f
        recoil = min(1.6f, recoil + 1f)
        flashT = 0.05f
        val spreadDeg = (0.25f + moveLen * 0.9f + (if (onGround) 0f else 2.5f)) * (1f - 0.6f * ads) * (1f - 0.3f * crouch)
        val sp = spreadDeg * 0.01745f
        val yw = yaw + (rf() - 0.5f) * 2f * sp
        val pt = pitch + (rf() - 0.5f) * 2f * sp
        val cp = cos(pt)
        val dx = sin(yw) * cp
        val dy = sin(pt)
        val dz = cos(yw) * cp
        pitch += (0.006f + rf() * 0.004f) * (1f - 0.4f * ads)
        yaw += (rf() - 0.5f) * 0.006f
        fireRay(me, me.x, me.y + eyeH(), me.z, dx, dy, dz, 22f)
        sfx(SND_SHOT, 0.9f, 0.95f + rf() * 0.1f)
    }

    private fun sfxAt(id: Int, x: Float, z: Float, base: Float) {
        val d = hypot(x - me.x, z - me.z)
        val v = base / (1f + d * 0.06f)
        if (v > 0.03f) sfx(id, min(1f, v), 0.9f + rf() * 0.2f)
    }

    private fun fireRay(shooter: Soldier, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, dmg: Float) {
        val maxT = 250f
        val tw = world.ray(ox, oy, oz, dx, dy, dz, maxT)
        var bestT = tw
        var bestS: Soldier? = null
        var bestPart = 0
        for (s in soldiers) {
            if (s === shooter || s.dead || s.team == shooter.team) continue
            val cx = s.x - ox; val cy = s.y + 0.9f - oy; val cz = s.z - oz
            val tc = cx * dx + cy * dy + cz * dz
            if (tc < 0f || tc > bestT + 1f) continue
            val perp = cx * cx + cy * cy + cz * cz - tc * tc
            if (perp > 2.25f) continue
            val t = raySoldier(s, ox, oy, oz, dx, dy, dz, bestT, hitOut)
            if (t >= 0f && t < bestT) { bestT = t; bestS = s; bestPart = hitOut[0] }
        }
        val px = ox + dx * bestT; val py = oy + dy * bestT; val pz = oz + dz * bestT
        if (bestS != null) {
            val mult = when (bestPart) { 0 -> 3.6f; 1 -> 1f; else -> 0.6f }
            hit(bestS, shooter, dmg * mult, bestPart, px, py, pz, dx, dy, dz)
        } else if (tw < maxT) {
            for (i in 0 until 4) addPart(px, py, pz, -dx * 1.5f + rr(-1.5f, 1.5f), rr(0.5f, 2.5f), -dz * 1.5f + rr(-1.5f, 1.5f), rr(0.3f, 0.6f), 0.12f, 1)
            if (shooter === me) sfxAt(SND_HIT, px, pz, 0.25f)
        }
    }

    private fun addPart(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, kind: Int) {
        if (parts.size > 520) return
        parts.add(Part(x, y, z, vx, vy, vz, life, life, size, kind))
    }

    private fun addDecal(x: Float, z: Float, s: Float) {
        decX[decI] = x; decZ[decI] = z; decS[decI] = s
        decI = (decI + 1) % decX.size
        if (decN < decX.size) decN++
    }

    private fun hit(s: Soldier, shooter: Soldier, dmg: Float, part: Int, px: Float, py: Float, pz: Float, dx: Float, dy: Float, dz: Float) {
        dbgHits[shooter.team]++
        s.hp -= dmg
        s.hitT = 0.12f
        val n = if (part == 0) 16 else 9
        for (i in 0 until n) addPart(px, py, pz, dx * rr(0.5f, 3f) + rr(-1.5f, 1.5f), rr(0.3f, 2.8f), dz * rr(0.5f, 3f) + rr(-1.5f, 1.5f), rr(0.5f, 1.0f), rr(0.04f, 0.09f), 0)
        if (shooter === me) { hitMarkT = 0.25f; hitHead = part == 0 }
        if (s.isPlayer) {
            hurtT = 0.7f
            hurtAng = atan2(shooter.x - s.x, shooter.z - s.z) - yaw
            regenT = 6f
        } else if (s.hp > 0f) {
            s.tgt = shooter; s.seeT = 0f; s.lx = shooter.x; s.lz = shooter.z
        }
        sfxAt(SND_HIT, s.x, s.z, 0.6f)
        if (s.hp <= 0f && !s.dead) die(s, shooter, part)
    }

    private fun die(s: Soldier, shooter: Soldier, part: Int) {
        s.dead = true; s.deadT = 0f; s.hp = 0f; s.burst = 0
        for (i in 0 until 10) addPart(s.x, s.y + 1.0f, s.z, rr(-2f, 2f), rr(0.5f, 3f), rr(-2f, 2f), rr(0.5f, 1f), rr(0.05f, 0.1f), 0)
        if (shooter === me && s.team != me.team) {
            kills++
            msg = if (part == 0) "ПОПАДАНИЕ В ГОЛОВУ" else "ВРАГ УНИЧТОЖЕН"
            msgT = 1.6f
        }
        if (s.isPlayer) { msg = "ВЫ ПОГИБЛИ"; msgT = 3f; Input.fire = false }
    }

    private fun updateParts(dt: Float) {
        var i = 0
        while (i < parts.size) {
            val p = parts[i]
            p.life -= dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            if (p.kind == 0) {
                p.vy -= 9.8f * dt
                if (p.y <= 0.02f) { if (rf() < 0.5f) addDecal(p.x, p.z, rr(0.12f, 0.35f)); p.life = 0f }
            } else {
                p.vx *= 0.96f; p.vz *= 0.96f; p.vy *= 0.96f
            }
            if (p.life <= 0f) { parts[i] = parts[parts.size - 1]; parts.removeAt(parts.size - 1) } else i++
        }
    }

    // ------------------------------------------------------------ боты

    private fun turn(s: Soldier, want: Float, maxStep: Float) {
        val d = normAng(want - s.yaw)
        s.yaw += if (d > maxStep) maxStep else if (d < -maxStep) -maxStep else d
    }

    private fun pickTarget(s: Soldier) {
        var best: Soldier? = null
        var bd = 80f
        for (t in soldiers) {
            if (t.dead || t.team == s.team) continue
            val dx = t.x - s.x; val dz = t.z - s.z
            val d = hypot(dx, dz)
            if (d >= bd) continue
            val ox = s.x; val oy = 1.55f; val oz = s.z
            val tx = t.x; val ty = t.y + 1.2f; val tz = t.z
            val vx = tx - ox; val vy = ty - oy; val vz = tz - oz
            val l = sqrt(vx * vx + vy * vy + vz * vz)
            val w = world.ray(ox, oy, oz, vx / l, vy / l, vz / l, l)
            if (w >= l - 0.3f) { best = t; bd = d }
        }
        if (best != null) {
            dbgSee[s.team]++
            s.tgt = best; s.seeT = 0.6f; s.lx = best.x; s.lz = best.z
        }
    }

    private fun newWaypoint(s: Soldier) {
        if (s.team == 0 && rf() < 0.4f && !me.dead) {
            s.wpx = me.x + rr(-12f, 12f); s.wpz = me.z + rr(8f, 30f)
        } else {
            s.wpx = rr(-70f, 70f)
            s.wpz = if (s.team == 0) rr(20f, 95f) else -rr(20f, 95f)
        }
        s.wpT = rr(8f, 14f)
    }

    private fun botMove(s: Soldier, vxIn: Float, vzIn: Float, dt: Float) {
        var vx = vxIn
        var vz = vzIn
        if (s.avoid > 0f) {
            s.avoid -= dt
            val a = s.avoidSide * 1.4f
            val c = cos(a); val sn = sin(a)
            val nx = vx * c - vz * sn
            val nz = vx * sn + vz * c
            vx = nx; vz = nz
        }
        val ox = s.x; val oz = s.z
        tmpP[0] = ox + vx * dt; tmpP[1] = oz + vz * dt
        world.resolve(tmpP, 0.4f, 0f)
        for (o in soldiers) {
            if (o === s || o.dead) continue
            val dx = tmpP[0] - o.x; val dz = tmpP[1] - o.z
            val d2 = dx * dx + dz * dz
            if (d2 < 0.64f && d2 > 1e-6f) {
                val d = sqrt(d2)
                val push = (0.8f - d) * 0.5f
                tmpP[0] += dx / d * push; tmpP[1] += dz / d * push
            }
        }
        s.x = tmpP[0]; s.z = tmpP[1]
        val moved = hypot(s.x - ox, s.z - oz)
        val want = hypot(vx, vz) * dt
        if (want > 1e-4f) {
            if (moved < want * 0.4f) s.stuck += dt else s.stuck = max(0f, s.stuck - dt * 2f)
            if (s.stuck > 0.35f) { s.avoid = 0.9f; s.avoidSide = if (rnd.nextBoolean()) 1f else -1f; s.stuck = 0f }
        }
        s.spd += (moved / dt - s.spd) * min(1f, dt * 8f)
        s.walk += s.spd * dt * 2.6f
    }

    private fun botShoot(s: Soldier, t: Soldier, dist: Float) {
        val ox = s.x + sin(s.yaw) * 0.5f
        val oy = 1.5f
        val oz = s.z + cos(s.yaw) * 0.5f
        var dx = t.x - ox
        var dy = (t.y + 1.15f) - oy
        var dz = t.z - oz
        val l = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l; dy /= l; dz /= l
        val ang = 0.012f + dist * 0.00035f
        dx += rr(-ang, ang); dy += rr(-ang, ang); dz += rr(-ang, ang)
        val l2 = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l2; dy /= l2; dz /= l2
        s.flash = 0.05f
        dbgShots[s.team]++
        fireRay(s, ox, oy, oz, dx, dy, dz, 9f)
        sfxAt(SND_SHOT, s.x, s.z, 0.6f)
    }

    private fun botUpdate(s: Soldier, dt: Float) {
        if (s.dead) {
            s.deadT += dt
            if (s.deadT > 0.55f && !s.pooled) {
                s.pooled = true
                addDecal(s.x - sin(s.yaw) * 0.5f, s.z - cos(s.yaw) * 0.5f, rr(1.0f, 1.5f))
            }
            return
        }
        if (s.hitT > 0f) s.hitT -= dt
        if (s.flash > 0f) s.flash -= dt
        if (s.seeT > 0f) s.seeT -= dt
        s.think -= dt
        if (s.think <= 0f) { s.think = 0.25f + rf() * 0.15f; pickTarget(s) }
        var tgt = s.tgt
        if (tgt != null && tgt.dead) { s.tgt = null; tgt = null }
        var vx = 0f
        var vz = 0f
        var aimWant = 0f
        if (tgt != null && s.seeT > 0f) {
            val dx = tgt.x - s.x; val dz = tgt.z - s.z
            val dist = hypot(dx, dz)
            val want = atan2(dx, dz)
            turn(s, want, 5f * dt)
            val err = abs(normAng(want - s.yaw))
            aimWant = 1f
            s.shootT -= dt
            if (s.burst > 0) {
                if (s.shootT <= 0f && err < 0.12f) {
                    botShoot(s, tgt, dist)
                    s.burst--
                    s.shootT = 0.11f + rf() * 0.03f
                    if (s.burst == 0) s.pause = 0.5f + rf() * 1.0f
                }
            } else {
                s.pause -= dt
                if (s.pause <= 0f && err < 0.2f) s.burst = 3 + rnd.nextInt(4)
            }
            s.strafeT -= dt
            if (s.strafeT <= 0f) { s.strafeT = 1f + rf() * 2f; s.strafe = if (rnd.nextBoolean()) 1f else -1f }
            val fx = sin(want); val fz = cos(want)
            val lx = cos(want); val lz = -sin(want)
            var fw = 0f
            if (dist > 32f) fw = 3.2f else if (dist < 14f) fw = -2.2f
            vx = fx * fw + lx * s.strafe * 1.8f
            vz = fz * fw + lz * s.strafe * 1.8f
        } else if (tgt != null) {
            val dx = s.lx - s.x; val dz = s.lz - s.z
            val dist = hypot(dx, dz)
            if (dist < 2.5f) { s.tgt = null }
            else {
                val want = atan2(dx, dz)
                turn(s, want, 4f * dt)
                if (abs(normAng(want - s.yaw)) < 1.0f) { vx = sin(s.yaw) * 3.4f; vz = cos(s.yaw) * 3.4f }
            }
        } else {
            s.wpT -= dt
            val dx = s.wpx - s.x; val dz = s.wpz - s.z
            val dd = hypot(dx, dz)
            if (s.wpT <= 0f || dd < 3f) newWaypoint(s)
            val want = atan2(dx, dz)
            turn(s, want, 4f * dt)
            if (abs(normAng(want - s.yaw)) < 1.0f) { vx = sin(s.yaw) * 3.0f; vz = cos(s.yaw) * 3.0f }
        }
        s.aiming += (aimWant - s.aiming) * min(1f, dt * 8f)
        botMove(s, vx, vz, dt)
    }

    // ------------------------------------------------------------ рисование

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val ident = FloatArray(16)
    private val m1 = FloatArray(16)
    private val m2 = FloatArray(16)
    private val m3 = FloatArray(16)
    private val m4 = FloatArray(16)
    private val base = FloatArray(16)
    private val pm = FloatArray(16)

    private fun partAt(b: FloatArray, cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int, flash: Float) {
        Mat.translate(m1, cx, cy, cz)
        Mat.mul(b, m1, m2)
        Gfx.cube(m2, sx, sy, sz, col, flash)
    }

    private fun limb(b: FloatArray, px: Float, py: Float, pz: Float, ang: Float,
                     cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int, flash: Float) {
        Mat.translate(m3, px, py, pz)
        Mat.rotX(m4, ang)
        Mat.mul(m3, m4, m3)
        Mat.mul(b, m3, pm)
        partAt(pm, cx, cy, cz, sx, sy, sz, col, flash)
    }

    private val skins = intArrayOf(0xC9A27E, 0xB98B65, 0x8D5E3C)

    private fun drawSoldier(s: Soldier) {
        val frac = if (s.dead) min(1f, s.deadT / 0.45f) else 0f
        Mat.translate(m1, s.x, s.y + 0.17f * frac, s.z)
        Mat.rotY(m2, s.yaw)
        Mat.mul(m1, m2, base)
        if (s.dead) {
            Mat.rotX(m2, -frac * 1.5708f)
            Mat.mul(base, m2, base)
        }
        val t0 = s.team == 0
        val uni = if (t0) 0x56623D else 0x6F5E45
        val vest = if (t0) 0x2F3626 else 0x3C3326
        val helm = if (t0) 0x3C4A2C else 0x4A3F31
        val band = if (t0) 0xE6C229 else 0xC62828
        val pants = if (t0) 0x434C30 else 0x574A37
        val fl = if (s.hitT > 0f) 0.45f else 0f
        val sw = if (s.dead) 0f else sin(s.walk) * 0.65f * min(1f, s.spd / 3f)
        // ноги
        limb(base, -0.12f, 0.85f, 0f, sw, 0f, -0.3f, 0f, 0.17f, 0.6f, 0.2f, pants, fl)
        limb(base, -0.12f, 0.85f, 0f, sw, 0f, -0.72f, 0.03f, 0.18f, 0.25f, 0.27f, 0x2A2A2A, fl)
        limb(base, 0.12f, 0.85f, 0f, -sw, 0f, -0.3f, 0f, 0.17f, 0.6f, 0.2f, pants, fl)
        limb(base, 0.12f, 0.85f, 0f, -sw, 0f, -0.72f, 0.03f, 0.18f, 0.25f, 0.27f, 0x2A2A2A, fl)
        // торс
        partAt(base, 0f, 1.15f, 0f, 0.52f, 0.62f, 0.3f, uni, fl)
        partAt(base, 0f, 1.2f, 0.01f, 0.55f, 0.38f, 0.34f, vest, fl)
        // голова и шлем
        partAt(base, 0f, 1.62f, 0f, 0.24f, 0.26f, 0.26f, skins[s.skin], fl)
        partAt(base, 0f, 1.75f, -0.01f, 0.31f, 0.15f, 0.33f, helm, fl)
        partAt(base, 0f, 1.67f, -0.12f, 0.3f, 0.12f, 0.1f, helm, fl)
        // руки
        val aimA = -1.35f
        val relA = -0.35f
        val armA = if (s.dead) 0.3f else relA + (aimA - relA) * s.aiming + (if (s.aiming < 0.5f) -sw * 0.35f else 0f)
        limb(base, 0.33f, 1.42f, 0f, armA, 0f, -0.28f, 0f, 0.14f, 0.55f, 0.14f, uni, fl)
        limb(base, 0.33f, 1.42f, 0f, armA, 0f, -0.58f, 0f, 0.12f, 0.12f, 0.12f, 0x222222, fl)
        limb(base, -0.33f, 1.42f, 0f, armA - 0.1f, 0f, -0.28f, 0f, 0.14f, 0.55f, 0.14f, uni, fl)
        limb(base, -0.33f, 1.42f, 0f, armA - 0.1f, 0f, -0.58f, 0f, 0.12f, 0.12f, 0.12f, 0x222222, fl)
        // повязка на левом плече
        partAt(base, -0.34f, 1.36f, 0f, 0.17f, 0.1f, 0.17f, band, fl)
        // автомат
        if (!s.dead) {
            partAt(base, 0.12f, 1.2f, 0.42f, 0.07f, 0.1f, 0.85f, 0x222222, fl)
            partAt(base, 0.12f, 1.14f, 0.3f, 0.05f, 0.14f, 0.07f, 0x1A1A1A, fl)
            if (s.flash > 0f) partAt(base, 0.12f, 1.22f, 0.98f, 0.14f, 0.14f, 0.12f, 0xFFE070, 0.2f)
        } else {
            partAt(base, 0.9f, 0.1f, 0.1f, 0.07f, 0.1f, 0.85f, 0x222222, 0f)
        }
    }

    private fun drawViewmodel() {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        Mat.perspective(proj, 58f, aspect, 0.03f, 10f)
        Gfx.begin(proj, 0f, 0f, 0f, 1e5f, 2e5f)
        val a = ads
        val bx = 0.16f * (1f - a) + sin(bob) * 0.006f * (1f - a)
        var by = -0.19f * (1f - a) - 0.105f * a + abs(sin(bob * 2f)) * 0.005f * (1f - a)
        val bz = -0.40f * (1f - a) - 0.27f * a + recoil * 0.045f
        var rl = 0f
        if (reloadT > 0f) {
            val p = 1f - reloadT / RELOAD_T
            rl = sin(p * PIF)
            by -= 0.22f * rl
        }
        Mat.translate(m1, bx, by, bz)
        Mat.rotX(m2, recoil * 0.05f - 0.6f * rl)
        Mat.mul(m1, m2, base)
        val fl = 0f
        partAt(base, 0f, 0f, -0.05f, 0.045f, 0.075f, 0.62f, 0x2B2B2B, fl)
        partAt(base, 0f, 0.012f, -0.46f, 0.02f, 0.02f, 0.3f, 0x111111, fl)
        partAt(base, 0f, 0.06f, -0.08f, 0.04f, 0.04f, 0.2f, 0x1C1C1C, fl)
        partAt(base, 0f, -0.075f, -0.02f, 0.03f, 0.09f, 0.06f, 0x1C1C1C, fl)
        partAt(base, 0f, -0.01f, 0.34f, 0.04f, 0.09f, 0.2f, 0x6B5B3E, fl)
        partAt(base, 0f, -0.005f, -0.3f, 0.055f, 0.07f, 0.28f, 0x3A3A3A, fl)
        partAt(base, 0f, -0.07f, 0.2f, 0.07f, 0.08f, 0.1f, 0x8A7B5E, fl)
        partAt(base, 0f, -0.03f, -0.28f, 0.08f, 0.08f, 0.12f, 0x8A7B5E, fl)
        partAt(base, 0.05f, -0.12f, 0.36f, 0.07f, 0.07f, 0.3f, 0x4A5238, fl)
        partAt(base, -0.05f, -0.1f, -0.05f, 0.07f, 0.07f, 0.4f, 0x4A5238, fl)
        if (flashT > 0f) partAt(base, 0f, 0.012f, -0.66f, 0.09f, 0.09f, 0.06f, 0xFFE070, 0.25f)
    }

    fun render() {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val fov = 66f - 30f * ads
        Mat.perspective(proj, fov, aspect, 0.12f, 260f)
        val shake = if (hurtT > 0f) hurtT * 0.02f else 0f
        val cy = yaw + (rf() - 0.5f) * shake
        val cp = pitch + (rf() - 0.5f) * shake
        val bobY = abs(sin(bob * 2f)) * 0.04f * (1f - ads)
        val ex = me.x
        val ey = me.y + eyeH() + bobY
        val ez = me.z
        val fx = sin(cy) * cos(cp)
        val fy = sin(cp)
        val fz = cos(cy) * cos(cp)
        Mat.lookAt(view, ex, ey, ez, ex + fx, ey + fy, ez + fz)
        Mat.mul(proj, view, vp)
        Mat.identity(ident)
        Gfx.begin(vp, ex, ey, ez, 35f, 140f)
        Gfx.draw(world.mesh, ident, 1f, 1f, 1f, 1f, 1f, 1f)
        // кровь на земле
        for (i in 0 until decN) {
            val dx = decX[i] - ex; val dz = decZ[i] - ez
            if (dx * dx + dz * dz > 4900f) continue
            Mat.translate(m1, decX[i], 0.02f, decZ[i])
            val s = decS[i]
            Gfx.cube(m1, s, 0.02f, s * 0.85f, if (s > 0.8f) 0x520808 else 0x6A0C0C)
        }
        for (s in soldiers) {
            if (s.isPlayer) continue
            val dx = s.x - ex; val dz = s.z - ez
            if (dx * dx + dz * dz > 16900f) continue
            drawSoldier(s)
        }
        for (p in parts) {
            val a = p.life / p.maxLife
            if (p.kind == 0) {
                Mat.translate(m1, p.x, p.y, p.z)
                Gfx.cube(m1, p.size, p.size, p.size, 0x7A0A0A)
            } else {
                Mat.translate(m1, p.x, p.y, p.z)
                val s = p.size * (1.6f - a)
                Gfx.cube(m1, s, s, s, 0xA39D8E)
            }
        }
        if (!me.dead) drawViewmodel()
    }
}
