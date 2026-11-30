package com.ivangames.frontline

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View

class MenuActivity : Activity() {
    private lateinit var mv: MenuView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cfg.load(this)
        Snd.init(this)
        mv = MenuView(this,
            { startActivity(Intent(this, GameActivity::class.java)) },
            { startActivity(Intent(this, GameActivity::class.java).putExtra("mode", 1)) },
            { ip -> startActivity(Intent(this, GameActivity::class.java).putExtra("mode", 2).putExtra("ip", ip)) })
        setContentView(mv)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!mv.back()) super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        mv.invalidate()
    }
}
