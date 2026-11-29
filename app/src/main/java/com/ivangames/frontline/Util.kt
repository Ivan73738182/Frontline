package com.ivangames.frontline

import kotlin.math.abs

const val PIF = 3.14159265f
const val PI_F = PIF

fun normAng(a: Float): Float {
    var x = a
    while (x > PIF) x -= 2f * PIF
    while (x < -PIF) x += 2f * PIF
    return x
}

/** Пересечение луча с коробкой (AABB). Возвращает t или -1. */
fun boxT(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float,
         x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, maxT: Float): Float {
    var t0 = 0f
    var t1 = maxT
    if (abs(dx) < 1e-8f) {
        if (ox < x0 || ox > x1) return -1f
    } else {
        var a = (x0 - ox) / dx
        var b = (x1 - ox) / dx
        if (a > b) { val t = a; a = b; b = t }
        if (a > t0) t0 = a
        if (b < t1) t1 = b
        if (t0 > t1) return -1f
    }
    if (abs(dy) < 1e-8f) {
        if (oy < y0 || oy > y1) return -1f
    } else {
        var a = (y0 - oy) / dy
        var b = (y1 - oy) / dy
        if (a > b) { val t = a; a = b; b = t }
        if (a > t0) t0 = a
        if (b < t1) t1 = b
        if (t0 > t1) return -1f
    }
    if (abs(dz) < 1e-8f) {
        if (oz < z0 || oz > z1) return -1f
    } else {
        var a = (z0 - oz) / dz
        var b = (z1 - oz) / dz
        if (a > b) { val t = a; a = b; b = t }
        if (a > t0) t0 = a
        if (b < t1) t1 = b
        if (t0 > t1) return -1f
    }
    return t0
}
