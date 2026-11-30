package com.ivangames.frontline

/** Ввод: пишет UI-поток (HudView), читает поток OpenGL. */
object Input {
    @Volatile var moveX = 0f
    @Volatile var moveY = 0f
    @Volatile var fire = false
    @Volatile var paused = false
    @Volatile var evJump = false
    @Volatile var evReload = false
    @Volatile var evAds = false
    @Volatile var evCrouch = false
    @Volatile var evSwap = false
    @Volatile var evGrenade = false
    @Volatile var evHeal = false
    @Volatile var evScout = false
    @Volatile var evKami = false
    @Volatile var evDetonate = false
    @Volatile var evTank = false
    private var lx = 0f
    private var ly = 0f

    @Synchronized fun addLook(dx: Float, dy: Float) { lx += dx; ly += dy }

    @Synchronized fun takeLook(out: FloatArray) {
        out[0] = lx; out[1] = ly
        lx = 0f; ly = 0f
    }

    fun clear() {
        moveX = 0f; moveY = 0f; fire = false
        evJump = false; evReload = false; evAds = false; evCrouch = false; evSwap = false
        evGrenade = false; evHeal = false; evScout = false; evKami = false; evDetonate = false
        evGrenade = false; evHeal = false
        evTank = false; evDetonate = false
        takeLook(FloatArray(2))
    }
}
