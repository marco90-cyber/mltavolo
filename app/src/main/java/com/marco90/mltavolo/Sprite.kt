package com.marco90.mltavolo

import android.graphics.RectF

/** Posizione di una carta: centro, larghezza e rotazione. */
data class Place(val x: Float, val y: Float, val w: Float, val angle: Float = 0f)

enum class Zone { DECK, HAND, TABLE, GONE }

/** Una carta sullo schermo, che scivola da dov'era a dove deve andare. */
class Sprite {
    var zone = Zone.DECK
    var layer = 0
    var goal = Place(0f, 0f, 0f)
        private set
    private var from = goal
    var faceGoal = false
        private set
    var faceFrom = false
        private set
    private var start = 0L
    private var duration = 0L

    fun set(place: Place, face: Boolean) {
        from = place; goal = place; faceFrom = face; faceGoal = face; duration = 0; start = 0
    }

    fun moveTo(place: Place, face: Boolean, begin: Long, length: Long, now: Long) {
        val t = progress(now)
        val current = at(t)
        faceFrom = if (t < 0.5f) faceFrom else faceGoal
        from = current
        goal = place
        faceGoal = face
        start = begin
        duration = length
        if (length == 0L) set(place, face)
    }

    fun progress(now: Long) = if (duration == 0L) 1f else ((now - start).toFloat() / duration).coerceIn(0f, 1f)
    fun arrived(now: Long) = duration == 0L || now >= start + duration

    fun at(t: Float): Place {
        val e = 1f - (1f - t) * (1f - t) * (1f - t)
        fun mix(a: Float, b: Float) = a + (b - a) * e
        return Place(mix(from.x, goal.x), mix(from.y, goal.y), mix(from.w, goal.w), mix(from.angle, goal.angle))
    }

    fun rect() = RectF(goal.x - goal.w / 2, goal.y - goal.w * 0.825f, goal.x + goal.w / 2, goal.y + goal.w * 0.825f)
}
