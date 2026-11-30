package com.ivangames.frontline

import android.opengl.GLES20

object Gfx {
    var FOG_R = 0.58f
    var FOG_G = 0.63f
    var FOG_B = 0.66f
    /** Летнее небо светлее и голубее. Вызывать до старта рендера. */
    fun sky(summer: Boolean) { if (summer) { FOG_R = 0.5f; FOG_G = 0.72f; FOG_B = 0.95f } }

    private var prog = 0
    private var aPos = 0
    private var aNrm = 0
    private var aCol = 0
    private var uVP = 0
    private var uM = 0
    private var uScale = 0
    private var uTint = 0
    private var uCam = 0
    private var uFog = 0
    private var uFogCol = 0
    private lateinit var cubeMesh: Mesh
    private lateinit var ballMesh: Mesh
    private lateinit var cylMesh: Mesh

    private const val VS = """
uniform mat4 uVP;
uniform mat4 uM;
uniform vec3 uScale;
uniform vec3 uTint;
uniform vec3 uCam;
uniform vec2 uFog;
attribute vec3 aPos;
attribute vec3 aNrm;
attribute vec3 aCol;
varying vec3 vCol;
varying vec3 vRel;
void main() {
  vec4 wp = uM * vec4(aPos * uScale, 1.0);
  gl_Position = uVP * wp;
  vec3 n = normalize((uM * vec4(aNrm, 0.0)).xyz);
  float l = max(dot(n, normalize(vec3(0.35, 0.85, 0.4))), 0.0);
  vCol = aCol * uTint * (0.42 + 0.62 * l);
  vRel = wp.xyz - uCam;
}
"""
    private const val FS = """
precision mediump float;
uniform vec3 uFogCol;
uniform vec2 uFog;
varying vec3 vCol;
varying vec3 vRel;
void main() {
  float f = clamp((length(vRel) - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
  gl_FragColor = vec4(mix(vCol, uFogCol, f), 1.0);
}
"""

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("Shader: " + GLES20.glGetShaderInfoLog(s))
        return s
    }

    fun init() {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VS)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FS)
        prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        aPos = GLES20.glGetAttribLocation(prog, "aPos")
        aNrm = GLES20.glGetAttribLocation(prog, "aNrm")
        aCol = GLES20.glGetAttribLocation(prog, "aCol")
        uVP = GLES20.glGetUniformLocation(prog, "uVP")
        uM = GLES20.glGetUniformLocation(prog, "uM")
        uScale = GLES20.glGetUniformLocation(prog, "uScale")
        uTint = GLES20.glGetUniformLocation(prog, "uTint")
        uCam = GLES20.glGetUniformLocation(prog, "uCam")
        uFog = GLES20.glGetUniformLocation(prog, "uFog")
        uFogCol = GLES20.glGetUniformLocation(prog, "uFogCol")
        val mb = MeshBuilder()
        mb.box(-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0xFFFFFF, 0f)
        cubeMesh = Mesh(mb.toArray())
        cubeMesh.upload()
        val sb = MeshBuilder(); sb.sphere()
        ballMesh = Mesh(sb.toArray()); ballMesh.upload()
        val cb = MeshBuilder(); cb.cylZ()
        cylMesh = Mesh(cb.toArray()); cylMesh.upload()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glClearColor(FOG_R, FOG_G, FOG_B, 1f)
    }

    fun begin(vp: FloatArray, cx: Float, cy: Float, cz: Float, fogA: Float, fogB: Float) {
        GLES20.glUseProgram(prog)
        GLES20.glUniformMatrix4fv(uVP, 1, false, vp, 0)
        GLES20.glUniform3f(uCam, cx, cy, cz)
        GLES20.glUniform2f(uFog, fogA, fogB)
        GLES20.glUniform3f(uFogCol, FOG_R, FOG_G, FOG_B)
    }

    fun draw(mesh: Mesh, mdl: FloatArray, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vbo)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glEnableVertexAttribArray(aNrm)
        GLES20.glEnableVertexAttribArray(aCol)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, 0)
        GLES20.glVertexAttribPointer(aNrm, 3, GLES20.GL_FLOAT, false, 36, 12)
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 36, 24)
        GLES20.glUniformMatrix4fv(uM, 1, false, mdl, 0)
        GLES20.glUniform3f(uScale, sx, sy, sz)
        GLES20.glUniform3f(uTint, r, g, b)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count)
    }

    /** Эллипсоид полного размера sx×sy×sz. */
    fun ball(mdl: FloatArray, sx: Float, sy: Float, sz: Float, col: Int, flash: Float = 0f) {
        val r = ((col shr 16) and 255) / 255f + flash
        val g = ((col shr 8) and 255) / 255f + flash
        val b = (col and 255) / 255f + flash
        draw(ballMesh, mdl, sx, sy, sz, r, g, b)
    }

    /** Цилиндр вдоль Z: диаметр sx (= sy), длина sz. */
    fun cyl(mdl: FloatArray, sx: Float, sy: Float, sz: Float, col: Int, flash: Float = 0f) {
        val r = ((col shr 16) and 255) / 255f + flash
        val g = ((col shr 8) and 255) / 255f + flash
        val b = (col and 255) / 255f + flash
        draw(cylMesh, mdl, sx, sy, sz, r, g, b)
    }

    /** Куб единичного размера, цвет 0xRRGGBB, flash — добавка белого. */
    fun cube(mdl: FloatArray, sx: Float, sy: Float, sz: Float, col: Int, flash: Float = 0f) {
        val r = ((col shr 16) and 255) / 255f + flash
        val g = ((col shr 8) and 255) / 255f + flash
        val b = (col and 255) / 255f + flash
        draw(cubeMesh, mdl, sx, sy, sz, r, g, b)
    }
}
