package com.ivangames.frontline

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Матрицы 4x4, column-major (как в OpenGL). */
object Mat {
    private val tmp = FloatArray(16)

    fun identity(m: FloatArray) {
        java.util.Arrays.fill(m, 0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
    }

    fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
        identity(m)
        m[12] = x; m[13] = y; m[14] = z
    }

    fun rotY(m: FloatArray, a: Float) {
        identity(m)
        val c = cos(a); val s = sin(a)
        m[0] = c; m[8] = s; m[2] = -s; m[10] = c
    }

    fun rotX(m: FloatArray, a: Float) {
        identity(m)
        val c = cos(a); val s = sin(a)
        m[5] = c; m[9] = -s; m[6] = s; m[10] = c
    }

    /** out = a * b (out может совпадать с a или b) */
    fun mul(a: FloatArray, b: FloatArray, out: FloatArray) {
        for (c in 0..3) for (r in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + r] * b[c * 4 + k]
            tmp[c * 4 + r] = s
        }
        System.arraycopy(tmp, 0, out, 0, 16)
    }

    fun perspective(m: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        java.util.Arrays.fill(m, 0f)
        val f = 1f / tan(fovDeg * 0.5f * PIF / 180f)
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = 2f * far * near / (near - far)
    }

    fun lookAt(m: FloatArray, ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float) {
        var fx = cx - ex; var fy = cy - ey; var fz = cz - ez
        val fl = sqrt(fx * fx + fy * fy + fz * fz)
        fx /= fl; fy /= fl; fz /= fl
        // s = f x up(0,1,0)
        var sx = -fz; var sy = 0f; var sz = fx
        val sl = sqrt(sx * sx + sz * sz)
        sx /= sl; sz /= sl
        // u = s x f
        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx
        identity(m)
        m[0] = sx; m[4] = sy; m[8] = sz
        m[1] = ux; m[5] = uy; m[9] = uz
        m[2] = -fx; m[6] = -fy; m[10] = -fz
        m[12] = -(sx * ex + sy * ey + sz * ez)
        m[13] = -(ux * ex + uy * ey + uz * ez)
        m[14] = fx * ex + fy * ey + fz * ez
    }
}
