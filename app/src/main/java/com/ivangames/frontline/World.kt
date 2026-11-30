package com.ivangames.frontline

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

class Box(val x0: Float, val z0: Float, val x1: Float, val z1: Float, val h: Float)
class Circ(val x: Float, val z: Float, val r: Float, val h: Float)

class World(seed: Int, val summer: Boolean = false) {
    companion object {
        const val HALF = 190f
        const val STEP = 0.35f
    }

    val boxes = ArrayList<Box>()
    val circs = ArrayList<Circ>()
    private val rnd = Random(seed)
    private val mb = MeshBuilder(Random(seed + 1))
    val spots = ArrayList<FloatArray>()
    lateinit var mesh: Mesh

    init { build() }

    private fun rr(a: Float, b: Float): Float = a + rnd.nextFloat() * (b - a)

    private fun addBox(x0: Float, z0: Float, x1: Float, z1: Float, h: Float, col: Int, jit: Float = 0.07f) {
        boxes.add(Box(x0, z0, x1, z1, h))
        mb.box(x0, 0f, z0, x1, h, z1, col, jit)
    }

    private fun wallH(xa: Float, xb: Float, zc: Float, t: Float, h: Float, gapC: Float, gapW: Float, col: Int) {
        if (gapW <= 0f) { addBox(xa, zc - t / 2f, xb, zc + t / 2f, h, col); return }
        val g0 = gapC - gapW / 2f
        val g1 = gapC + gapW / 2f
        if (g0 > xa + 0.1f) addBox(xa, zc - t / 2f, g0, zc + t / 2f, h, col)
        if (g1 < xb - 0.1f) addBox(g1, zc - t / 2f, xb, zc + t / 2f, h, col)
    }

    private fun wallV(za: Float, zb: Float, xc: Float, t: Float, h: Float, gapC: Float, gapW: Float, col: Int) {
        if (gapW <= 0f) { addBox(xc - t / 2f, za, xc + t / 2f, zb, h, col); return }
        val g0 = gapC - gapW / 2f
        val g1 = gapC + gapW / 2f
        if (g0 > za + 0.1f) addBox(xc - t / 2f, za, xc + t / 2f, g0, h, col)
        if (g1 < zb - 0.1f) addBox(xc - t / 2f, g1, xc + t / 2f, zb, h, col)
    }

    /** Препятствие на высоте y: коробка блокирует только если её верх выше точки (дрон летит над низкими стенами). */
    fun blocksAt(x: Float, y: Float, z: Float, m: Float): Boolean {
        for (b in boxes) if (y - m < b.h && x > b.x0 - m && x < b.x1 + m && z > b.z0 - m && z < b.z1 + m) return true
        return false
    }

    fun inAnyBox(x: Float, z: Float, m: Float): Boolean {
        for (b in boxes) if (x > b.x0 - m && x < b.x1 + m && z > b.z0 - m && z < b.z1 + m) return true
        return false
    }

    /** Летняя карта: трава пучками, тонкими ворсинками. */
    private fun buildGrass() {
        val cols = intArrayOf(0x5C7A2E, 0x6F8C37, 0x4E6B26, 0x7E9A41)
        for (i in 0 until 1400) {
            val x = rr(-HALF + 3f, HALF - 3f); val z = rr(-HALF + 3f, HALF - 3f)
            if (abs(x) < 5.5f || inAnyBox(x, z, 0.4f)) continue
            val c = cols[rnd.nextInt(cols.size)]
            val h = rr(0.35f, 0.7f)
            mb.box(x - 0.05f, 0f, z - 0.05f, x + 0.05f, h, z + 0.05f, c, 0.1f)
            mb.box(x + 0.12f, 0f, z - 0.02f, x + 0.16f, h * 0.7f, z + 0.02f, c, 0.1f)
        }
    }

    /** Летняя карта: облака — кластеры белых плит высоко над полем. */
    private fun buildClouds() {
        for (i in 0 until 16) {
            val cx = rr(-170f, 170f); val cz = rr(-170f, 170f); val cy = rr(42f, 56f)
            for (k in 0 until 5) {
                val x = cx + rr(-9f, 9f); val z = cz + rr(-6f, 6f)
                mb.box(x - 4f, cy, z - 3f, x + 4f, cy + 2.2f, z + 3f, 0xF4F6F7, 0.02f)
            }
        }
    }

    /** Высота самого высокого препятствия в точке (для прыжка через низкие стены). */
    fun topAt(x: Float, z: Float): Float {
        var h = 0f
        for (b in boxes) if (x >= b.x0 - 0.2f && x <= b.x1 + 0.2f && z >= b.z0 - 0.2f && z <= b.z1 + 0.2f && b.h > h) h = b.h
        return h
    }

    /** Летняя карта: окопы — пары низких стенок с проходами между отрезками. */
    private fun buildTrenches() {
        for (zc in floatArrayOf(-118f, -74f, -30f, 30f, 74f, 118f)) {
            var x = -150f
            while (x < 150f) {
                val cx = x + 8f
                if (abs(cx) > 6f && !inAnyBox(cx, zc, 3f)) {
                    addBox(x, zc - 1.7f, x + 16f, zc - 1.3f, 1.1f, 0x6B5A3A, 0.05f)
                    addBox(x, zc + 1.3f, x + 16f, zc + 1.7f, 1.1f, 0x6B5A3A, 0.05f)
                }
                x += 20f
            }
        }
    }

    /** Летняя карта: блиндажи — четыре стены 2.2 м, вход в одной из них. Без крыши. */
    private fun buildBunkers() {
        var n = 0
        var tries = 0
        while (n < 9 && tries < 900) {
            tries++
            val cx = rr(-HALF + 30f, HALF - 30f)
            val cz = rr(-HALF * 0.65f, HALF * 0.65f)
            if (abs(cx) < 12f || inAnyBox(cx, cz, 9f)) continue
            val half = 2.4f; val t = 0.5f; val h = 2.2f; val g = 0.8f
            val door = rnd.nextInt(4)
            for (side in 0 until 4) {
                if (side == door) {
                    bunkerWall(side, cx, cz, half, t, h, -half, -g)
                    bunkerWall(side, cx, cz, half, t, h, g, half)
                } else bunkerWall(side, cx, cz, half, t, h, -half, half)
            }
            addBox(cx - 1.4f, cz - half + 0.6f, cx + 1.4f, cz - half + 1.2f, 0.5f, 0x5B4B33, 0.03f)
            n++
        }
    }

    private fun bunkerWall(side: Int, cx: Float, cz: Float, half: Float, t: Float, h: Float, a: Float, b: Float) {
        if (side < 2) {
            val z = if (side == 0) cz - half else cz + half
            addBox(cx + a, z - t / 2f, cx + b, z + t / 2f, h, 0x7D7A6A, 0.03f)
        } else {
            val x = if (side == 2) cx - half else cx + half
            addBox(x - t / 2f, cz + a, x + t / 2f, cz + b, h, 0x7D7A6A, 0.03f)
        }
    }

    private fun build() {
        // земля и дороги
        val G = HALF + 18f
        mb.box(-G, -0.4f, -G, G, 0f, G, if (summer) 0x6F7F3C else 0x3E4B30, 0f)
        for (i in 0 until 260) {
            val cx = rr(-HALF, HALF); val cz = rr(-HALF, HALF)
            val w = rr(5f, 16f); val d = rr(5f, 16f)
            val c = if (summer) when (rnd.nextInt(3)) { 0 -> 0x7A8A45; 1 -> 0x6C7E3C; else -> 0x8A8A4A }
                    else when (rnd.nextInt(3)) { 0 -> 0x465436; 1 -> 0x38442B; else -> 0x4D4A36 }
            mb.box(cx - w / 2f, 0f, cz - d / 2f, cx + w / 2f, 0.006f, cz + d / 2f, c, 0.05f)
        }
        val roadCol = if (summer) 0x8C7A55 else 0x4B4B49
        mb.box(-4f, 0f, -G, 4f, 0.012f, G, roadCol, 0.03f)
        mb.box(-G, 0f, -3f, G, 0.012f, 3f, roadCol, 0.03f)
        var zz = -G + 4f
        while (zz < G - 4f) {
            if (abs(zz) > 4f) mb.box(-0.12f, 0.012f, zz, 0.12f, 0.02f, zz + 2f, 0x8D8B7A, 0f)
            zz += 6f
        }
        // граница карты
        val e = HALF + 1.5f
        addBox(-e - 2f, -e - 2f, e + 2f, -e + 0.5f, 3.5f, 0x5C5C58)
        addBox(-e - 2f, e - 0.5f, e + 2f, e + 2f, 3.5f, 0x5C5C58)
        addBox(-e - 2f, -e - 2f, -e + 0.5f, e + 2f, 3.5f, 0x5C5C58)
        addBox(e - 0.5f, -e - 2f, e + 2f, e + 2f, 3.5f, 0x5C5C58)

        // здания
        val rects = ArrayList<FloatArray>()
        var tries = 0
        while (rects.size < 26 && tries < 1500) {
            tries++
            val w = rr(8f, 13f); val d = rr(7f, 11f)
            val cx = rr(-HALF + 22f, HALF - 22f); val cz = rr(-HALF * 0.6f, HALF * 0.6f)
            if (abs(cx) < w / 2f + 8f || abs(cz) < d / 2f + 7f) continue
            var ok = true
            for (r in rects) if (abs(cx - r[0]) < (w + r[2]) / 2f + 6f && abs(cz - r[1]) < (d + r[3]) / 2f + 6f) ok = false
            if (!ok) continue
            rects.add(floatArrayOf(cx, cz, w, d))
            val x0 = cx - w / 2f; val x1 = cx + w / 2f; val z0 = cz - d / 2f; val z1 = cz + d / 2f
            val col = when (rnd.nextInt(3)) { 0 -> 0x8C8A80; 1 -> 0x7D7B72; else -> 0x938C7C }
            val t = 0.45f
            val doorSide = rnd.nextInt(4)
            val brokenSide = (doorSide + 1 + rnd.nextInt(3)) % 4
            mb.box(x0, 0f, z0, x1, 0.04f, z1, 0x55524C, 0.03f)
            // сторона 0: z0 (низ), 1: z1, 2: x0, 3: x1
            for (side in 0 until 4) {
                val gapW = if (side == doorSide) 2.4f else 0f
                val hh = if (side == brokenSide) 1.2f else 3.2f
                when (side) {
                    0 -> wallH(x0, x1, z0, t, hh, cx + rr(-2f, 2f), gapW, col)
                    1 -> wallH(x0, x1, z1, t, hh, cx + rr(-2f, 2f), gapW, col)
                    2 -> wallV(z0, z1, x0, t, hh, cz + rr(-2f, 2f), gapW, col)
                    else -> wallV(z0, z1, x1, t, hh, cz + rr(-2f, 2f), gapW, col)
                }
            }
            if (rnd.nextBoolean()) addBox(cx - 1.2f, cz - 0.6f, cx + 0.2f, cz + 0.6f, 1.0f, 0x7A6238, 0.1f)
            if (rnd.nextBoolean()) addBox(cx + 1.5f, cz + 1.0f, cx + 2.5f, cz + 2.0f, 1.0f, 0x7A6238, 0.1f)
            spots.add(floatArrayOf(cx, cz))
        }

        if (summer) { buildTrenches(); buildBunkers() }
        // ящики
        var crates = 0
        tries = 0
        while (crates < 130 && tries < 1000) {
            tries++
            val x = rr(-HALF + 8f, HALF - 8f); val z = rr(-HALF + 8f, HALF - 8f)
            if (abs(x) < 6f || abs(z) < 5f) continue
            if (inAnyBox(x, z, 1.5f)) continue
            val s = rr(0.9f, 1.4f)
            addBox(x - s / 2f, z - s / 2f, x + s / 2f, z + s / 2f, s, 0x7A6238, 0.12f)
            if (rnd.nextInt(3) == 0) addBox(x + s / 2f, z - s / 2f, x + s * 1.5f, z + s / 2f, s * 0.9f, 0x6E5A34, 0.12f)
            crates++
        }
        // мешки с песком у баз и по полю
        val xs = floatArrayOf(-36f, -20f, 20f, 36f, -60f, 60f)
        for (zb in floatArrayOf(-HALF * 0.66f, HALF * 0.66f)) for (x in xs) {
            addBox(x - 2.5f, zb - 0.35f, x + 2.5f, zb + 0.35f, 0.9f, 0x8B7F5E, 0.08f)
        }
        var bags = 0
        tries = 0
        while (bags < 48 && tries < 900) {
            tries++
            val x = rr(-HALF + 10f, HALF - 10f); val z = rr(-HALF * 0.7f, HALF * 0.7f)
            if (abs(x) < 6f || abs(z) < 5f || inAnyBox(x, z, 2f)) continue
            if (rnd.nextBoolean()) addBox(x - 2.2f, z - 0.35f, x + 2.2f, z + 0.35f, 0.9f, 0x8B7F5E, 0.08f)
            else addBox(x - 0.35f, z - 2.2f, x + 0.35f, z + 2.2f, 0.9f, 0x8B7F5E, 0.08f)
            bags++
        }
        // камни
        var rocks = 0
        tries = 0
        while (rocks < 80 && tries < 900) {
            tries++
            val x = rr(-HALF + 4f, HALF - 4f); val z = rr(-HALF + 4f, HALF - 4f)
            if (abs(x) < 6f || abs(z) < 5f || inAnyBox(x, z, 1.5f)) continue
            val w = rr(1.2f, 2.4f); val d = rr(1.2f, 2.4f); val h = rr(0.7f, 1.6f)
            addBox(x - w / 2f, z - d / 2f, x + w / 2f, z + d / 2f, h, 0x6E6E68, 0.1f)
            rocks++
        }
        // деревья
        var trees = 0
        tries = 0
        while (trees < 420 && tries < 3000) {
            tries++
            val x = rr(-HALF + 3f, HALF - 3f); val z = rr(-HALF + 3f, HALF - 3f)
            if (abs(x) < 6.5f || abs(z) < 5.5f) continue
            if (abs(z) > HALF * 0.6f && abs(x) < 45f && rnd.nextInt(3) != 0) continue
            if (inAnyBox(x, z, 1.2f)) continue
            circs.add(Circ(x, z, 0.3f, 4f))
            mb.box(x - 0.18f, 0f, z - 0.18f, x + 0.18f, 2.2f, z + 0.18f, 0x5A4630, 0.1f)
            val gc = if (summer) when (rnd.nextInt(3)) { 0 -> 0x3F6B2E; 1 -> 0x3A6330; else -> 0x46743A }
                     else when (rnd.nextInt(3)) { 0 -> 0x2E4A2A; 1 -> 0x2A4226; else -> 0x35502C }
            val sc = rr(0.85f, 1.25f)
            mb.cone(x, z, 1.4f, 1.8f * sc, 2.4f * sc, 7, gc)
            mb.cone(x, z, 2.6f * sc, 1.45f * sc, 2.1f * sc, 7, gc)
            mb.cone(x, z, 3.7f * sc, 1.0f * sc, 1.8f * sc, 7, gc)
            trees++
        }
        if (summer) { buildGrass(); buildClouds() }
        mesh = Mesh(mb.toArray())
    }

    /** Выталкивает круг (p[0],p[1]) радиусом r из препятствий. feetY — высота ног. */
    fun resolve(p: FloatArray, r: Float, feetY: Float) {
        var x = p[0]
        var z = p[1]
        for (pass in 0 until 2) {
            for (b in boxes) {
                if (b.h <= feetY + STEP) continue
                if (x < b.x0 - r || x > b.x1 + r || z < b.z0 - r || z > b.z1 + r) continue
                val cx = min(max(x, b.x0), b.x1)
                val cz = min(max(z, b.z0), b.z1)
                val dx = x - cx
                val dz = z - cz
                val d2 = dx * dx + dz * dz
                if (d2 < r * r) {
                    if (d2 > 1e-6f) {
                        val d = sqrt(d2)
                        val k = (r - d) / d
                        x += dx * k; z += dz * k
                    } else {
                        val l = x - b.x0; val rt = b.x1 - x; val t = z - b.z0; val bt = b.z1 - z
                        val m = min(min(l, rt), min(t, bt))
                        if (m == l) x = b.x0 - r else if (m == rt) x = b.x1 + r else if (m == t) z = b.z0 - r else z = b.z1 + r
                    }
                }
            }
            for (c in circs) {
                val dx = x - c.x
                val dz = z - c.z
                val rr = r + c.r
                if (dx > rr || dx < -rr || dz > rr || dz < -rr) continue
                val d2 = dx * dx + dz * dz
                if (d2 < rr * rr && d2 > 1e-8f) {
                    val d = sqrt(d2)
                    val k = (rr - d) / d
                    x += dx * k; z += dz * k
                }
            }
        }
        val lim = HALF - 0.6f
        p[0] = min(max(x, -lim), lim)
        p[1] = min(max(z, -lim), lim)
    }

    /** Высота опоры под точкой (ящики, на которые можно встать). */
    fun groundAt(x: Float, z: Float, feetY: Float): Float {
        var g = 0f
        for (b in boxes) {
            if (b.h <= feetY + STEP && b.h > g && x > b.x0 - 0.15f && x < b.x1 + 0.15f && z > b.z0 - 0.15f && z < b.z1 + 0.15f) g = b.h
        }
        return g
    }

    /** Расстояние до ближайшего препятствия (или земли) вдоль луча, не больше maxT. */
    fun ray(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxT: Float): Float {
        var best = maxT
        if (dy < -1e-5f) {
            val t = -oy / dy
            if (t > 0f && t < best) best = t
        }
        for (b in boxes) {
            val t = boxT(ox, oy, oz, dx, dy, dz, b.x0, 0f, b.z0, b.x1, b.h, b.z1, best)
            if (t in 0f..best) best = t
        }
        for (c in circs) {
            val a = dx * dx + dz * dz
            if (a < 1e-8f) continue
            val px = ox - c.x
            val pz = oz - c.z
            val bq = px * dx + pz * dz
            val cc = px * px + pz * pz - c.r * c.r
            val disc = bq * bq - a * cc
            if (disc < 0f) continue
            val t = (-bq - sqrt(disc)) / a
            if (t > 0f && t < best) {
                val y = oy + dy * t
                if (y in 0f..c.h) best = t
            }
        }
        return best
    }
}
