package io.github.highoncodes.pocketnotch.engine

import kotlin.math.abs
import kotlin.math.ceil

/** A damped spring. Everything that moves in the notch rides on one. */
class Spring(var value: Float, var stiffness: Float = 210f, var damping: Float = 21f) {
    var velocity = 0f

    fun step(target: Float, dt: Float) {
        // Sub-step so a long frame never makes a stiff spring explode.
        val n = if (dt > 1f / 90f) ceil(dt * 90f).toInt() else 1
        val h = dt / n
        repeat(n) {
            velocity += ((target - value) * stiffness - velocity * damping) * h
            value += velocity * h
        }
    }

    fun settled(target: Float, eps: Float = 0.5f) = abs(value - target) < eps && abs(velocity) < eps
    fun snap(v: Float) { value = v; velocity = 0f }
}
