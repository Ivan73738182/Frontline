package com.ivangames.frontline

const val TANK_HP = 300f
const val TANK_RESPAWN = 40f

/** Танк одной стороны: корпус, башня, два места: 0 водитель-наводчик (едет, крутит башню, стреляет), 1 пулемётчик. */
class Tank(var x: Float, var z: Float, val team: Int) {
    var yaw = 0f
    var turret = 0f
    var gunPitch = 0f
    var speed = 0f
    var thr = 0f
    var steer = 0f
    var hp = TANK_HP
    var dead = false
    var deadT = 0f
    var reload = 0f
    var mgCd = 0f
    var hitT = 0f
    val seats = arrayOfNulls<Soldier>(2)
}
