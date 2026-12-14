package com.marco90.mltavolo

/** Posizione di arrivo di una carta: centro, larghezza e rotazione. */
data class Place(val x: Float, val y: Float, val w: Float, val angle: Float = 0f)

enum class Zone { DECK, HAND, TABLE, GONE }

/**
 * Una carta sullo schermo, che vola da dov'era a dove deve andare lungo una curva.
 * Durante l'animazione non crea oggetti: i valori correnti stanno nei campi.
 */
class Sprite {
    var zone = Zone.DECK
    var layer = 0
    var goal = Place(0f, 0f, 0f)
        private set
    var faceGoal = false
        private set
    var faceFrom = false
        private set
    private var fromX = 0f
    private var fromY = 0f
    private var fromW = 0f
    private var fromA = 0f
    private var bendX = 0f
    private var bendY = 0f
    private var start = 0L
    private var duration = 0L

    /* valori calcolati da update() */
    var x = 0f
        private set
    var y = 0f
        private set
    var w = 0f
        private set
    var angle = 0f
        private set
    var t = 1f
        private set

    fun set(place: Place, face: Boolean) {
        goal = place; faceFrom = face; faceGoal = face
        fromX = place.x; fromY = place.y; fromW = place.w; fromA = place.angle
        bendX = 0f; bendY = 0f; start = 0; duration = 0
        update(0)
    }

    /**
     * [curveX], [curveY]: di quanto la traiettoria si scosta dalla linea retta a metà volo.
     */
    fun moveTo(place: Place, face: Boolean, begin: Long, length: Long, now: Long, curveX: Float = 0f, curveY: Float = 0f) {
        if (length <= 0L) { set(place, face); return }
        update(now)
        faceFrom = if (t < 0.5f) faceFrom else faceGoal
        fromX = x; fromY = y; fromW = w; fromA = angle
        goal = place
        faceGoal = face
        bendX = curveX; bendY = curveY
        start = begin
        duration = length
        update(now)
    }

    fun arrived(now: Long) = duration == 0L || now >= start + duration

    fun update(now: Long) {
        t = if (duration == 0L) 1f else ((now - start).toFloat() / duration).coerceIn(0f, 1f)
        // accelera alla partenza e rallenta all'arrivo
        val e = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
        val bend = 4f * e * (1f - e)
        x = fromX + (goal.x - fromX) * e + bendX * bend
        y = fromY + (goal.y - fromY) * e + bendY * bend
        w = fromW + (goal.w - fromW) * e
        angle = fromA + (goal.angle - fromA) * e
    }
}
