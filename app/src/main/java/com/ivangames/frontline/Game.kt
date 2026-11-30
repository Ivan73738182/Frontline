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

/** Пуля летит видимо от ствола до точки попадания; урон применяется при прилёте. */
class Bullet(val ox: Float, val oy: Float, val oz: Float,
             val dx: Float, val dy: Float, val dz: Float,
             val dist: Float, val speed: Float, val shooter: Soldier,
             val dmg: Float, val hitS: Soldier?, val part: Int, val pistol: Boolean, val range: Float) {
    var travel = 0f
}

class Grenade(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, var fuse: Float, val owner: Soldier?)

/** Дрон: kind 0 разведка (летит по прямой, подсвечивает врагов), kind 1 камикадзе (летит в точку и взрывается). */
class Drone(var x: Float, var y: Float, var z: Float, val kind: Int, var t: Float) {
    var vx = 0f; var vy = 0f; var vz = 0f
    var hp = if (kind == 0) 40f else 25f
    var yaw = 0f; var pitch = 0f
    var revAcc = 0f
    var team = 0
    var owner: Soldier? = null
}

class Game(val world: World, private val sensK: Float, private val sfx: (Int, Float, Float) -> Unit) {
    companion object {
        const val SND_SHOT = 0
        const val SND_BOOM = 1
        const val SND_HIT = 2
        const val SND_CLICK = 3
        const val MAX_RANGE = 250f
        const val GRENADES_MAX = 3
        const val BLAST_R = 7f
        const val HEAL_T = 2.2f
        const val CAP_R = 9f
        const val CAP_TARGET = 100f
        const val SCOUT_CD = 25f
        const val KAMI_MAX = 2
        const val ENEMY_KAMI_MAX = 3
        const val TICKETS = 100
        val BASE_Z = World.HALF * 0.82f
        // 0 автомат, 1 пистолет, 2 дробовик, 3 снайперка
        val MAG = intArrayOf(30, 12, 6, 5)
        val RES0 = intArrayOf(210, 60, 36, 25)
        val RELOAD = floatArrayOf(2.3f, 1.4f, 2.6f, 2.8f)
        val FIRE_INT = floatArrayOf(0.095f, 0.3f, 0.85f, 1.3f)
        val DMG = floatArrayOf(22f, 30f, 9f, 95f)
        val BSPEED = floatArrayOf(340f, 300f, 240f, 900f)
        val SPREAD = floatArrayOf(0.25f, 0.12f, 3.2f, 0.02f)
        val PELLETS = intArrayOf(1, 1, 8, 1)
        val RANGE = floatArrayOf(250f, 250f, 60f, 250f)
        val SEMI = booleanArrayOf(false, true, true, true)
        val WNAME = arrayOf("АВТОМАТ", "ПИСТОЛЕТ", "ДРОБОВИК", "СНАЙПЕРКА")
    }

    private val rnd = Random(System.nanoTime())
    var host: NetHost? = null
    var client: NetClient? = null
    var netInfo = ""
    private var netFrame = 0
    private var botIdNext = 10
    private var appliedSnap = ""
    private val evList = ArrayList<FloatArray>()
    val soldiers = ArrayList<Soldier>()
    lateinit var me: Soldier
    private val parts = ArrayList<Part>()
    private val bullets = ArrayList<Bullet>()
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
    var wpn = 0
    private val wAmmo = IntArray(4)
    private val wRes = IntArray(4)
    var grenades = GRENADES_MAX
    private val grenadeList = ArrayList<Grenade>()
    private val drones = ArrayList<Drone>()
    var ticketsW = TICKETS
    var ticketsR = TICKETS
    private val goals = Array(4) { FloatArray(2) }
    private val goalT = FloatArray(4)
    var scoutCd = 0f
    var kamiLeft = KAMI_MAX
    private val aiScoutCd = floatArrayOf(30f, 30f)
    private val aiKamiLeft = intArrayOf(ENEMY_KAMI_MAX, ENEMY_KAMI_MAX)
    private val aiKamiCd = floatArrayOf(20f, 20f)
    private val tanks = arrayOf(Tank(12f, -BASE_Z + 12f, 0), Tank(-12f, BASE_Z - 12f, 1))
    private val knowX = FloatArray(2)
    private val knowZ = FloatArray(2)
    private val knowT = FloatArray(2)
    private val knowId = IntArray(2)
    private val goalKid = IntArray(4) { -1 }
    private var pilot: Drone? = null
    private var pilotPrevFire = false
    val piloting: Boolean get() = pilot != null
    val pilotKind: Int get() = pilot?.kind ?: -1
    val pilotHp: Int get() = pilot?.hp?.toInt() ?: 0
    private var stepT = 0f
    val scoutReady: Boolean get() = scoutCd <= 0f
    private var gThrowT = 0f
    private var healing = 0f
    private var legT = 0f
    private var armT = 0f
    private var boomT = 0f
    var reloadT = 0f
    private var fireT = 0f
    private var swapT = 0f
    private var prevFire = false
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

    private val lookBuf = FloatArray(2)
    private val tmpP = FloatArray(2)
    private val hitOut = IntArray(1)

    val ammo: Int get() = wAmmo[wpn]
    val reserve: Int get() = wRes[wpn]
    val reloadMax: Float get() = RELOAD[wpn]
    val legHurt: Boolean get() = legT > 0f
    val armHurt: Boolean get() = armT > 0f
    val healPct: Float get() = healing / HEAL_T
    val weaponName: String get() = WNAME[wpn]
    val hp: Float get() = me.hp
    val adsOnFlag: Boolean get() = adsOn
    val crouchFlag: Boolean get() = crouchOn

    private fun rf(): Float = rnd.nextFloat()
    private fun rr(a: Float, b: Float): Float = a + rnd.nextFloat() * (b - a)
    private fun magOf(s: Soldier): Int = MAG[if (s.pistol) 1 else 0]

    private fun place(s: Soldier) {
        tmpP[0] = s.x; tmpP[1] = s.z
        world.resolve(tmpP, 0.5f, 0f)
        s.x = tmpP[0]; s.z = tmpP[1]
    }

    private fun newBot(x: Float, z: Float, team: Int, yw: Float): Soldier {
        val s = Soldier(x, z, team, false)
        s.id = botIdNext++
        s.yaw = yw
        s.skin = rnd.nextInt(3)
        s.think = rf() * 0.3f
        s.pistol = rf() < 0.3f
        s.ammo = magOf(s)
        s.wpT = rr(8f, 14f)
        place(s)
        return s
    }

    fun reset() {
        if (client != null) return
        soldiers.clear(); parts.clear(); bullets.clear()
        decN = 0; decI = 0
        me = Soldier(0f, -BASE_Z + 6f, 0, true)
        me.id = 0
        me.squad = 0; me.isLeader = true
        me.yaw = 0f
        soldiers.add(me)
        spawnSquad(0, 0, 3, -BASE_Z - 4f, 0f, false)
        spawnSquad(1, 0, 4, -BASE_Z, 0f, true)
        spawnSquad(2, 1, 4, BASE_Z, PIF, true)
        spawnSquad(3, 1, 4, BASE_Z + 4f, PIF, true)
        for (i in 0 until 4) { wAmmo[i] = MAG[i]; wRes[i] = RES0[i] }
        grenades = GRENADES_MAX; grenadeList.clear()
        drones.clear(); scoutCd = 0f; kamiLeft = KAMI_MAX
        aiScoutCd[0] = 30f; aiScoutCd[1] = 30f
        aiKamiLeft[0] = ENEMY_KAMI_MAX; aiKamiLeft[1] = ENEMY_KAMI_MAX
        aiKamiCd[0] = 20f; aiKamiCd[1] = 20f
        for (t in tanks) resetTank(t)
        knowT[0] = 0f; knowT[1] = 0f
        pilot = null; pilotPrevFire = false
        ticketsW = TICKETS; ticketsR = TICKETS; stepT = 0f
        for (i in 0 until 4) pickGoal(i)
        gThrowT = 0f; healing = 0f; legT = 0f; armT = 0f; boomT = 0f
        wpn = 0
        yaw = 0f; pitch = 0f; vy = 0f; onGround = true
        reloadT = 0f; fireT = 0f; swapT = 0f; prevFire = false; flashT = 0f; recoil = 0f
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
        if (client != null) { clientUpdate(dt); return }
        time += dt
        if (msgT > 0f) msgT -= dt
        if (hurtT > 0f) hurtT -= dt
        if (hitMarkT > 0f) hitMarkT -= dt
        if (flashT > 0f) flashT -= dt
        if (legT > 0f) legT -= dt
        if (armT > 0f) armT -= dt
        if (boomT > 0f) boomT -= dt
        if (scoutCd > 0f) scoutCd -= dt
        if (state == 0 && !me.dead) {
            if (Input.evTank) { Input.evTank = false; if (pilot == null) tankButton() }
            if (pilot != null) pilotUpdate(dt) else if (me.tank != null) tankPlayerUpdate(dt) else playerUpdate(dt)
        }
        else {
            Input.takeLook(lookBuf)
            Input.evJump = false; Input.evReload = false; Input.evAds = false
            Input.evCrouch = false; Input.evSwap = false; Input.evGrenade = false; Input.evHeal = false
            Input.evScout = false; Input.evKami = false; Input.evDetonate = false; Input.evTank = false
        }
        me.yaw = yaw
        if (host != null) hostTick()
        for (s in soldiers) {
            if (s.isPlayer) continue
            val rc = s.netCtl
            if (rc != null) remoteUpdate(s, rc, dt) else botUpdate(s, dt)
        }
        if (me.dead && ticketsW > 0) { me.respawnT += dt; if (me.respawnT > 3f) respawnMe() }
        if (me.dead) me.deadT += dt
        updateBullets(dt)
        updateGrenades(dt)
        launchAI(dt)
        updateDrones(dt)
        updateTanks(dt)
        updateSquads(dt)
        for (s in soldiers) if (s.revealT > 0f) s.revealT -= dt
        updateParts(dt)
        var f = 0
        var e = 0
        for (s in soldiers) {
            if (s.dead) continue
            if (s.team == 0) f++ else e++
        }
        aliveFriends = f; aliveEnemies = e
        if (state == 0 && ticketsR <= 0) state = 1
        if (state == 0 && ticketsW <= 0) state = 3
        netSend()
    }

    private fun eyeH(): Float = 1.65f - 0.6f * crouch

    private fun playerUpdate(dt: Float) {
        Input.takeLook(lookBuf)
        val k = 0.0042f * sensK * (1f - 0.55f * ads)
        yaw -= lookBuf[0] * k
        pitch -= lookBuf[1] * k
        if (armT > 0f) {
            // раненая рука уводит прицел
            yaw += sin(time * 6.5f) * 0.0012f * min(1f, armT)
            pitch += cos(time * 4.1f) * 0.0009f * min(1f, armT)
        }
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
        val sp = 4.4f * (1f - 0.5f * crouch) * (1f - 0.35f * ads) * (if (legT > 0f) 0.5f else 1f)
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

        // смена оружия по кругу
        if (Input.evSwap) {
            Input.evSwap = false
            if (swapT <= 0f) swapWeapon()
        }
        if (swapT > 0f) swapT -= dt
        if (gThrowT > 0f) gThrowT -= dt

        // гранаты
        if (Input.evGrenade) {
            Input.evGrenade = false
            if (grenades > 0 && gThrowT <= 0f) throwGrenade()
        }

        if (Input.evScout) {
            Input.evScout = false
            val sc = drones.firstOrNull { it.kind == 0 && it.team == 0 }
            if (sc != null) takeControl(sc) else if (scoutCd <= 0f) launchScout()
        }
        if (Input.evKami) {
            Input.evKami = false
            val km = drones.firstOrNull { it.kind == 1 && it.team == 0 }
            if (km != null) takeControl(km) else if (kamiLeft > 0) launchKami()
        }
        // перезарядка
        if (Input.evReload) {
            Input.evReload = false
            if (reloadT <= 0f && swapT <= 0f && ammo < MAG[wpn] && reserve > 0) startReload()
        }
        if (reloadT > 0f) {
            reloadT -= dt
            if (reloadT <= 0f) {
                val take = min(MAG[wpn] - wAmmo[wpn], wRes[wpn])
                wAmmo[wpn] += take; wRes[wpn] -= take
            }
        }
        fireT -= dt
        val held = Input.fire
        val trig = if (SEMI[wpn]) held && !prevFire else held
        prevFire = held
        if (trig && reloadT <= 0f && fireT <= 0f && swapT <= 0f) {
            if (ammo > 0) shoot()
            else if (reserve > 0) startReload()
            else { fireT = 0.4f; sfx(SND_CLICK, 0.5f, 1f); msg = "НЕТ ПАТРОНОВ"; msgT = 1f }
        }

        // перевязка: держать, пока стоишь и не стреляешь
        if (Input.evHeal) {
            Input.evHeal = false
            if (healing <= 0f && (me.hp < 100f || legT > 0f || armT > 0f)) healing = 0.001f
        }
        if (healing > 0f) {
            if (moveLen > 0.1f || held || reloadT > 0f) healing = 0f
            else {
                healing += dt
                if (healing >= HEAL_T) {
                    healing = 0f
                    me.hp = min(100f, me.hp + 45f)
                    legT = 0f; armT = 0f
                    msg = "ПЕРЕВЯЗАН"; msgT = 1.2f
                }
            }
        }

        if (onGround && moveLen > 0.15f && crouch < 0.5f) {
            stepT -= dt
            if (stepT <= 0f) { stepT = 0.46f - 0.17f * moveLen; sfx(SND_CLICK, 0.10f, 0.55f + rf() * 0.15f) }
        }
        if (regenT > 0f) regenT -= dt
        else if (me.hp < 100f) me.hp = min(100f, me.hp + 1.5f * dt)
        if (me.hitT > 0f) me.hitT -= dt
    }

    private fun startReload() {
        reloadT = RELOAD[wpn]
        healing = 0f
        sfx(SND_CLICK, 0.7f, 0.8f)
    }

    private fun swapWeapon() {
        reloadT = 0f
        wpn = (wpn + 1) % 4
        swapT = 0.35f
        fireT = 0.25f
        msg = WNAME[wpn]; msgT = 1.2f
        sfx(SND_CLICK, 0.6f, 1.2f)
    }

    private fun throwGrenade() {
        grenades--
        gThrowT = 0.8f
        val cp = cos(pitch)
        val dx = sin(yaw) * cp
        val dy = sin(pitch)
        val dz = cos(yaw) * cp
        val sp = 14f
        grenadeList.add(Grenade(me.x + dx * 0.6f, me.y + eyeH() + dy * 0.6f - 0.2f, me.z + dz * 0.6f,
            dx * sp, dy * sp + 4f, dz * sp, 2.2f, me))
        sfx(SND_CLICK, 0.5f, 0.6f)
    }

    private fun updateGrenades(dt: Float) {
        var i = 0
        while (i < grenadeList.size) {
            val g = grenadeList[i]
            g.fuse -= dt
            g.vy -= 9.8f * dt
            val nx = g.x + g.vx * dt
            val nz = g.z + g.vz * dt
            if (world.inAnyBox(nx, nz, 0f) && g.y < 1.2f) { g.vx *= -0.4f; g.vz *= -0.4f }
            else { g.x = nx; g.z = nz }
            g.y += g.vy * dt
            if (g.y < 0.12f) { g.y = 0.12f; g.vy = -g.vy * 0.35f; g.vx *= 0.7f; g.vz *= 0.7f }
            if (g.fuse <= 0f) {
                explode(g.x, g.y, g.z, g.owner ?: me, BLAST_R, 140f)
                grenadeList[i] = grenadeList[grenadeList.size - 1]
                grenadeList.removeAt(grenadeList.size - 1)
            } else i++
        }
    }

    private fun explode(x: Float, y: Float, z: Float, who: Soldier, r: Float, dmg0: Float, skipTeam: Int = -1) {
        if (hypot(x - me.x, z - me.z) < 20f) boomT = 0.5f
        sfxAt(SND_BOOM, x, z, 1f)
        for (i in 0 until 26) addPart(x, y + 0.2f, z, rr(-6f, 6f), rr(1f, 7f), rr(-6f, 6f), rr(0.4f, 0.8f), rr(0.15f, 0.3f), 3)
        for (i in 0 until 16) addPart(x, y + 0.4f, z, rr(-3f, 3f), rr(1f, 4f), rr(-3f, 3f), rr(1.2f, 2.2f), rr(0.3f, 0.5f), 1)
        for (s in soldiers) {
            if (s.dead || s.team == skipTeam) continue
            val dx = s.x - x
            val dz = s.z - z
            val d = sqrt(dx * dx + dz * dz)
            if (d < r) {
                val dmg = dmg0 * (1f - d / r)
                val nx = if (d > 0.01f) dx / d else 0f
                val nz = if (d > 0.01f) dz / d else 0f
                hit(s, who, if (s.isPlayer) dmg * 0.6f else dmg, 1, x, y, z, nx, 0.2f, nz)
            }
        }
        // дроны в зоне взрыва тоже получают урон
        for (d in drones.toList()) {
            val dd = sqrt((d.x - x) * (d.x - x) + (d.y - y) * (d.y - y) + (d.z - z) * (d.z - z))
            if (dd < r) hitDrone(d, dmg0 * 0.5f * (1f - dd / r))
        }
        for (k in tanks) {
            if (k.dead || k.team == skipTeam) continue
            val dd = sqrt((k.x - x) * (k.x - x) + (1.2f - y) * (1.2f - y) + (k.z - z) * (k.z - z))
            if (dd < r + 2f) hitTank(k, dmg0 * 0.6f * (1f - dd / (r + 2f)), who)
        }
    }

    private fun shoot() {
        val short = wpn == 1 || wpn == 2
        wAmmo[wpn]--
        fireT = FIRE_INT[wpn]
        recoil = min(1.6f, recoil + (when (wpn) { 2 -> 1.8f; 3 -> 1.5f; 1 -> 1.2f; else -> 1f }))
        flashT = 0.05f
        healing = 0f
        val spreadDeg = (SPREAD[wpn] + moveLen * 0.9f + (if (onGround) 0f else 2.5f)) * (1f - 0.6f * ads) * (1f - 0.3f * crouch)
        val sp = spreadDeg * 0.01745f
        val ex = me.x
        val ey = me.y + eyeH()
        val ez = me.z
        for (p in 0 until PELLETS[wpn]) {
            val yw = yaw + (rf() - 0.5f) * 2f * sp
            val pt = pitch + (rf() - 0.5f) * 2f * sp
            val cp = cos(pt)
            fireRay(me, ex, ey, ez, sin(yw) * cp, sin(pt), cos(yw) * cp, DMG[wpn], BSPEED[wpn], short, RANGE[wpn])
        }
        val kick = when (wpn) { 2 -> 2.2f; 3 -> 2.6f; else -> 1f }
        pitch += (0.006f + rf() * 0.004f) * (1f - 0.4f * ads) * kick
        yaw += (rf() - 0.5f) * 0.006f
        // гильза
        val rx = -cos(yaw); val rz = sin(yaw)
        if (wpn != 2) addPart(me.x + rx * 0.14f, ex * 0f + ey - 0.12f, me.z + rz * 0.14f, rx * 1.8f + rr(-0.3f, 0.3f), rr(1.6f, 2.6f), rz * 1.8f + rr(-0.3f, 0.3f), 0.9f, 0.035f, 2)
        sfxAt(SND_SHOT, me.x, me.z, 0.9f)
    }

    /** Считает попадание по лучу и ставит пулю в полёт. */
    private fun fireRay(shooter: Soldier, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float,
                        dmg: Float, speed: Float, short: Boolean, range: Float = MAX_RANGE) {
        val tw = world.ray(ox, oy, oz, dx, dy, dz, range)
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
        // дроны и танки другой стороны получают попадание, если они ближе солдата
        var bestD: Drone? = null
        var bestK: Tank? = null
        for (d in drones) {
            if (d.team == shooter.team) continue
            val cx = d.x - ox; val cy = d.y - oy; val cz = d.z - oz
            val tc = cx * dx + cy * dy + cz * dz
            if (tc < 0f || tc > bestT) continue
            val perp = cx * cx + cy * cy + cz * cz - tc * tc
            if (perp > 0.36f) continue
            bestT = tc; bestD = d; bestK = null; bestS = null
        }
        for (k in tanks) {
            if (k.dead || k.team == shooter.team) continue
            val cx = k.x - ox; val cy = 1.2f - oy; val cz = k.z - oz
            val tc = cx * dx + cy * dy + cz * dz
            if (tc < 0f || tc > bestT) continue
            val perp = cx * cx + cy * cy + cz * cz - tc * tc
            if (perp > 4f) continue
            bestT = tc; bestK = k; bestD = null; bestS = null
        }
        if (bestD != null) hitDrone(bestD, dmg)
        if (bestK != null) hitTank(bestK, dmg * 0.25f, shooter)
        var fin = dmg
        if (bestS != null) fin = dmg * when (bestPart) { 0 -> 3.6f; 1 -> 1f; else -> 0.6f }
        val dist = if (bestS != null || bestD != null || bestK != null) bestT else tw
        bullets.add(Bullet(ox, oy, oz, dx, dy, dz, dist, speed, shooter, fin, bestS, bestPart, short, range))
    }

    private fun updateBullets(dt: Float) {
        var i = 0
        while (i < bullets.size) {
            val b = bullets[i]
            b.travel += b.speed * dt
            if (b.travel >= b.dist) {
                bullets[i] = bullets[bullets.size - 1]
                bullets.removeAt(bullets.size - 1)
                arrive(b)
            } else i++
        }
    }

    private fun arrive(b: Bullet) {
        val px = b.ox + b.dx * b.dist
        val py = b.oy + b.dy * b.dist
        val pz = b.oz + b.dz * b.dist
        val s = b.hitS
        if (s != null) {
            if (!s.dead) hit(s, b.shooter, b.dmg, b.part, px, py, pz, b.dx, b.dy, b.dz)
        } else if (b.dist < b.range - 0.05f) {
            for (i in 0 until 4) addPart(px, py, pz, -b.dx * 1.5f + rr(-1.5f, 1.5f), rr(0.5f, 2.5f), -b.dz * 1.5f + rr(-1.5f, 1.5f), rr(0.3f, 0.6f), 0.12f, 1)
            if (b.shooter === me) sfxAt(SND_HIT, px, pz, 0.25f)
        }
    }

    private fun sfxAt(id: Int, x: Float, z: Float, base: Float) {
        if (host != null && evList.size < 300) evList.add(floatArrayOf(id.toFloat(), x, z, base))
        val d = hypot(x - me.x, z - me.z)
        val v = base / (1f + d * 0.06f)
        if (v > 0.03f) sfx(id, min(1f, v), 0.9f + rf() * 0.2f)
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
        s.hp -= dmg
        s.hitT = 0.12f
        s.lastHitT = 0f
        val n = if (part == 0) 16 else 9
        for (i in 0 until n) addPart(px, py, pz, dx * rr(0.5f, 3f) + rr(-1.5f, 1.5f), rr(0.3f, 2.8f), dz * rr(0.5f, 3f) + rr(-1.5f, 1.5f), rr(0.5f, 1.0f), rr(0.04f, 0.09f), 0)
        if (part == 1) for (i in 0 until 5) addPart(px, py, pz, dx * rr(0.5f, 2f) + rr(-1f, 1f), rr(0.8f, 2.5f), dz * rr(0.5f, 2f) + rr(-1f, 1f), rr(0.15f, 0.3f), 0.05f, 3)
        if (shooter === me) { hitMarkT = 0.25f; hitHead = part == 0 }
        if (s.isPlayer) {
            hurtT = 0.7f
            hurtAng = atan2(shooter.x - s.x, shooter.z - s.z) - yaw
            regenT = 6f
            if (part == 2) legT = 4f
            else if (part == 1 && rf() < 0.35f) armT = 3f
        } else if (s.hp > 0f) {
            s.tgt = shooter; s.seeT = 1.5f; s.lx = shooter.x; s.lz = shooter.z
        }
        sfxAt(SND_HIT, s.x, s.z, 0.6f)
        if (s.hp <= 0f && !s.dead) die(s, shooter, part)
    }

    private fun die(s: Soldier, shooter: Soldier, part: Int) {
        if (s.tank != null) leaveTank(s)
        s.dead = true; s.deadT = 0f; s.hp = 0f; s.burst = 0
        if (s.team == 0) ticketsW = max(0, ticketsW - 1) else ticketsR = max(0, ticketsR - 1)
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
            if (p.kind == 0 || p.kind == 2) {
                p.vy -= 9.8f * dt
                if (p.y <= 0.02f) {
                    if (p.kind == 0 && rf() < 0.5f) addDecal(p.x, p.z, rr(0.12f, 0.35f))
                    p.life = 0f
                }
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

    /** Видимый враг (луч без препятствий). Если нашёл — hasLos = true. */
    private fun pickTarget(s: Soldier) {
        var best: Soldier? = null
        var bd = 85f
        for (t in soldiers) {
            if (t.dead || t.team == s.team || t.tank != null) continue
            val dx = t.x - s.x; val dz = t.z - s.z
            val d = hypot(dx, dz)
            if (d >= bd) continue
            val vx = t.x - s.x; val vy = (t.y + 1.2f) - 1.55f; val vz = t.z - s.z
            val l = sqrt(vx * vx + vy * vy + vz * vz)
            val w = world.ray(s.x, 1.55f, s.z, vx / l, vy / l, vz / l, l)
            if (w >= l - 0.3f) { best = t; bd = d }
        }
        if (best != null) {
            if (!s.hasLos) {
                reveal(s.team, best.x, best.z)
                // позывной: свои рядом узнают цель
                for (o in soldiers) {
                    if (o === s || o.isPlayer || o.dead || o.team != s.team || o.hasLos) continue
                    if (hypot(o.x - s.x, o.z - s.z) > 28f) continue
                    o.tgt = best; o.lx = best.x; o.lz = best.z; o.seeT = 2f
                }
            }
            s.tgt = best; s.hasLos = true; s.seeT = 1.5f
            s.lx = best.x; s.lz = best.z
        } else s.hasLos = false
    }

    /** Ищет укрытие: точку у препятствия, из которой цель не видна. */
    private fun findCover(s: Soldier, t: Soldier): Boolean {
        var best = 1e9f
        var found = false
        for (k in 0 until 28) {
            val a = k * (2f * PIF / 28f) + rr(-0.1f, 0.1f)
            val r = 2.5f + (k % 4) * 2.5f
            val cx = s.x + sin(a) * r
            val cz = s.z + cos(a) * r
            if (abs(cx) > World.HALF - 2f || abs(cz) > World.HALF - 2f) continue
            if (world.inAnyBox(cx, cz, 0.5f)) continue
            if (!world.inAnyBox(cx, cz, 1.3f)) continue
            val vx = t.x - cx; val vz = t.z - cz; val vy = (t.y + 1.2f) - 1.4f
            val l = sqrt(vx * vx + vy * vy + vz * vz)
            if (l < 1f) continue
            val h = world.ray(cx, 1.4f, cz, vx / l, vy / l, vz / l, l)
            if (h > l - 0.8f) continue
            val d = hypot(cx - s.x, cz - s.z)
            if (d < best) { best = d; s.coverX = cx; s.coverZ = cz; found = true }
        }
        return found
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
        world.resolve(tmpP, 0.4f, s.y)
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
        val gy = world.groundAt(s.x, s.z, s.y)
        s.jvy -= 14f * dt
        s.y += s.jvy * dt
        if (s.y <= gy) { s.y = gy; if (s.jvy < 0f) s.jvy = 0f; s.jOn = true } else s.jOn = false
        val moved = hypot(s.x - ox, s.z - oz)
        val want = hypot(vx, vz) * dt
        if (want > 1e-4f) {
            if (moved < want * 0.4f) s.stuck += dt else s.stuck = max(0f, s.stuck - dt * 2f)
            if (s.stuck > 0.35f) { s.avoid = 0.9f; s.avoidSide = if (rnd.nextBoolean()) 1f else -1f; s.stuck = 0f }
        }
        s.spd += (moved / dt - s.spd) * min(1f, dt * 8f)
        s.walk += s.spd * dt * 2.6f
    }

    private fun startBotReload(s: Soldier) {
        if (s.reloadT > 0f) return
        s.reloadT = RELOAD[if (s.pistol) 1 else 0]
    }

    private fun botShoot(s: Soldier, t: Soldier, dist: Float) {
        val ox = s.x + sin(s.yaw) * 0.5f
        val oy = 1.5f
        val oz = s.z + cos(s.yaw) * 0.5f
        var dx = t.x - ox
        var dy = (t.y + 1.15f) - oy
        var dz = t.z - oz
        var l = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l; dy /= l; dz /= l
        val ang = (if (s.pistol) 0.02f else 0.012f) + dist * 0.00035f
        dx += rr(-ang, ang); dy += rr(-ang, ang); dz += rr(-ang, ang)
        l = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l; dy /= l; dz /= l
        s.flash = 0.05f
        val pi = if (s.pistol) 1 else 0
        fireRay(s, ox, oy, oz, dx, dy, dz, if (s.pistol) 14f else 9f, BSPEED[pi], s.pistol)
        sfxAt(SND_SHOT, s.x, s.z, if (s.pistol) 0.5f else 0.6f)
    }

    /** Бросок гранаты по цели; не бросает, если рядом свои. */
    private fun botThrow(s: Soldier, t: Soldier, dist: Float) {
        for (o in soldiers) if (!o.dead && o.team == s.team && hypot(o.x - t.x, o.z - t.z) < 6f) return
        val dx = (t.x - s.x) / dist; val dz = (t.z - s.z) / dist
        val vh = dist / 0.95f
        grenadeList.add(Grenade(s.x + dx * 0.6f, 1.5f, s.z + dz * 0.6f, dx * vh, 3.2f, dz * vh, 1.7f, s))
        s.gren--; s.gCd = 6f
        sfxAt(SND_CLICK, s.x, s.z, 0.3f)
    }

    private fun botFire(s: Soldier, t: Soldier, dist: Float, dt: Float) {
        s.shootT -= dt
        if (s.reloadT > 0f) return
        if (s.ammo <= 0) { startBotReload(s); return }
        val want = atan2(t.x - s.x, t.z - s.z)
        val err = abs(normAng(want - s.yaw))
        if (s.pistol) {
            if (s.shootT <= 0f && err < 0.15f) {
                botShoot(s, t, dist)
                s.ammo--
                s.shootT = 0.45f + rf() * 0.25f
            }
        } else {
            if (s.burst > 0) {
                if (s.shootT <= 0f && err < 0.12f) {
                    botShoot(s, t, dist)
                    s.ammo--
                    s.burst--
                    s.shootT = 0.11f + rf() * 0.03f
                    if (s.burst == 0) s.pause = 0.7f + rf() * 1.0f
                }
            } else {
                s.pause -= dt
                if (s.pause <= 0f && err < 0.2f) s.burst = 3 + rnd.nextInt(4)
            }
        }
    }

    /** Ищет укрытие рядом, которое прячет от цели. Возвращает найдено ли. */
    private val steerOut = FloatArray(2)

    /** Обход препятствий: низкое препятствие впереди — прыжок; иначе ближайшее свободное направление. */
    private fun steer(s: Soldier, vx: Float, vz: Float) {
        steerOut[0] = vx; steerOut[1] = vz
        val sp = hypot(vx, vz)
        if (sp < 0.05f) return
        val base = atan2(vx, vz)
        val sign = if (s.flank >= 0f) 1f else -1f
        val fx = s.x + sin(base) * 1.4f
        val fz = s.z + cos(base) * 1.4f
        if (s.jOn && world.inAnyBox(fx, fz, 0.35f)) {
            val top = world.topAt(fx, fz)
            if (top > s.y + 0.3f && top < s.y + 1.25f) { s.jvy = 5.6f; s.jOn = false }
        }
        for (o in floatArrayOf(0f, 0.5f, 1f, 1.5f, 2.1f, 2.6f)) {
            for (k in 0..1) {
                if (o == 0f && k == 1) break
                val a = base + (if (k == 0) sign else -sign) * o
                val px = s.x + sin(a) * 1.4f
                val pz = s.z + cos(a) * 1.4f
                if (!world.inAnyBox(px, pz, 0.35f)) {
                    steerOut[0] = sin(a) * sp; steerOut[1] = cos(a) * sp
                    return
                }
            }
        }
        // зажат со всех сторон: сменить сторону обхода
        s.flank = -s.flank
        steerOut[0] = 0f; steerOut[1] = 0f
    }

    private fun botUpdate(s: Soldier, dt: Float) {
        if (s.dead) {
            s.deadT += dt
            if (s.deadT > 0.55f && !s.pooled) {
                s.pooled = true
                addDecal(s.x - sin(s.yaw) * 0.5f, s.z - cos(s.yaw) * 0.5f, rr(1.0f, 1.5f))
            }
            if (s.deadT > 12f && (if (s.team == 0) ticketsW else ticketsR) > 0) respawnBot(s)
            return
        }
        if (s.tank != null) return
        if (s.hitT > 0f) s.hitT -= dt
        if (s.flash > 0f) s.flash -= dt
        s.lastHitT += dt
        if (s.gCd > 0f) s.gCd -= dt
        if (s.reloadT > 0f) {
            s.reloadT -= dt
            if (s.reloadT <= 0f) s.ammo = magOf(s)
        }
        s.think -= dt
        if (s.think <= 0f) { s.think = 0.25f + rf() * 0.15f; pickTarget(s) }
        var tgt = s.tgt
        if (tgt != null && tgt.dead) { s.tgt = null; s.hasLos = false; tgt = null }
        var vx = 0f
        var vz = 0f
        var aimWant = 0f

        if (tgt != null && s.hasLos) {
            aimWant = 1f
            s.seeT = 1.5f
            val dx = tgt.x - s.x; val dz = tgt.z - s.z
            val dist = hypot(dx, dz)
            val hurt = s.lastHitT < 1.2f
            val low = s.hp < 55f || (s.ammo <= 3 && s.reloadT <= 0f)
            if (s.mode != 2 && (low || (hurt && s.hp < 85f))) {
                s.mode = if (findCover(s, tgt)) 2 else 1
                s.coverT = 0f
            }
            if (s.mode == 2 && ((s.hp > 80f && !low) || s.coverT > 9f)) s.mode = 1
            if (s.mode == 2) {
                s.coverT += dt
                val cx = s.coverX - s.x; val cz = s.coverZ - s.z
                val dc = hypot(cx, cz)
                if (dc > 0.7f) {
                    vx = cx / dc * 4.2f; vz = cz / dc * 4.2f
                } else if (s.ammo <= magOf(s) / 2 && s.reloadT <= 0f) {
                    startBotReload(s)
                }
            } else {
                // обход: держится на дистанции и заходит сбоку
                s.flankT -= dt
                if (s.flankT <= 0f) { s.flankT = 2f + rf() * 2f; s.flank = if (rnd.nextBoolean()) 1f else -1f }
                val d = if (s.pistol) 14f else 24f
                val ang = atan2(s.x - tgt.x, s.z - tgt.z) + s.flank * 0.5f
                val gx = tgt.x + sin(ang) * d
                val gz = tgt.z + cos(ang) * d
                val gdx = gx - s.x; val gdz = gz - s.z
                val gd = hypot(gdx, gdz)
                if (s.hp >= 40f || dist <= 3f) {
                    if (gd > 1.2f) { vx = gdx / gd * 3.4f; vz = gdz / gd * 3.4f }
                } else {
                    // ранен и не нашёл укрытие: отходим
                    vx = -dx / dist * 3.6f; vz = -dz / dist * 3.6f
                }
                if (s.ammo < magOf(s) / 3 && s.reloadT <= 0f) startBotReload(s)
            }
            turn(s, atan2(dx, dz), 5f * dt)
            if (s.gren > 0 && s.gCd <= 0f && dist in 10f..26f && rf() < dt * 0.5f) botThrow(s, tgt, dist)
            botFire(s, tgt, dist, dt)
        } else if (tgt != null && s.seeT > 0f) {
            // цель пропала из виду: помним, где была
            s.seeT -= dt
            if (s.mode == 2) {
                if (s.seeT <= 0f) s.mode = 0
            } else {
                val dx = s.lx - s.x; val dz = s.lz - s.z
                val dd = hypot(dx, dz)
                if (dd < 2.5f) { s.tgt = null; s.mode = 0 }
                else {
                    turn(s, atan2(dx, dz), 4f * dt)
                    if (abs(normAng(atan2(dx, dz) - s.yaw)) < 1.0f) { vx = sin(s.yaw) * 3.4f; vz = cos(s.yaw) * 3.4f }
                }
            }
        } else if (visibleDrone(s) != null) {
            // бот без цели видит дрон: стреляет по нему
            aimWant = 1f
            shootDrone(s, visibleDrone(s)!!, dt)
        } else if (isCrew(s) && !tanks[s.team].dead) {
            // экипаж: без цели идёт к своему танку и садится на место по номеру
            s.tgt = null; s.mode = 0; s.hasLos = false
            val tk = tanks[s.team]
            if (hypot(tk.x - s.x, tk.z - s.z) < 4f) {
                val seat = seatFor(tk, s.slot)
                if (seat >= 0) { boardTank(s, tk, seat); return }
            }
            val want = atan2(tk.x - s.x, tk.z - s.z)
            turn(s, want, 4f * dt)
            if (abs(normAng(want - s.yaw)) < 1.0f) { vx = sin(s.yaw) * 3.4f; vz = cos(s.yaw) * 3.4f }
        } else {
            s.tgt = null; s.mode = 0; s.hasLos = false
            val L = squadLeader(s.squad)
            var tx = s.x
            var tz = s.z
            if (L != null) {
                if (s.isLeader || s === L) {
                    tx = goals[s.squad][0]; tz = goals[s.squad][1]
                } else {
                    val a = s.slot * 1.57f + 0.8f
                    tx = L.x + sin(a) * 3.2f
                    tz = L.z + cos(a) * 3.2f
                }
            }
            val dx = tx - s.x; val dz = tz - s.z
            val dd = hypot(dx, dz)
            if (dd > 2.2f) {
                val want = atan2(dx, dz)
                turn(s, want, 4f * dt)
                if (abs(normAng(want - s.yaw)) < 1.0f) { vx = sin(s.yaw) * 3.2f; vz = cos(s.yaw) * 3.2f }
            }
        }
        s.aiming += (aimWant - s.aiming) * min(1f, dt * 6f)
        s.sling += ((if (!s.pistol && s.mode == 0 && !s.dead) 1f else 0f) - s.sling) * min(1f, dt * 3f)
        steer(s, vx, vz)
        botMove(s, steerOut[0], steerOut[1], dt)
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
    private val lm = FloatArray(16)
    private val tm = FloatArray(16)
    private val ry = FloatArray(16)
    private val rxm = FloatArray(16)
    private val gb = FloatArray(16)

    private fun partAt(b: FloatArray, cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int, flash: Float) {
        Mat.translate(m1, cx, cy, cz)
        Mat.mul(b, m1, m2)
        Gfx.cube(m2, sx, sy, sz, col, flash)
    }

    /** Модель отрезка от (p0) до (p1) в мировых/локальных координатах. Возвращает длину. */
    private fun segModel(out: FloatArray, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float): Float {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-5f) return 0f
        val hor = sqrt(dx * dx + dz * dz)
        val yw = atan2(dx, dz)
        val pt = atan2(dy, hor)
        Mat.translate(tm, (x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)
        Mat.rotY(ry, yw)
        Mat.rotX(rxm, -pt)
        Mat.mul(ry, rxm, ry)
        Mat.mul(tm, ry, out)
        return len
    }

    /** Отрезок-рука/ствол в локальных координатах солдата. */
    private fun seg(b: FloatArray, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, th: Float, col: Int, fl: Float) {
        val len = segModel(lm, x0, y0, z0, x1, y1, z1)
        if (len <= 0f) return
        Mat.mul(b, lm, pm)
        Gfx.cyl(pm, th, th, len, col, fl)
    }

    private fun joint(b: FloatArray, x: Float, y: Float, z: Float, sz: Float, col: Int, fl: Float) {
        Mat.translate(lm, x, y, z)
        Mat.mul(b, lm, pm)
        Gfx.ball(pm, sz, sz, sz, col, fl)
    }

    private val skins = intArrayOf(0xC9A27E, 0xB98B65, 0x8D5E3C)
    private val upM = FloatArray(16)

    private fun ballAt(b: FloatArray, cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int, flash: Float) {
        Mat.translate(m1, cx, cy, cz)
        Mat.mul(b, m1, m2)
        Gfx.ball(m2, sx, sy, sz, col, flash)
    }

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
        val band = if (t0) 0xFFFFFF else 0xC62828
        val pants = if (t0) 0x434C30 else 0x574A37
        val glove = 0x2A2A2A
        val fl = if (s.hitT > 0f) 0.45f else 0f
        val run = if (s.dead) 0f else min(1f, s.spd / 3f)
        val sw = sin(s.walk) * 0.8f * run
        // корпус покачивается на шагах
        val bodyY = abs(sin(s.walk)) * 0.035f * run
        Mat.translate(m3, 0f, bodyY, 0f)
        Mat.mul(base, m3, upM)
        // ноги
        limb(base, -0.12f, 0.85f, 0f, sw, 0f, -0.3f, 0f, 0.17f, 0.6f, 0.2f, pants, fl)
        limb(base, -0.12f, 0.85f, 0f, sw, 0f, -0.72f, 0.03f, 0.18f, 0.25f, 0.27f, 0x2A2A2A, fl)
        limb(base, 0.12f, 0.85f, 0f, -sw, 0f, -0.3f, 0f, 0.17f, 0.6f, 0.2f, pants, fl)
        limb(base, 0.12f, 0.85f, 0f, -sw, 0f, -0.72f, 0.03f, 0.18f, 0.25f, 0.27f, 0x2A2A2A, fl)
        // торс и голова
        ballAt(upM, 0f, 1.15f, 0f, 0.52f, 0.62f, 0.3f, uni, fl)
        ballAt(upM, 0f, 1.2f, 0.01f, 0.55f, 0.38f, 0.34f, vest, fl)
        ballAt(upM, 0f, 1.62f, 0f, 0.24f, 0.26f, 0.26f, skins[s.skin], fl)
        ballAt(upM, 0f, 1.75f, -0.01f, 0.31f, 0.15f, 0.33f, helm, fl)
        ballAt(upM, 0f, 1.67f, -0.12f, 0.3f, 0.12f, 0.1f, helm, fl)
        ballAt(upM, 0f, 1.5f, 0f, 0.2f, 0.2f, 0.2f, skins[s.skin], fl)
        ballAt(upM, 0.3f, 1.38f, 0.05f, 0.22f, 0.22f, 0.22f, uni, fl)
        ballAt(upM, -0.3f, 1.38f, 0.05f, 0.22f, 0.22f, 0.22f, uni, fl)
        if (s.dead) {
            partAt(base, 0.9f, 0.1f, 0.1f, 0.07f, 0.1f, 0.85f, 0x222222, 0f)
            return
        }
        // оружие и руки: плавно переходят из положения «опущено» в «к бою»
        val a = s.aiming
        val pistol = s.pistol
        val bob = sin(s.walk * 2f) * (0.012f + 0.012f * run) * (1f - a)
        // перезарядка: оружие опускается к груди, левая рука тянется к магазину
        val rl = if (s.reloadT > 0f) sin((1f - s.reloadT / RELOAD[if (pistol) 1 else 0]).coerceIn(0f, 1f) * 3.14159f) else 0f
        // оружие всегда перед грудью: в спокойной стойке чуть ниже, в прицеле выше
        // винтовка за спиной при патруле: sl = 1, в бою или у прицела уходит к груди
        val sl = s.sling * (1f - a)
        val gx = lerp(lerp(if (pistol) 0.16f else 0.1f, if (pistol) 0.14f else 0.05f, a) - 0.05f * rl, 0.12f, sl)
        val gy = lerp(lerp(1.12f, if (pistol) 1.3f else 1.27f, a) + bob - 0.22f * rl, 1.32f, sl)
        val gz = lerp(lerp(0.3f, if (pistol) 0.22f else 0.25f, a) + 0.12f * rl, -0.4f, sl)
        Mat.translate(m3, gx, gy, gz)
        Mat.mul(upM, m3, gb)
        if (!pistol) {
            partAt(gb, 0f, 0f, 0f, 0.09f, 0.1f, 0.8f, 0x2B2B2B, fl)
            partAt(gb, 0f, 0.01f, 0.5f, 0.03f, 0.03f, 0.25f, 0x111111, fl)
            partAt(gb, 0f, -0.01f, -0.5f, 0.06f, 0.12f, 0.25f, 0x5A4630, fl)
            partAt(gb, 0f, -0.12f, 0.08f, 0.05f, 0.18f, 0.08f, 0x1C1C1C, fl)
        } else {
            partAt(gb, 0f, 0.02f, 0.1f, 0.05f, 0.06f, 0.3f, 0x2A2A2A, fl)
            partAt(gb, 0f, -0.07f, -0.02f, 0.05f, 0.14f, 0.07f, 0x1F1F1F, fl)
        }
        // руки: правая на рукояти, левая на цевье; локти считаются от плеча до кисти (два сегмента по 0.3 м)
        val rh0 = floatArrayOf(gx, gy + (if (pistol) -0.07f else -0.12f), gz + (if (pistol) 0.0f else 0.08f))
        val rh = floatArrayOf(lerp(rh0[0], 0.25f, sl), lerp(rh0[1], 1.0f, sl), lerp(rh0[2], -0.2f, sl))
        val lhAim = floatArrayOf(gx, gy + (if (pistol) -0.1f else -0.04f) - 0.14f * rl, gz + (if (pistol) 0.06f else 0.3f))
        val lh0 = floatArrayOf(lhAim[0], lhAim[1] + sin(s.walk) * 0.008f, lhAim[2])
        val lh = floatArrayOf(lerp(lh0[0], -0.25f, sl), lerp(lh0[1], 0.95f, sl), lerp(lh0[2], 0.0f, sl))
        val shR = floatArrayOf(0.3f, 1.38f, 0.05f)
        val shL = floatArrayOf(-0.3f, 1.38f, 0.05f)
        val elR = bendElbow(shR, rh, 1f)
        val elL = bendElbow(shL, lh, -1f)
        seg(upM, shR[0], shR[1], shR[2], elR[0], elR[1], elR[2], 0.14f, uni, fl)
        seg(upM, elR[0], elR[1], elR[2], rh[0], rh[1], rh[2], 0.13f, uni, fl)
        joint(upM, rh[0], rh[1], rh[2], 0.12f, glove, fl)
        seg(upM, shL[0], shL[1], shL[2], elL[0], elL[1], elL[2], 0.14f, uni, fl)
        seg(upM, elL[0], elL[1], elL[2], lh[0], lh[1], lh[2], 0.13f, uni, fl)
        joint(upM, lh[0], lh[1], lh[2], 0.12f, glove, fl)
        // таз: соединяет торс и ноги
        ballAt(base, 0f, 0.98f, 0f, 0.5f, 0.3f, 0.3f, pants, fl)
        // повязка на левом плече (лента команды)
        val b0x = shL[0] + (elL[0] - shL[0]) * 0.25f; val b0y = shL[1] + (elL[1] - shL[1]) * 0.25f; val b0z = shL[2] + (elL[2] - shL[2]) * 0.25f
        val b1x = shL[0] + (elL[0] - shL[0]) * 0.45f; val b1y = shL[1] + (elL[1] - shL[1]) * 0.45f; val b1z = shL[2] + (elL[2] - shL[2]) * 0.45f
        seg(upM, b0x, b0y, b0z, b1x, b1y, b1z, 0.16f, band, fl)
        if (s.flash > 0f) partAt(gb, 0f, 0.01f, if (pistol) 0.38f else 0.98f, 0.14f, 0.14f, 0.12f, 0xFFE070, 0.2f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** Положение локтя для двухсегментной руки длиной 0.3 + 0.3: локоть уходит вниз и наружу (side: +1 правая, -1 левая). */
    private fun bendElbow(sh: FloatArray, hd: FloatArray, side: Float): FloatArray {
        val dx = hd[0] - sh[0]; val dy = hd[1] - sh[1]; val dz = hd[2] - sh[2]
        val d = sqrt(dx * dx + dy * dy + dz * dz).coerceIn(0.05f, 0.58f)
        val ux = dx / max(d, 1e-4f); val uy = dy / max(d, 1e-4f); val uz = dz / max(d, 1e-4f)
        val h = sqrt(max(0f, 0.09f - (d * 0.5f) * (d * 0.5f)))
        var px = side * 0.6f; var py = -1f; var pz = -0.2f
        val dot = px * ux + py * uy + pz * uz
        px -= ux * dot; py -= uy * dot; pz -= uz * dot
        val pl = max(sqrt(px * px + py * py + pz * pz), 1e-4f)
        return floatArrayOf(
            (sh[0] + hd[0]) * 0.5f + px / pl * h,
            (sh[1] + hd[1]) * 0.5f + py / pl * h,
            (sh[2] + hd[2]) * 0.5f + pz / pl * h)
    }

    // AK-47 по референсу (вид сбоку): ствол вдоль -z, приклад в +z, магазин вниз и к стволу.
    // Координаты референса (пиксели, 800 px ~ 0.9 м): z = -0.45 + px*0.00112, y = (48 - py)*0.00112.
    private fun akZ(px: Float): Float = -0.45f + px * 0.00112f
    private fun akY(py: Float): Float = (48f - py) * 0.00112f

    /** Прямоугольная деталь между двумя px по длине, центр по высоте py, высота/ширина в метрах. */
    private fun akB(b: FloatArray, p0: Float, p1: Float, pc: Float, h: Float, w: Float, col: Int, fl: Float) {
        partAt(b, 0f, akY(pc), (akZ(p0) + akZ(p1)) * 0.5f, w, h, abs(akZ(p1) - akZ(p0)), col, fl)
    }

    /** Наклонная деталь (магазин, рукоять, приклад): поворот вокруг X, размеры по своим осям. */
    private fun akTilt(b: FloatArray, cx: Float, cy: Float, cz: Float, ax: Float,
                       sx: Float, sy: Float, sz: Float, col: Int, fl: Float) {
        Mat.translate(m3, cx, cy, cz)
        Mat.rotX(m4, ax)
        Mat.mul(m3, m4, m3)
        Mat.mul(b, m3, pm)
        partAt(pm, 0f, 0f, 0f, sx, sy, sz, col, fl)
    }

    private fun drawRifle(b: FloatArray, fl: Float) {
        val metal = 0x3A3A3A; val dark = 0x262626; val steel = 0x5E5E5E; val recv = 0x6F6F6F
        val wood = 0x7F4A1E
        akB(b, 0f, 25f, 48f, 0.024f, 0.024f, dark, fl)          // дульный тормоз
        akB(b, 25f, 215f, 48f, 0.018f, 0.018f, metal, fl)        // ствол
        akB(b, 60f, 215f, 30f, 0.026f, 0.03f, steel, fl)         // газовая трубка
        akB(b, 40f, 62f, 40f, 0.03f, 0.02f, metal, fl)           // мушка
        akB(b, 215f, 345f, 52f, 0.07f, 0.05f, wood, fl)          // цевьё
        akB(b, 300f, 600f, 45f, 0.1f, 0.065f, recv, fl)          // ствольная коробка
        akB(b, 320f, 520f, 20f, 0.02f, 0.05f, recv, fl)          // крышка ствольной коробки
        akB(b, 320f, 360f, 5f, 0.02f, 0.02f, metal, fl)          // прицельная планка
        akTilt(b, 0f, -0.117f, -0.0125f, 0.38f, 0.05f, 0.16f, 0.03f, steel, fl)   // магазин
        akTilt(b, 0f, -0.087f, 0.175f, -0.36f, 0.035f, 0.09f, 0.04f, wood, fl)    // пистолетная рукоять
        akB(b, 455f, 520f, 100f, 0.035f, 0.012f, dark, fl)       // скоба спусковой
        akTilt(b, 0f, -0.036f, 0.33f, 0.2f, 0.05f, 0.07f, 0.25f, wood, fl)        // приклад
        akTilt(b, 0f, -0.075f, 0.44f, 0.2f, 0.05f, 0.08f, 0.012f, dark, fl)       // затыльник
    }

    private fun drawShotgun(b: FloatArray, fl: Float) {
        partAt(b, 0f, 0f, -0.05f, 0.05f, 0.08f, 0.7f, 0x2F2A22, fl)
        partAt(b, 0f, 0.035f, -0.5f, 0.035f, 0.035f, 0.5f, 0x161616, fl)
        partAt(b, 0f, -0.03f, -0.3f, 0.06f, 0.05f, 0.18f, 0x5A4630, fl)
        partAt(b, 0f, -0.02f, 0.42f, 0.05f, 0.11f, 0.3f, 0x5A4630, fl)
        partAt(b, 0f, -0.11f, 0.15f, 0.05f, 0.12f, 0.06f, 0x2F2A22, fl)
    }

    private fun drawSniper(b: FloatArray, fl: Float) {
        partAt(b, 0f, 0.02f, -0.4f, 0.03f, 0.03f, 0.9f, 0x1A1A1A, fl)
        partAt(b, 0f, 0f, 0.05f, 0.06f, 0.09f, 0.35f, 0x2E3A22, fl)
        partAt(b, 0f, 0.1f, 0f, 0.05f, 0.05f, 0.22f, 0x101010, fl)
        partAt(b, 0f, -0.03f, 0.36f, 0.05f, 0.12f, 0.3f, 0x4A5238, fl)
        partAt(b, 0f, -0.12f, 0.18f, 0.05f, 0.12f, 0.06f, 0x1F1F1F, fl)
    }

    private fun drawPistol(b: FloatArray, fl: Float) {
        partAt(b, 0f, 0.02f, -0.12f, 0.05f, 0.06f, 0.3f, 0x2A2A2A, fl)
        partAt(b, 0f, -0.02f, -0.02f, 0.05f, 0.08f, 0.1f, 0x1F1F1F, fl)
        partAt(b, 0f, -0.1f, 0.02f, 0.05f, 0.16f, 0.08f, 0x1F1F1F, fl)
        partAt(b, 0f, -0.07f, 0.0f, 0.08f, 0.1f, 0.1f, 0x4A5238, fl)
        partAt(b, 0f, 0.0f, -0.28f, 0.02f, 0.02f, 0.04f, 0x111111, fl)
    }

    private fun limb(b: FloatArray, px: Float, py: Float, pz: Float, ang: Float,
                     cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int, flash: Float) {
        Mat.translate(m3, px, py, pz)
        Mat.rotX(m4, ang)
        Mat.mul(m3, m4, m3)
        Mat.mul(b, m3, pm)
        ballAt(pm, cx, cy, cz, sx, sy, sz, col, flash)
    }

    /** Где лежат руки на оружии (смещение от точки крепления): правая на рукояти, левая на цевье. */
    private val gripR = arrayOf(floatArrayOf(0f, -0.085f, 0.17f), floatArrayOf(0f, -0.07f, 0.0f),
        floatArrayOf(0f, -0.11f, 0.15f), floatArrayOf(0f, -0.12f, 0.18f))
    private val gripL = arrayOf(floatArrayOf(0f, -0.03f, -0.15f), floatArrayOf(0f, -0.11f, -0.03f),
        floatArrayOf(0f, -0.06f, -0.30f), floatArrayOf(0f, -0.05f, -0.20f))

    /** Руки от плеч (в координатах камеры) к оружию: обе руки на любом стволе. */
    private fun drawArms(bx: Float, by: Float, bz: Float) {
        Mat.identity(ident)
        val sleeve = 0x56623D
        val glove = 0x2A2A2A
        val sr = floatArrayOf(0.28f, -0.55f, 0.05f)
        val sl = floatArrayOf(-0.24f, -0.55f, 0.0f)
        val gr = gripR[wpn]
        val gl = gripL[wpn]
        val hr = floatArrayOf(bx + gr[0], by + gr[1], bz + gr[2])
        val hl = floatArrayOf(bx + gl[0], by + gl[1], bz + gl[2])
        val er = floatArrayOf((sr[0] + hr[0]) * 0.5f + 0.06f, min(sr[1], hr[1]) - 0.15f, (sr[2] + hr[2]) * 0.5f + 0.12f)
        val el = floatArrayOf((sl[0] + hl[0]) * 0.5f - 0.05f, min(sl[1], hl[1]) - 0.15f, (sl[2] + hl[2]) * 0.5f + 0.05f)
        seg(ident, sr[0], sr[1], sr[2], er[0], er[1], er[2], 0.075f, sleeve, 0f)
        seg(ident, er[0], er[1], er[2], hr[0], hr[1], hr[2], 0.065f, sleeve, 0f)
        joint(ident, hr[0], hr[1], hr[2], 0.09f, glove, 0f)
        seg(ident, sl[0], sl[1], sl[2], el[0], el[1], el[2], 0.075f, sleeve, 0f)
        seg(ident, el[0], el[1], el[2], hl[0], hl[1], hl[2], 0.065f, sleeve, 0f)
        joint(ident, hl[0], hl[1], hl[2], 0.09f, glove, 0f)
    }

    private fun drawViewmodel() {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        Mat.perspective(proj, 58f, aspect, 0.03f, 10f)
        Gfx.begin(proj, 0f, 0f, 0f, 1e5f, 2e5f)
        val a = ads
        val pistol = wpn == 1
        val sw = if (swapT > 0f) sin(swapT / 0.35f * PIF) else 0f
        val px = if (pistol) 0.2f else 0.16f
        val bx = px * (1f - a) + sin(bob) * 0.006f * (1f - a)
        var by = (if (pistol) -0.2f else -0.19f) * (1f - a) - 0.105f * a + abs(sin(bob * 2f)) * 0.005f * (1f - a) - 0.25f * sw
        val bz = -0.40f * (1f - a) - 0.27f * a + recoil * 0.045f
        var rl = 0f
        if (reloadT > 0f) {
            val p = 1f - reloadT / RELOAD[wpn]
            rl = sin(p * PIF)
            by -= 0.22f * rl
        }
        Mat.translate(m1, bx, by, bz)
        Mat.rotX(m2, recoil * 0.05f - 0.6f * rl)
        Mat.mul(m1, m2, base)
        when (wpn) {
            0 -> drawRifle(base, 0f)
            1 -> drawPistol(base, 0f)
            2 -> drawShotgun(base, 0f)
            else -> drawSniper(base, 0f)
        }
        drawArms(bx, by, bz)
        if (flashT > 0f) partAt(base, 0f, 0.012f, when (wpn) { 1 -> -0.4f; 0 -> -0.47f; else -> -0.66f }, 0.09f, 0.09f, 0.06f, 0xFFE070, 0.25f)
    }

    /** Ставит пулю-трассер: короткий светящийся отрезок позади головы пули. */
    private fun drawBullets() {
        for (b in bullets) {
            val headT = b.travel
            val tailT = max(0f, headT - (if (b.pistol) 2.2f else 4.5f))
            val hx = b.ox + b.dx * headT; val hy = b.oy + b.dy * headT; val hz = b.oz + b.dz * headT
            val tx = b.ox + b.dx * tailT; val ty = b.oy + b.dy * tailT; val tz = b.oz + b.dz * tailT
            val len = segModel(lm, tx, ty, tz, hx, hy, hz)
            if (len <= 0.05f) continue
            val col = if (b.pistol) 0xFFFFFF else 0xFFD54F
            Gfx.cube(lm, 0.05f, 0.05f, len, col, 0.5f)
        }
    }

    // ------------------------------------------------------------ сеть

    private val mp: Boolean get() = host != null

    fun setupNet(h: NetHost?, c: NetClient?) {
        host = h
        client = c
        if (c != null) {
            soldiers.clear(); bullets.clear(); grenadeList.clear(); drones.clear()
            me = Soldier(0f, 0f, 0, true)
            me.id = -1
        }
    }

    fun netDebug(): String = "soldiers=" + soldiers.size + " me=(" + me.x + "," + me.z + ") id=" + me.id + " state=" + state + " tickets=" + ticketsW + "/" + ticketsR + " bullets=" + bullets.size + " grenades=" + grenadeList.size + " hp=" + me.hp

    /** Хост: новые клиенты получают бойца, ушедшие — убираются. */
    private fun hostTick() {
        val h = host ?: return
        for (c in h.clients) {
            if (soldiers.none { it.id == c.slot }) {
                val s = Soldier(rr(-25f, 25f), -BASE_Z - rf() * 4f, 0, false)
                s.id = c.slot
                s.netCtl = c.ctl
                s.ammo = MAG[0]; s.res = RES0[0]
                place(s)
                soldiers.add(s)
                msg = "ИГРОК ПОДКЛЮЧИЛСЯ"; msgT = 2f
            }
        }
        soldiers.removeAll { it.netCtl != null && h.clients.none { c -> c.slot == it.id } }
    }

    private fun respawnMe() {
        me.dead = false; me.hp = 100f; me.deadT = 0f; me.pooled = false; me.respawnT = 0f
        me.x = rr(-30f, 30f); me.z = -BASE_Z + 6f; me.y = 0f
        vy = 0f; onGround = true
        kamiLeft = KAMI_MAX; scoutCd = 0f
        hurtT = 0f; legT = 0f; armT = 0f; healing = 0f; reloadT = 0f
        // после возрождения полный запас: магазины и резерв всех видов оружия, гранаты
        for (i in 0 until 4) { wAmmo[i] = MAG[i]; wRes[i] = RES0[i] }
        grenades = GRENADES_MAX
        msg = "ВОЗРОЖДЕНИЕ"; msgT = 1.5f
    }

    private fun respawnRemote(s: Soldier) {
        s.dead = false; s.hp = 100f; s.deadT = 0f; s.pooled = false; s.respawnT = 0f
        s.x = rr(-25f, 25f); s.z = -BASE_Z - rf() * 4f
        val wi = if (s.pistol) 1 else 0
        s.ammo = MAG[wi]; s.res = RES0[wi]; s.reloadT = 0f
        s.tgt = null; s.hasLos = false
    }

    /** Удалённый игрок: ходьба, огонь, перезарядка, смена оружия — как у бойца, но по командам клиента. */
    private fun remoteUpdate(s: Soldier, rc: RemoteCtl, dt: Float) {
        val f = rc.takeFlags()
        if (s.dead) {
            s.deadT += dt; s.respawnT += dt
            if (s.respawnT > 3f) respawnRemote(s)
            return
        }
        if (s.hitT > 0f) s.hitT -= dt
        if (s.flash > 0f) s.flash -= dt
        if (f and F_SWAP != 0) {
            s.pistol = !s.pistol
            s.ammo = MAG[if (s.pistol) 1 else 0]
            s.reloadT = 0f
        }
        val wi = if (s.pistol) 1 else 0
        if (f and F_RELOAD != 0 && s.reloadT <= 0f && s.ammo < MAG[wi] && s.res > 0) s.reloadT = RELOAD[wi]
        if (s.reloadT > 0f) {
            s.reloadT -= dt
            if (s.reloadT <= 0f) {
                val take = min(MAG[wi] - s.ammo, s.res)
                s.ammo += take; s.res -= take
            }
        }
        var mx = rc.mx
        var my = rc.my
        val len = hypot(mx, my)
        if (len > 1f) { mx /= len; my /= len }
        val yw = rc.yaw
        s.yaw = yw
        tmpP[0] = s.x + (sin(yw) * my - cos(yw) * mx) * 4.4f * dt
        tmpP[1] = s.z + (cos(yw) * my + sin(yw) * mx) * 4.4f * dt
        world.resolve(tmpP, 0.4f, 0f)
        val moved = hypot(tmpP[0] - s.x, tmpP[1] - s.z)
        s.x = tmpP[0]; s.z = tmpP[1]
        s.spd += (moved / dt - s.spd) * min(1f, dt * 8f)
        s.walk += s.spd * dt * 2.6f
        s.aiming += (1f - s.aiming) * min(1f, dt * 6f)
        s.sling += ((if (!s.pistol && s.mode == 0 && !s.dead) 1f else 0f) - s.sling) * min(1f, dt * 3f)
        s.shootT -= dt
        val trig = if (s.pistol) rc.fire && !s.prevFire else rc.fire
        s.prevFire = rc.fire
        if (trig && s.reloadT <= 0f && s.shootT <= 0f) {
            if (s.ammo > 0) remoteShoot(s, rc)
            else if (s.res > 0) s.reloadT = RELOAD[wi]
        }
    }

    private fun remoteShoot(s: Soldier, rc: RemoteCtl) {
        val wi = if (s.pistol) 1 else 0
        s.ammo--
        s.shootT = FIRE_INT[wi]
        s.flash = 0.05f
        val sp = (SPREAD[wi] + (s.spd / 4.4f) * 0.9f) * 0.01745f
        val yw = rc.yaw + rr(-sp, sp)
        val pt = rc.pitch + rr(-sp, sp)
        val cp = cos(pt)
        fireRay(s, s.x, 1.55f, s.z, sin(yw) * cp, sin(pt), cos(yw) * cp, DMG[wi], BSPEED[wi], wi == 1, RANGE[wi])
        sfxAt(SND_SHOT, s.x, s.z, 0.8f)
    }

    /** Хост шлёт снимок раз в два кадра (около 30 раз в секунду). */
    private fun netSend() {
        val h = host ?: return
        netFrame++
        if (netFrame % 2 == 0) h.snap = buildSnap()
    }

    private fun buildSnap(): String {
        val sb = StringBuilder("SNAP ")
        sb.append(soldiers.size)
        for (s in soldiers) {
            sb.append(' ').append(s.id).append(' ').append(s.team)
            sb.append(' ').append(s.x).append(' ').append(s.z).append(' ').append(s.yaw)
            sb.append(' ').append(s.hp).append(' ').append(if (s.dead) 1 else 0)
            sb.append(' ').append(if (s.pistol) 1 else 0).append(' ').append(s.walk)
            sb.append(' ').append(s.spd).append(' ').append(s.aiming).append(' ').append(s.hitT)
            sb.append(' ').append(s.flash).append(' ').append(s.ammo).append(' ').append(s.res)
        }
        sb.append(' ').append(bullets.size)
        for (b in bullets) {
            sb.append(' ').append(b.ox).append(' ').append(b.oy).append(' ').append(b.oz)
            sb.append(' ').append(b.dx).append(' ').append(b.dy).append(' ').append(b.dz)
            sb.append(' ').append(b.travel).append(' ').append(b.dist).append(' ').append(b.speed)
            sb.append(' ').append(if (b.pistol) 1 else 0).append(' ').append(b.range)
        }
        sb.append(' ').append(grenadeList.size)
        for (g in grenadeList) sb.append(' ').append(g.x).append(' ').append(g.y).append(' ').append(g.z).append(' ').append(g.fuse)
        sb.append(' ').append(drones.size)
        for (d in drones) sb.append(' ').append(d.team).append(' ').append(d.kind).append(' ').append(d.x).append(' ').append(d.y).append(' ').append(d.z).append(' ').append(d.hp)
        sb.append(' ').append(ticketsW).append(' ').append(ticketsR).append(' ').append(state)
        sb.append(' ').append(evList.size)
        for (e in evList) sb.append(' ').append(e[0].toInt()).append(' ').append(e[1]).append(' ').append(e[2]).append(' ').append(e[3])
        evList.clear()
        return sb.toString()
    }

    /** Клиент: разбор снимка хоста (порядок полей совпадает с buildSnap). */
    private fun applySnap(line: String) {
        val t = line.split(' ')
        var i = 1
        fun f(): Float = t[i++].toFloat()
        val myId = client?.myId ?: -1
        val nS = f().toInt()
        val seen = HashSet<Int>()
        repeat(nS) {
            val id = f().toInt()
            val team = f().toInt()
            val x = f(); val z = f(); val yaw = f(); val hp = f()
            val dead = f() > 0.5f
            val pistol = f() > 0.5f
            val walk = f(); val spd = f(); val aiming = f(); val hitT = f(); val flash = f()
            val ammo = f().toInt(); val res = f().toInt()
            var s = soldiers.firstOrNull { it.id == id }
            if (s == null) {
                s = Soldier(x, z, team, false)
                s.id = id
                s.yaw = yaw
                soldiers.add(s)
            }
            s.nx = x; s.nz = z; s.nyaw = yaw
            if (dead && !s.dead) s.deadT = 0f
            if (!s.dead && !dead) { /* позиция сглаживается в clientUpdate */ }
            if (s.id == myId && s.x == 0f && s.z == 0f) { s.x = x; s.z = z }
            s.dead = dead; s.hp = hp; s.pistol = pistol; s.walk = walk; s.spd = spd; s.aiming = aiming
            if (hitT > 0f) s.hitT = 0.12f
            if (flash > 0f) s.flash = 0.05f
            if (id == myId) {
                me = s
                wpn = if (pistol) 1 else 0
                wAmmo[wpn] = ammo; wRes[wpn] = res
            }
            seen.add(id)
        }
        soldiers.removeAll { it.id !in seen }
        val nB = f().toInt()
        bullets.clear()
        repeat(nB) {
            val ox = f(); val oy = f(); val oz = f()
            val dx = f(); val dy = f(); val dz = f()
            val tr = f(); val dist = f(); val sp = f()
            val pis = f() > 0.5f
            val rg = f()
            val b = Bullet(ox, oy, oz, dx, dy, dz, dist, sp, me, 0f, null, 0, pis, rg)
            b.travel = tr
            bullets.add(b)
        }
        val nG = f().toInt()
        grenadeList.clear()
        repeat(nG) {
            val x = f(); val y = f(); val z = f(); val fu = f()
            grenadeList.add(Grenade(x, y, z, 0f, 0f, 0f, fu, null))
        }
        val nD = f().toInt()
        drones.clear()
        repeat(nD) {
            val tm = f().toInt(); val k = f().toInt(); val x = f(); val y = f(); val z = f(); val hp = f()
            val dr = Drone(x, y, z, k, 1f)
            dr.hp = hp; dr.team = tm
            drones.add(dr)
        }
        ticketsW = f().toInt(); ticketsR = f().toInt(); state = f().toInt()
        val nE = f().toInt()
        repeat(nE) {
            val id = f().toInt(); val x = f(); val z = f(); val base = f()
            sfxAt(id, x, z, base)
        }
    }

    /** Клиент: своё управление локально, мир — из снимка с плавным сглаживанием. */
    private fun clientUpdate(dt: Float) {
        val c = client ?: return
        if (msgT > 0f) msgT -= dt
        Input.takeLook(lookBuf)
        val k = 0.0042f * sensK
        yaw -= lookBuf[0] * k
        pitch = (pitch - lookBuf[1] * k).coerceIn(-1.45f, 1.45f)
        c.aimYaw = yaw
        c.aimPitch = pitch
        me.yaw = yaw
        val line = c.lastSnap
        if (line.isNotEmpty() && line !== appliedSnap) { appliedSnap = line; applySnap(line) }
        val k2 = min(1f, dt * 18f)
        for (s in soldiers) {
            s.x += (s.nx - s.x) * k2
            s.z += (s.nz - s.z) * k2
            if (s !== me) s.yaw += normAng(s.nyaw - s.yaw) * k2
        }
        if (me.dead) { msg = "ВЫ ПОГИБЛИ: ВОЗРОЖДЕНИЕ"; msgT = 0.3f }
        if (c.lost) { msg = "СВЯЗЬ С ХОСТОМ ПОТЕРЯНА"; msgT = 0.3f }
    }

    // ------------------------------------------------------------ отряды и билеты

    private fun spawnSquad(sq: Int, team: Int, n: Int, cz: Float, yw: Float, leaderFirst: Boolean) {
        for (k in 0 until n) {
            val x = -20f + k * (40f / max(1, n - 1)) + rr(-1f, 1f)
            val s = newBot(x, cz + rr(-2f, 2f), team, yw)
            s.squad = sq
            s.slot = k
            s.isLeader = leaderFirst && k == 0
            soldiers.add(s)
        }
    }

    /** Командир отряда: первый живой с флагом командира, иначе назначается следующий живой. */
    private fun squadLeader(sq: Int): Soldier? {
        val cur = soldiers.firstOrNull { it.squad == sq && it.isLeader && !it.dead }
        if (cur != null) return cur
        val nxt = soldiers.firstOrNull { it.squad == sq && !it.dead } ?: return null
        nxt.isLeader = true
        return nxt
    }

    /** Куда ведёт командир: к последней известной позиции врага, без неё — блуждание по нейтральной полосе. */
    private fun pickGoal(sq: Int) {
        val team = if (sq <= 1) 0 else 1
        if (knowT[team] > time) {
            goals[sq][0] = knowX[team] + rr(-12f, 12f)
            goals[sq][1] = knowZ[team] + rr(-12f, 12f)
            goalKid[sq] = knowId[team]
        } else {
            goals[sq][0] = rr(-World.HALF * 0.6f, World.HALF * 0.6f)
            goals[sq][1] = rr(-World.HALF * 0.5f, World.HALF * 0.5f)
            goalKid[sq] = -1
        }
        goalT[sq] = rr(20f, 35f)
    }

    private fun updateSquads(dt: Float) {
        for (sq in 0 until 4) {
            val L = squadLeader(sq) ?: continue
            if (L.isPlayer) continue
            val team = if (sq <= 1) 0 else 1
            goalT[sq] -= dt
            val g = goals[sq]
            if (goalT[sq] <= 0f || hypot(L.x - g[0], L.z - g[1]) < 8f || (knowT[team] > time && goalKid[sq] != knowId[team])) pickGoal(sq)
        }
    }

    private fun respawnBot(s: Soldier) {
        s.dead = false; s.hp = 100f; s.deadT = 0f; s.pooled = false
        s.x = rr(-25f, 25f)
        s.z = (if (s.team == 0) -BASE_Z else BASE_Z) + rr(-3f, 3f)
        s.yaw = if (s.team == 0) 0f else PIF
        s.pistol = rf() < 0.3f
        s.ammo = magOf(s); s.reloadT = 0f; s.mode = 0; s.tgt = null; s.hasLos = false
        s.burst = 0; s.shootT = 0f; s.hitT = 0f; s.lastHitT = 99f; s.coverT = 0f
        place(s)
    }

    /** Проекция точки мира в экран: ndc в out[0..1]. false — за камерой или далеко за экраном. */
    fun project(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
        if (w <= 0.01f) return false
        val nx = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w
        val ny = (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w
        out[0] = nx; out[1] = ny
        return abs(nx) < 1.1f && abs(ny) < 1.1f
    }

    fun render() {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val fov = 66f - (if (wpn == 3) 50f else 30f) * ads
        Mat.perspective(proj, fov, aspect, 0.12f, 260f)
        val shake = (if (hurtT > 0f) hurtT * 0.02f else 0f) + (if (boomT > 0f) boomT * 0.12f else 0f)
        val pd = pilot
        val cy = (pd?.yaw ?: yaw) + (rf() - 0.5f) * shake
        val cp = (pd?.pitch ?: pitch) + (rf() - 0.5f) * shake
        val bobY = if (pd == null) abs(sin(bob * 2f)) * 0.04f * (1f - ads) else 0f
        val ex = pd?.x ?: me.x
        val ey = pd?.y ?: (me.y + (if (me.tank != null) 2.1f else eyeH() + bobY))
        val ez = pd?.z ?: me.z
        val fx = sin(cy) * cos(cp)
        val fy = sin(cp)
        val fz = cos(cy) * cos(cp)
        Mat.lookAt(view, ex, ey, ez, ex + fx, ey + fy, ez + fz)
        Mat.mul(proj, view, vp)
        Mat.identity(ident)
        // летом туман дальше: земля зелёная почти до горизонта, а не растворяется в небе
        Gfx.begin(vp, ex, ey, ez, if (world.summer) 80f else 35f, if (world.summer) 215f else 140f)
        Gfx.draw(world.mesh, ident, 1f, 1f, 1f, 1f, 1f, 1f)
        drawPatches(ex, ez)
        for (i in 0 until decN) {
            val dx = decX[i] - ex; val dz = decZ[i] - ez
            if (dx * dx + dz * dz > 4900f) continue
            Mat.translate(m1, decX[i], 0.02f, decZ[i])
            val s = decS[i]
            Gfx.cube(m1, s, 0.02f, s * 0.85f, if (s > 0.8f) 0x520808 else 0x6A0C0C)
        }
        for (s in soldiers) {
            if (s === me || s.tank != null) continue
            val dx = s.x - ex; val dz = s.z - ez
            if (dx * dx + dz * dz > 16900f) continue
            drawSoldier(s)
        }
        drawBullets()
        drawDrones()
        for (k in tanks) drawTank(k)
        for (p in parts) {
            Mat.translate(m1, p.x, p.y, p.z)
            when (p.kind) {
                0 -> Gfx.cube(m1, p.size, p.size, p.size, 0x7A0A0A)
                2 -> Gfx.cube(m1, p.size, p.size, p.size, 0xC9A227, 0.1f)
                3 -> {
                    val a = p.life / p.maxLife
                    val sz = p.size * (1.4f - a * 0.6f)
                    Gfx.cube(m1, sz, sz, sz, if (a > 0.5f) 0xFFA000 else 0xE64A19, 0.25f)
                }
                else -> {
                    val a = p.life / p.maxLife
                    val sz = p.size * (1.6f - a)
                    Gfx.cube(m1, sz, sz, sz, 0xA39D8E)
                }
            }
        }
        for (g in grenadeList) {
            Mat.translate(m1, g.x, g.y, g.z)
            val red = g.fuse < 0.5f && ((g.fuse * 12f).toInt() % 2 == 0)
            Gfx.cube(m1, 0.22f, 0.22f, 0.22f, if (red) 0xB71C1C else 0x4B5320, 0.05f)
        }
        if (!me.dead && pilot == null && me.tank == null && !(wpn == 3 && ads > 0.8f)) drawViewmodel()
    }

    private fun takeControl(d: Drone) {
        pilot = d
        pilotPrevFire = false
        msg = if (d.kind == 0) "РАЗВЕДДРОН: УПРАВЛЕНИЕ" else "КАМИКАДЗЕ: УПРАВЛЕНИЕ"
        msgT = 1.2f
    }

    private fun launchScout() {
        val d = Drone(me.x, me.y + eyeH() + 0.5f, me.z, 0, 60f)
        d.yaw = yaw
        d.pitch = -0.1f
        drones.add(d)
        scoutCd = SCOUT_CD
        takeControl(d)
        sfx(SND_CLICK, 0.6f, 1.4f)
    }

    private fun launchKami() {
        val d = Drone(me.x, me.y + eyeH() - 0.2f, me.z, 1, 25f)
        d.yaw = yaw
        d.pitch = pitch
        drones.add(d)
        kamiLeft--
        takeControl(d)
        sfx(SND_CLICK, 0.6f, 0.8f)
    }

    /** Ручной полёт: стик = ход (вперёд/назад, боком), обзор = поворот. ОГОНЬ у камикадзе = подрыв. */
    private fun pilotUpdate(dt: Float) {
        val d = pilot ?: return
        Input.takeLook(lookBuf)
        val k = 0.0042f * sensK
        d.yaw -= lookBuf[0] * k
        d.pitch = (d.pitch - lookBuf[1] * k).coerceIn(-1.3f, 1.3f)
        var mx = Input.moveX
        var my = Input.moveY
        val len = hypot(mx, my)
        if (len > 1f) { mx /= len; my /= len }
        val cp = cos(d.pitch)
        val fx = sin(d.yaw) * cp; val fy = sin(d.pitch); val fz = cos(d.yaw) * cp
        val rx = -cos(d.yaw); val rz = sin(d.yaw)
        if (d.kind == 0) {
            d.vx = fx * my * 12f + rx * mx * 8f
            d.vy = fy * my * 12f
            d.vz = fz * my * 12f + rz * mx * 8f
        } else {
            d.vx = fx * 18f; d.vy = fy * 18f; d.vz = fz * 18f
        }
        Input.evJump = false; Input.evReload = false; Input.evAds = false; Input.evCrouch = false
        Input.evHeal = false; Input.evGrenade = false; Input.evSwap = false
        val pressedScout = Input.evScout
        val pressedKami = Input.evKami
        Input.evScout = false; Input.evKami = false
        val detonate = Input.evDetonate
        Input.evDetonate = false
        val firePressed = Input.fire && !pilotPrevFire
        pilotPrevFire = Input.fire
        if (pressedScout || pressedKami) {
            // отпустить управление: разведдрон зависает, камикадзе летит прямо
            if (d.kind == 0) { d.vx = 0f; d.vy = 0f; d.vz = 0f }
            pilot = null
            msg = "УПРАВЛЕНИЕ ОТПУЩЕНО"; msgT = 1f
            return
        }
        if ((firePressed || detonate) && d.kind == 1) {
            drones.remove(d)
            pilot = null
            explode(d.x, d.y, d.z, d.owner ?: me, 5f, 120f, d.team)
        }
    }

    private fun updateDrones(dt: Float) {
        // копия списка: взрыв может сбить другой дрон и изменить список
        for (d in drones.toList()) {
            if (d !in drones) continue
            var gone = false
            d.t -= dt
            if (d.owner != null) enemyDroneAI(d)
            val nx = d.x + d.vx * dt
            val ny = d.y + d.vy * dt
            val nz = d.z + d.vz * dt
            if (d.kind == 0) {
                // разведка: высота 3..40 м, стены останавливают
                if (!world.blocksAt(nx, ny, nz, 0.2f)) { d.x = nx; d.z = nz }
                d.y = ny.coerceIn(3f, 40f)
                d.revAcc -= dt
                if (d.revAcc <= 0f) {
                    d.revAcc = 0.25f
                    for (s in soldiers) if (!s.dead && s.team != d.team && hypot(s.x - d.x, s.z - d.z) < 45f) { s.revealT = 4f; reveal(d.team, s.x, s.z) }
                }
                if (d.t <= 0f) gone = true
            } else {
                // камикадзе: подрыв от стены, земли, врага другой стороны или по таймеру
                var boom = d.t <= 0f || ny < 0.3f || world.blocksAt(nx, ny, nz, 0.1f)
                if (!boom) {
                    d.x = nx; d.y = ny; d.z = nz
                    for (s in soldiers) {
                        if (!s.dead && s.team != d.team && hypot(s.x - d.x, s.z - d.z) < 1.8f && d.y < 2.4f) { boom = true; break }
                    }
                }
                if (boom) {
                    drones.remove(d)
                    if (pilot === d) pilot = null
                    explode(d.x, d.y, d.z, d.owner ?: me, 5f, 120f, d.team)
                    continue
                }
            }
            if (gone) {
                drones.remove(d)
                if (pilot === d) pilot = null
            }
        }
    }

    /** Вражеский дрон летает сам: разведка держится в 40 м от ближайшего солдата, камикадзе летит в него. */
    private fun enemyDroneAI(d: Drone) {
        var tgt: Soldier? = null
        var bd = Float.MAX_VALUE
        for (s in soldiers) {
            if (s.dead || s.team == d.team) continue
            val dd = hypot(s.x - d.x, s.z - d.z)
            if (dd < bd) { bd = dd; tgt = s }
        }
        val t = tgt
        if (t == null) { d.vx = 0f; d.vy = 0f; d.vz = 0f; return }
        if (d.kind == 0) {
            val l = max(bd, 0.01f)
            val sp = if (bd > 40f) 9f else 0f
            d.vx = (t.x - d.x) / l * sp
            d.vz = (t.z - d.z) / l * sp
            d.vy = (25f - d.y) * 2f
        } else {
            val dx = t.x - d.x; val dy = t.y + 1.2f - d.y; val dz = t.z - d.z
            val l = max(sqrt(dx * dx + dy * dy + dz * dz), 0.01f)
            d.vx = dx / l * 14f; d.vy = dy / l * 14f; d.vz = dz / l * 14f
        }
    }

    // ------------------------------------------------------------ дроны ИИ, знание врага, танки

    private val seatNames = arrayOf("ВОДИТЕЛЬ И НАВОДЧИК", "ПУЛЕМЁТЧИК")
    private val aimP = FloatArray(3)

    val seated: Boolean get() = me.tank != null

    val nearTank: Boolean get() = tanks.any { !it.dead && hypot(it.x - me.x, it.z - me.z) < 7f }

    val tankInfo: String get() {
        val t = me.tank ?: return ""
        val rl = if (t.reload > 0f) "ПЕРЕЗАРЯДКА " + (t.reload + 0.99f).toInt() + " с" else "СНАРЯД ГОТОВ"
        val extra = if (me.seat == 0) "   " + rl else ""
        return "ТАНК " + max(0, t.hp.toInt()) + "   " + seatNames[me.seat] + extra
    }

    /** Дроны ИИ для обеих сторон: разведка раз в 45 с, камикадзе раз в 25 с, по одному каждого вида на сторону. */
    private fun launchAI(dt: Float) {
        for (i in 0..1) {
            if (aiScoutCd[i] > 0f) aiScoutCd[i] -= dt
            if (aiKamiCd[i] > 0f) aiKamiCd[i] -= dt
        }
        if (state != 0) return
        for (tm in 0..1) {
            val crew = soldiers.filter { !it.dead && it.team == tm }
            if (crew.isEmpty() || soldiers.none { !it.dead && it.team != tm }) continue
            if (aiScoutCd[tm] <= 0f && drones.none { it.team == tm && it.kind == 0 && it.owner != null }) {
                val s = crew[(rf() * crew.size).toInt().coerceAtMost(crew.size - 1)]
                val d = Drone(s.x, 25f, s.z, 0, 60f)
                d.team = tm; d.owner = s
                drones.add(d)
                aiScoutCd[tm] = 45f
            }
            if (aiKamiLeft[tm] > 0 && aiKamiCd[tm] <= 0f && drones.none { it.team == tm && it.kind == 1 && it.owner != null }) {
                val s = crew[(rf() * crew.size).toInt().coerceAtMost(crew.size - 1)]
                val d = Drone(s.x, s.y + 1.6f, s.z, 1, 25f)
                d.team = tm; d.owner = s
                drones.add(d)
                aiKamiLeft[tm]--
                aiKamiCd[tm] = 25f
            }
        }
    }

    /** Команда узнала, где враг. Новые сведения (или заметно сдвинувшаяся цель) перенацеливают отряды. */
    private fun reveal(team: Int, x: Float, z: Float) {
        val fresh = knowT[team] <= time || hypot(knowX[team] - x, knowZ[team] - z) > 15f
        knowX[team] = x; knowZ[team] = z; knowT[team] = time + 15f
        if (fresh) knowId[team]++
    }

    private fun losClear(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Boolean {
        val vx = bx - ax; val vy = by - ay; val vz = bz - az
        val l = sqrt(vx * vx + vy * vy + vz * vz)
        if (l < 1f) return true
        return world.ray(ax, ay, az, vx / l, vy / l, vz / l, l) >= l - 0.3f
    }

    private fun seatFor(t: Tank, preferred: Int): Int {
        if (preferred in 0..1 && t.seats[preferred] == null) return preferred
        for (i in 0..1) if (t.seats[i] == null) return i
        return -1
    }

    private fun boardTank(s: Soldier, t: Tank, seat: Int) {
        t.seats[seat] = s
        s.tank = t; s.seat = seat
        s.tgt = null; s.hasLos = false
    }

    /** Выход из танка: встать сбоку от корпуса. */
    private fun leaveTank(s: Soldier) {
        val t = s.tank ?: return
        if (s.seat in 0..3 && t.seats[s.seat] === s) t.seats[s.seat] = null
        s.tank = null; s.seat = -1
        val a = t.yaw + PIF * 0.5f
        s.x = t.x + sin(a) * 3.2f
        s.z = t.z + cos(a) * 3.2f
        s.y = 0f
    }

    /** Кнопка «ТАНК»: сесть на свободное место или выйти. */
    private fun tankButton() {
        if (me.tank != null) { leaveTank(me); msg = "ВЫ ВЫШЛИ"; msgT = 1f; return }
        val t = tanks.firstOrNull { !it.dead && hypot(it.x - me.x, it.z - me.z) < 7f } ?: return
        val seat = seatFor(t, 0)
        if (seat < 0) { msg = "МЕСТ НЕТ"; msgT = 1.2f; return }
        boardTank(me, t, seat)
        msg = "ВЫ В ТАНКЕ: " + seatNames[seat]; msgT = 1.6f
    }

    /** Экипаж — бойцы своей команды с номером отряда танка (1 у белых, 2 у красных). */
    private fun isCrew(s: Soldier): Boolean = s.squad == (if (s.team == 0) 1 else 2) && s.slot < 2

    private fun resetTank(t: Tank) {
        t.x = if (t.team == 0) 12f else -12f
        t.z = if (t.team == 0) -BASE_Z + 12f else BASE_Z - 12f
        t.yaw = if (t.team == 0) 0f else PIF
        t.turret = t.yaw; t.gunPitch = 0f; t.speed = 0f; t.thr = 0f; t.steer = 0f
        t.hp = TANK_HP; t.dead = false; t.deadT = 0f; t.reload = 0f; t.mgCd = 0f; t.hitT = 0f
        for (i in t.seats.indices) t.seats[i] = null
    }

    private fun updateTanks(dt: Float) {
        for (t in tanks) {
            if (t.dead) { t.deadT += dt; if (t.deadT > TANK_RESPAWN) resetTank(t); continue }
            if (t.hitT > 0f) t.hitT -= dt
            t.reload -= dt
            t.mgCd -= dt
            tankAI(t, dt)
            t.yaw += t.steer * 0.9f * dt
            val want = if (t.thr >= 0f) t.thr * 7f else t.thr * 3f
            t.speed += (want - t.speed) * min(1f, dt * 2.5f)
            tmpP[0] = t.x + sin(t.yaw) * t.speed * dt
            tmpP[1] = t.z + cos(t.yaw) * t.speed * dt
            world.resolve(tmpP, 2.2f, 0f)
            t.x = tmpP[0]; t.z = tmpP[1]
            for (s in t.seats) if (s != null) { s.x = t.x; s.z = t.z; s.y = 0f }
        }
    }

    /** ИИ экипажа-ботов: водитель едет к цели отряда, наводчик ловит врага, пулемётчик бьёт пехоту. */
    private fun tankAI(t: Tank, dt: Float) {
        val dr = t.seats[0]
        if (dr == null) { t.thr = 0f; t.steer = 0f }
        else if (!dr.isPlayer) {
            val g = goals[if (t.team == 0) 1 else 2]
            val gx = g[0] - t.x; val gz = g[1] - t.z
            val gd = hypot(gx, gz)
            val da = normAng(atan2(gx, gz) - t.yaw)
            t.steer = (da * 1.8f).coerceIn(-1f, 1f)
            t.thr = if (gd < 12f) 0f else if (abs(da) < 0.6f) 0.8f else 0.25f
        }
        val gn = t.seats[0]
        if (gn != null && !gn.isPlayer && pickTankTarget(t, 160f, false)) aimTank(t, gn, dt)
        val ps = t.seats[1]
        if (ps != null && !ps.isPlayer && t.mgCd <= 0f && pickTankTarget(t, 60f, true)) {
            val oy = 1.6f
            var dx = aimP[0] - t.x; var dy = aimP[1] - oy; var dz = aimP[2] - t.z
            val l = max(sqrt(dx * dx + dy * dy + dz * dz), 0.01f)
            tankMG(t, ps, t.x, oy, t.z, dx / l, dy / l, dz / l)
        }
    }

    /** Ближайшая видимая цель танка (солдат и, если не soldiersOnly, чужой танк). Точка в aimP. */
    private fun pickTankTarget(t: Tank, maxD: Float, soldiersOnly: Boolean): Boolean {
        var best = maxD
        var found = false
        for (s in soldiers) {
            if (s.dead || s.team == t.team || s.tank != null) continue
            val d = hypot(s.x - t.x, s.z - t.z)
            if (d >= best) continue
            val ty = s.y + 1.2f
            if (!losClear(t.x, 1.9f, t.z, s.x, ty, s.z)) continue
            best = d; found = true
            aimP[0] = s.x; aimP[1] = ty; aimP[2] = s.z
        }
        if (!soldiersOnly) for (k in tanks) {
            if (k.dead || k.team == t.team || k === t) continue
            val d = hypot(k.x - t.x, k.z - t.z)
            if (d >= best) continue
            if (!losClear(t.x, 1.9f, t.z, k.x, 1.2f, k.z)) continue
            best = d; found = true
            aimP[0] = k.x; aimP[1] = 1.2f; aimP[2] = k.z
        }
        return found
    }

    /** Башня поворачивается к цели, как только наведена, стреляет. */
    private fun aimTank(t: Tank, gn: Soldier, dt: Float) {
        val dx = aimP[0] - t.x; val dz = aimP[2] - t.z
        val dist = max(hypot(dx, dz), 1f)
        val want = atan2(dx, dz)
        t.turret += normAng(want - t.turret).coerceIn(-1.1f * dt, 1.1f * dt)
        val wantP = atan2(aimP[1] - 1.9f, dist)
        t.gunPitch += (wantP - t.gunPitch).coerceIn(-0.6f * dt, 0.6f * dt)
        if (abs(normAng(want - t.turret)) < 0.035f && t.reload <= 0f && dist < 160f) tankShell(t, gn, t.turret, t.gunPitch)
    }

    /** Снаряд: мгновенный луч до первой преграды, взрыв в точке попадания. Перезарядка 4.5 с с заряжающим, 9 с без него. */
    private fun tankShell(t: Tank, shooter: Soldier, yw: Float, pt: Float) {
        t.reload = 4.5f
        val cp = cos(pt)
        val dx = sin(yw) * cp; val dy = sin(pt); val dz = cos(yw) * cp
        val ox = t.x + dx * 2.4f; val oy = 1.9f + dy * 2.4f; val oz = t.z + dz * 2.4f
        var bestT = world.ray(ox, oy, oz, dx, dy, dz, MAX_RANGE)
        for (s in soldiers) {
            if (s.dead || s.team == t.team || s.tank != null) continue
            val tt = raySoldier(s, ox, oy, oz, dx, dy, dz, bestT, hitOut)
            if (tt >= 0f && tt < bestT) bestT = tt
        }
        for (k in tanks) {
            if (k.dead || k.team == t.team) continue
            val cx = k.x - ox; val cy = 1.2f - oy; val cz = k.z - oz
            val tc = cx * dx + cy * dy + cz * dz
            if (tc < 0f || tc > bestT) continue
            val perp = cx * cx + cy * cy + cz * cz - tc * tc
            if (perp < 4f) bestT = tc
        }
        explode(ox + dx * bestT, oy + dy * bestT, oz + dz * bestT, shooter, 4.5f, 160f, t.team)
        bullets.add(Bullet(ox, oy, oz, dx, dy, dz, bestT, BSPEED[0], shooter, 0f, null, 0, false, MAX_RANGE))
        sfxAt(SND_SHOT, t.x, t.z, 1f)
    }

    /** Очередь пулемёта танка: попадание считает fireRay. */
    private fun tankMG(t: Tank, shooter: Soldier, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float) {
        t.mgCd = 0.12f
        fireRay(shooter, ox, oy, oz, dx, dy, dz, 12f, BSPEED[0], false, MAX_RANGE)
        sfxAt(SND_SHOT, t.x, t.z, 0.5f)
    }

    /** Управление игроком в танке: водитель — стик, наводчик — обзор, пулемётчик — огонь по обзору. */
    private fun tankPlayerUpdate(dt: Float) {
        val t = me.tank ?: return
        Input.takeLook(lookBuf)
        val k = 0.0042f * sensK
        yaw -= lookBuf[0] * k
        pitch = (pitch - lookBuf[1] * k).coerceIn(-0.35f, 0.6f)
        me.x = t.x; me.z = t.z; me.y = 0f
        val seat = me.seat
        if (seat == 0) { t.thr = Input.moveY; t.steer = -Input.moveX; t.turret = yaw; t.gunPitch = pitch.coerceIn(-0.1f, 0.5f) }
        Input.evJump = false; Input.evReload = false; Input.evAds = false; Input.evCrouch = false
        Input.evHeal = false; Input.evGrenade = false; Input.evSwap = false
        Input.evScout = false; Input.evKami = false; Input.evDetonate = false
        if (seat == 0 && Input.fire && t.reload <= 0f) tankShell(t, me, yaw, pitch.coerceIn(-0.1f, 0.5f))
        if (seat == 1 && Input.fire && t.mgCd <= 0f) {
            val cp = cos(pitch)
            tankMG(t, me, t.x, 1.6f, t.z, sin(yaw) * cp, sin(pitch), cos(yaw) * cp)
        }
    }

    private fun hitTank(k: Tank, dmg: Float, who: Soldier) {
        if (k.dead) return
        k.hp -= dmg
        k.hitT = 0.15f
        for (i in 0 until 8) addPart(k.x, 1.4f, k.z, rr(-3f, 3f), rr(1f, 4f), rr(-3f, 3f), rr(0.3f, 0.6f), 0.06f, 3)
        sfxAt(SND_HIT, k.x, k.z, 0.7f)
        if (k.hp <= 0f) killTank(k, who)
    }

    private fun killTank(k: Tank, who: Soldier) {
        k.dead = true; k.deadT = 0f; k.hp = 0f; k.speed = 0f; k.thr = 0f; k.steer = 0f
        if (k.team != me.team && who === me) { kills++; msg = "ТАНК ПОДБИТ"; msgT = 1.6f }
        else if (k.team == me.team) { msg = "НАШ ТАНК ПОДБИТ"; msgT = 1.6f }
        explode(k.x, 1.2f, k.z, who, 6f, 150f, k.team)
        for (i in k.seats.indices) {
            val s = k.seats[i] ?: continue
            leaveTank(s)
            hit(s, who, 90f, 1, s.x, 1f, s.z, 0f, 0f, 1f)
        }
    }

    private val tkM = FloatArray(16)
    private val tkA = FloatArray(16)
    private val tkB = FloatArray(16)
    private val tkBase = FloatArray(16)
    private val tkTur = FloatArray(16)
    private val tkBar = FloatArray(16)

    /** Матрица детали: parent * T(t) * Ry(ry) * Rx(rx) -> out. */
    private fun tkPart(parent: FloatArray, tx: Float, ty: Float, tz: Float, ry: Float, rx: Float, out: FloatArray) {
        Mat.translate(tkA, tx, ty, tz)
        Mat.rotY(tkB, ry)
        Mat.mul(tkA, tkB, tkA)
        Mat.rotX(tkB, rx)
        Mat.mul(tkA, tkB, tkA)
        Mat.mul(parent, tkA, out)
    }

    private fun drawTank(t: Tank) {
        val wreck = t.dead
        val hull = if (wreck) 0x2A2A26 else if (t.team == 0) 0x4A5A32 else 0x6B3A2C
        val track = 0x23231F
        Mat.translate(tkA, t.x, if (wreck) 0.15f else 0f, t.z)
        Mat.rotY(tkB, t.yaw)
        Mat.mul(tkA, tkB, tkBase)
        tkPart(tkBase, 0f, 0.75f, 0f, 0f, 0f, tkM); Gfx.cube(tkM, 2.5f, 0.9f, 4.4f, hull)
        tkPart(tkBase, -1.45f, 0.45f, 0f, 0f, 0f, tkM); Gfx.cube(tkM, 0.5f, 0.9f, 4.7f, track)
        tkPart(tkBase, 1.45f, 0.45f, 0f, 0f, 0f, tkM); Gfx.cube(tkM, 0.5f, 0.9f, 4.7f, track)
        if (wreck) return
        tkPart(tkBase, 0f, 1.45f, 0f, t.turret - t.yaw, 0f, tkTur); Gfx.cube(tkTur, 1.7f, 0.55f, 1.9f, hull)
        tkPart(tkTur, 0f, 0.35f, 0f, 0f, 0f, tkM); Gfx.cube(tkM, 0.6f, 0.05f, 0.6f, if (t.team == 0) 0xFFFFFF else 0xC62828)
        tkPart(tkTur, 0f, 0.2f, 0.9f, 0f, -t.gunPitch, tkBar)
        tkPart(tkBar, 0f, 0f, 1.2f, 0f, 0f, tkM); Gfx.cube(tkM, 0.22f, 0.22f, 2.6f, 0x1E1E1A)
    }

    /** Удар по дрону: искры, при нулевой прочности — гибель. */
    private fun hitDrone(d: Drone, dmg: Float) {
        d.hp -= dmg
        for (i in 0 until 6) addPart(d.x, d.y, d.z, rr(-2f, 2f), rr(0f, 3f), rr(-2f, 2f), rr(0.2f, 0.4f), 0.05f, 3)
        sfxAt(SND_HIT, d.x, d.z, 0.4f)
        if (d.hp <= 0f && d in drones) killDrone(d)
    }

    private fun killDrone(d: Drone) {
        drones.remove(d)
        if (pilot === d) pilot = null
        if (d.kind == 1) explode(d.x, d.y, d.z, d.owner ?: me, 5f, 120f, d.team)
        else for (i in 0 until 14) addPart(d.x, d.y, d.z, rr(-2f, 2f), rr(0f, 3f), rr(-2f, 2f), rr(0.5f, 1f), rr(0.08f, 0.14f), 0)
        val mine = d.team == 0
        msg = if (d.kind == 0) (if (mine) "НАШ РАЗВЕДДРОН СБИТ" else "ВРАЖЕСКИЙ РАЗВЕДДРОН СБИТ")
              else (if (mine) "НАШЕ КАМИКАДЗЕ ПОДОРВАНО" else "ВРАЖЕСКОЕ КАМИКАДЗЕ ПОДОРВАНО")
        msgT = 1.6f
    }

    /** Дрон другой стороны, который видит солдат (без препятствий, до 90 м). */
    private fun visibleDrone(s: Soldier): Drone? {
        if (s.dead) return null
        var best: Drone? = null
        var bd = 90f
        for (d in drones) {
            if (d.team == s.team) continue
            val dd = hypot(d.x - s.x, d.z - s.z)
            if (dd > bd) continue
            val vx = d.x - s.x; val vy = d.y - 1.5f; val vz = d.z - s.z
            val l = sqrt(vx * vx + vy * vy + vz * vz)
            if (l < 1f) continue
            val w = world.ray(s.x, 1.5f, s.z, vx / l, vy / l, vz / l, l)
            if (w >= l - 0.5f) { best = d; bd = dd }
        }
        return best
    }

    /** Бот стреляет по дрону очередью по наводке: попадание считает fireRay. */
    private fun shootDrone(s: Soldier, d: Drone, dt: Float) {
        val wantYaw = atan2(d.x - s.x, d.z - s.z)
        turn(s, wantYaw, 5f * dt)
        s.shootT -= dt
        if (s.ammo <= 0) { startBotReload(s); return }
        if (s.reloadT > 0f || s.shootT > 0f) return
        if (abs(normAng(wantYaw - s.yaw)) > 0.25f) return
        val ox = s.x + sin(s.yaw) * 0.5f
        val oy = 1.5f
        val oz = s.z + cos(s.yaw) * 0.5f
        var dx = d.x - ox; var dy = d.y - oy; var dz = d.z - oz
        var l = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l; dy /= l; dz /= l
        val ang = 0.035f + l * 0.0006f
        dx += rr(-ang, ang); dy += rr(-ang, ang); dz += rr(-ang, ang)
        l = sqrt(dx * dx + dy * dy + dz * dz)
        dx /= l; dy /= l; dz /= l
        s.ammo--
        s.shootT = 0.3f + rf() * 0.2f
        s.flash = 0.05f
        fireRay(s, ox, oy, oz, dx, dy, dz, 14f, BSPEED[0], false, MAX_RANGE)
        sfxAt(SND_SHOT, s.x, s.z, 0.5f)
    }

    private fun drawDrones() {
        for (d in drones) {
            if (d === pilot) continue
            val body = if (d.team == 1) (if (d.kind == 1) 0x8E1B1B else 0xEF5350)
                       else (if (d.kind == 1) 0x33691E else 0x4FC3F7)
            Mat.translate(m1, d.x, d.y, d.z)
            Gfx.cube(m1, 0.22f, 0.1f, 0.22f, body)
            Mat.translate(m1, d.x, d.y + 0.1f, d.z)
            Gfx.cube(m1, 0.7f, 0.02f, 0.05f, 0x263238)
            Mat.translate(m1, d.x, d.y + 0.1f, d.z)
            Gfx.cube(m1, 0.05f, 0.02f, 0.7f, 0x263238)
            if (d.kind == 1 && (time * 8f).toInt() % 2 == 0) {
                Mat.translate(m1, d.x, d.y - 0.12f, d.z)
                Gfx.cube(m1, 0.05f, 0.05f, 0.05f, 0xFF1744)
            }
        }
    }

    private val patX = FloatArray(140)
    private val patZ = FloatArray(140)
    private val patS = FloatArray(140)
    private val patC = IntArray(140)
    private val patColors = if (world.summer) intArrayOf(0x7E9440, 0x8AA04A, 0x9A8650, 0x6E8238)
                            else intArrayOf(0x4E5B2E, 0x5A6633, 0x6B5A3A, 0x3F4A2A)

    /** Пятна грунта (трава, земля): статичные, генерятся один раз. */
    private fun drawPatches(ex: Float, ez: Float) {
        for (i in 0 until patX.size) {
            val dx = patX[i] - ex; val dz = patZ[i] - ez
            if (dx * dx + dz * dz > 6400f) continue
            Mat.translate(m1, patX[i], 0.01f, patZ[i])
            Gfx.cube(m1, patS[i], 0.01f, patS[i] * 0.8f, patC[i])
        }
    }

    init {
        val pr = Random(4242)
        for (i in 0 until patX.size) {
            patX[i] = pr.nextFloat() * 200f - 100f
            patZ[i] = pr.nextFloat() * 200f - 100f
            patS[i] = 1.5f + pr.nextFloat() * 3f
            patC[i] = patColors[pr.nextInt(patColors.size)]
        }
    }

    init {
        reset()
    }
}
