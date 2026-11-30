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
            { m -> startActivity(Intent(this, GameActivity::class.java).putExtra("map", m)) },
            { startActivity(Intent(this, GameActivity::class.java).putExtra("mode", 1)) },
            { ip -> startActivity(Intent(this, GameActivity::class.java).putExtra("mode", 2).putExtra("ip", ip)) })
        setContentView(mv)
        goImmersive()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!mv.back()) super.onBackPressed()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goImmersive()
    }

    override fun onResume() {
        super.onResume()
        goImmersive()
        mv.invalidate()
    }
}
