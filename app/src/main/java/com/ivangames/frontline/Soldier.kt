package com.ivangames.frontline

import kotlin.math.cos
import kotlin.math.sin

class Soldier(var x: Float, var z: Float, val team: Int, val isPlayer: Boolean) {
    var y = 0f
    var yaw = 0f
    var hp = 100f
    var dead = false
    var deadT = 0f
    var pooled = false
    var walk = 0f
    var spd = 0f
    var hitT = 0f
    var flash = 0f
    var skin = 0
    var aiming = 0f
    var sling = 0f          // 1 = винтовка за спиной (патруль)
    var pistol = false
    var ammo = 30
    var reloadT = 0f
    var mode = 0            // 0 патруль, 1 бой, 2 укрытие
    var coverX = 0f
    var coverZ = 0f
    var coverT = 0f
    var lastHitT = 99f
    var hasLos = false
    var tgt: Soldier? = null
    var seeT = 0f
    var think = 0f
    var lx = 0f
    var lz = 0f
    var burst = 0
    var shootT = 0f
    var pause = 0.5f
    var flank = 1f
    var flankT = 0f
    var wpx = 0f
    var wpz = 0f
    var wpT = 0f
    var stuck = 0f
    var avoid = 0f
    var avoidSide = 1f
    var revealT = 0f
    var gren = 1
    var gCd = 0f
    // сеть: id игрока/бота, ресурс патронов, возрождение, цель интерполяции на клиенте
    var id = -1
    var res = 180
    var respawnT = 0f
    var prevFire = false
    var nx = 0f
    var nz = 0f
    var nyaw = 0f
    var netCtl: RemoteCtl? = null
    // отряды: номер отряда (-1 нет), командир, место в строю
    var squad = -1
    var isLeader = false
    var slot = 0
    // танк: в каком танке и на каком месте; прыжок
    var tank: Tank? = null
    var seat = -1
    var jvy = 0f
    var jOn = true
}

/**
 * Луч против тела солдата (3 коробки: голова, торс, ноги).
 * out[0] = часть (0 голова, 1 торс, 2 ноги). Возвращает t или -1.
 */
fun raySoldier(s: Soldier, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxT: Float, out: IntArray): Float {
    val rx = ox - s.x
    val ry = oy - s.y
    val rz = oz - s.z
    val c = cos(s.yaw)
    val sn = sin(s.yaw)
    val lx = rx * c - rz * sn
    val lz = rx * sn + rz * c
    val ldx = dx * c - dz * sn
    val ldz = dx * sn + dz * c
    var best = maxT
    var part = -1
    var t = boxT(lx, ry, lz, ldx, dy, ldz, -0.15f, 1.50f, -0.15f, 0.15f, 1.80f, 0.15f, best)
    if (t >= 0f && t < best) { best = t; part = 0 }
    t = boxT(lx, ry, lz, ldx, dy, ldz, -0.30f, 0.85f, -0.21f, 0.30f, 1.50f, 0.21f, best)
    if (t >= 0f && t < best) { best = t; part = 1 }
    t = boxT(lx, ry, lz, ldx, dy, ldz, -0.26f, 0f, -0.16f, 0.26f, 0.85f, 0.16f, best)
    if (t >= 0f && t < best) { best = t; part = 2 }
    if (part < 0) return -1f
    out[0] = part
    return best
}
