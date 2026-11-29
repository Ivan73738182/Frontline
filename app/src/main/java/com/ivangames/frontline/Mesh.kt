package com.ivangames.frontline

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Вершина: pos(3) normal(3) color(3) */
class MeshBuilder(private val rnd: Random = Random(1)) {
    private var a = FloatArray(8192)
    private var n = 0

    private fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
        if (n + 9 > a.size) a = a.copyOf(max(a.size * 2, n + 9))
        a[n++] = x; a[n++] = y; a[n++] = z
        a[n++] = nx; a[n++] = ny; a[n++] = nz
        a[n++] = r; a[n++] = g; a[n++] = b
    }

    private fun quad(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
                     x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float,
                     nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
        v(x0, y0, z0, nx, ny, nz, r, g, b); v(x1, y1, z1, nx, ny, nz, r, g, b); v(x2, y2, z2, nx, ny, nz, r, g, b)
        v(x0, y0, z0, nx, ny, nz, r, g, b); v(x2, y2, z2, nx, ny, nz, r, g, b); v(x3, y3, z3, nx, ny, nz, r, g, b)
    }

    fun box(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, col: Int, jit: Float = 0.06f) {
        val f = 1f + (rnd.nextFloat() - 0.5f) * jit * 2f
        val r = ((col shr 16) and 255) / 255f * f
        val g = ((col shr 8) and 255) / 255f * f
        val b = (col and 255) / 255f * f
        quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1f, 0f, 0f, r, g, b)
        quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1f, 0f, 0f, r, g, b)
        quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0f, 1f, 0f, r, g, b)
        quad(x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0f, -1f, 0f, r, g, b)
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b)
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b)
    }

    fun cone(cx: Float, cz: Float, y0: Float, rad: Float, h: Float, sides: Int, col: Int, jit: Float = 0.1f) {
        val f = 1f + (rnd.nextFloat() - 0.5f) * jit * 2f
        val r = ((col shr 16) and 255) / 255f * f
        val g = ((col shr 8) and 255) / 255f * f
        val b = (col and 255) / 255f * f
        for (i in 0 until sides) {
            val a0 = 2f * PIF * i / sides
            val a1 = 2f * PIF * (i + 1) / sides
            val am = (a0 + a1) * 0.5f
            var nx = h * cos(am); var ny = rad; var nz = h * sin(am)
            val l = sqrt(nx * nx + ny * ny + nz * nz)
            nx /= l; ny /= l; nz /= l
            v(cx + rad * cos(a0), y0, cz + rad * sin(a0), nx, ny, nz, r, g, b)
            v(cx + rad * cos(a1), y0, cz + rad * sin(a1), nx, ny, nz, r, g, b)
            v(cx, y0 + h, cz, nx, ny, nz, r, g, b)
        }
    }

    fun toArray(): FloatArray = a.copyOf(n)
}

class Mesh(val data: FloatArray) {
    var vbo = 0
    val count = data.size / 9

    fun upload() {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        vbo = ids[0]
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data)
        fb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, fb, GLES20.GL_STATIC_DRAW)
    }
}
