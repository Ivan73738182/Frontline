package com.ivangames.frontline

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GameActivity : Activity() {
    private lateinit var gl: GLSurfaceView
    private lateinit var game: Game
    private var lastNs = 0L

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Cfg.load(this)
        Snd.init(this)
        val prefs = getSharedPreferences("frontline", MODE_PRIVATE)
        val sensK = floatArrayOf(0.6f, 1f, 1.5f)[prefs.getInt("sens", 1).coerceIn(0, 2)]
        val world = World(System.nanoTime().toInt())
        game = Game(world, sensK) { id, v, r -> Snd.play(id, v, r) }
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
    }

    override fun onResume() {
        super.onResume()
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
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
