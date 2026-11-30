package com.ivangames.frontline

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import android.widget.FrameLayout
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GameActivity : Activity() {
    private lateinit var gl: GLSurfaceView
    private lateinit var game: Game
    private var lastNs = 0L
    private var netHost: NetHost? = null
    private var netClient: NetClient? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Cfg.load(this)
        Snd.init(this)
        val prefs = getSharedPreferences("frontline", MODE_PRIVATE)
        val sensK = floatArrayOf(0.6f, 1f, 1.5f)[prefs.getInt("sens", 1).coerceIn(0, 2)]
        val map = intent.getIntExtra("map", 0)
        val netMode = intent.getIntExtra("mode", 0)
        // в LAN обе стороны строят одну карту (фиксированный seed); одиночная игра — каждый раз новая раскладка
        val seed = if (netMode != 0) 1001 else System.nanoTime().toInt()
        Gfx.sky(map == 1)
        val world = World(seed, map == 1)
        game = Game(world, sensK) { id, v, r -> Snd.play(id, v, r) }
        // режим: 0 одиночная, 1 хост LAN, 2 клиент LAN
        val mode = intent.getIntExtra("mode", 0)
        try {
            if (mode == 1) {
                val h = NetHost(NET_PORT)
                h.start()
                netHost = h
                game.setupNet(h, null)
                game.netInfo = "ХОСТ " + localIp() + ":" + NET_PORT
            } else if (mode == 2) {
                val ip = intent.getStringExtra("ip") ?: ""
                val c = NetClient(ip, NET_PORT)
                c.start()
                netClient = c
                game.setupNet(null, c)
                game.netInfo = "ПОДКЛЮЧЕНО К " + ip
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Сеть недоступна: " + e.message, Toast.LENGTH_LONG).show()
            finish()
        }
        Input.clear()
        Input.paused = false
        gl = GLSurfaceView(this)
        gl.setEGLContextClientVersion(2)
        gl.setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
                Gfx.init()
                world.mesh.upload()
                lastNs = 0L
            }

            override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) {
                GLES20.glViewport(0, 0, w, h)
                game.aspect = w.toFloat() / h.toFloat()
            }

            override fun onDrawFrame(g: GL10?) {
                val now = System.nanoTime()
                var dt = if (lastNs == 0L) 0.016f else (now - lastNs) / 1e9f
                lastNs = now
                if (dt > 0.05f) dt = 0.05f
                game.update(dt)
                game.render()
                val best = prefs.getInt("best", 0)
                if (game.kills > best) prefs.edit().putInt("best", game.kills).apply()
            }
        })
        val root = FrameLayout(this)
        root.addView(gl)
        root.addView(HudView(this, game) { act ->
            if (act == 1) { gl.queueEvent { game.reset() } } else finish()
        })
        setContentView(root)
        goImmersive()
    }

    override fun onDestroy() {
        super.onDestroy()
        netHost?.close()
        netClient?.close()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goImmersive()
    }

    override fun onResume() {
        super.onResume()
        goImmersive()
        gl.onResume()
    }

    override fun onPause() {
        super.onPause()
        Input.paused = true
        Input.clear()
        gl.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (Input.paused) finish() else { Input.paused = true; Input.clear() }
    }
}
