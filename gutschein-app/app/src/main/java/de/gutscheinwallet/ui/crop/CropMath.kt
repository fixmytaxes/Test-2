package de.gutscheinwallet.ui.crop

/** Zuschnitt in relativen Koordinaten (0..1) des (gedrehten) Bildes. */
data class CropRect(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    companion object {
        const val MIN_SIZE = 0.08f
        val FULL = CropRect()
    }
}

enum class CropHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT, TOP, RIGHT, BOTTOM, MOVE, NONE }

/**
 * Welcher Griff liegt unter dem Finger? [x]/[y] und [tolX]/[tolY] sind relativ (0..1).
 * Ecken haben Vorrang vor Kanten, Kanten vor dem Verschieben.
 */
fun hitTest(rect: CropRect, x: Float, y: Float, tolX: Float, tolY: Float): CropHandle {
    val nearL = kotlin.math.abs(x - rect.left) <= tolX
    val nearR = kotlin.math.abs(x - rect.right) <= tolX
    val nearT = kotlin.math.abs(y - rect.top) <= tolY
    val nearB = kotlin.math.abs(y - rect.bottom) <= tolY
    val insideX = x >= rect.left - tolX && x <= rect.right + tolX
    val insideY = y >= rect.top - tolY && y <= rect.bottom + tolY
    return when {
        nearL && nearT -> CropHandle.TOP_LEFT
        nearR && nearT -> CropHandle.TOP_RIGHT
        nearL && nearB -> CropHandle.BOTTOM_LEFT
        nearR && nearB -> CropHandle.BOTTOM_RIGHT
        nearL && insideY -> CropHandle.LEFT
        nearR && insideY -> CropHandle.RIGHT
        nearT && insideX -> CropHandle.TOP
        nearB && insideX -> CropHandle.BOTTOM
        x > rect.left && x < rect.right && y > rect.top && y < rect.bottom -> CropHandle.MOVE
        else -> CropHandle.NONE
    }
}

/** Verschiebt Griff [handle] um [dx]/[dy] (relativ); hält Mindestgröße und Bildgrenzen ein. */
fun CropRect.drag(handle: CropHandle, dx: Float, dy: Float): CropRect {
    val min = CropRect.MIN_SIZE
    fun newLeft() = (left + dx).coerceIn(0f, right - min)
    fun newRight() = (right + dx).coerceIn(left + min, 1f)
    fun newTop() = (top + dy).coerceIn(0f, bottom - min)
    fun newBottom() = (bottom + dy).coerceIn(top + min, 1f)
    return when (handle) {
        CropHandle.TOP_LEFT -> copy(left = newLeft(), top = newTop())
        CropHandle.TOP_RIGHT -> copy(right = newRight(), top = newTop())
        CropHandle.BOTTOM_LEFT -> copy(left = newLeft(), bottom = newBottom())
        CropHandle.BOTTOM_RIGHT -> copy(right = newRight(), bottom = newBottom())
        CropHandle.LEFT -> copy(left = newLeft())
        CropHandle.RIGHT -> copy(right = newRight())
        CropHandle.TOP -> copy(top = newTop())
        CropHandle.BOTTOM -> copy(bottom = newBottom())
        CropHandle.MOVE -> {
            val mx = dx.coerceIn(-left, 1f - right)
            val my = dy.coerceIn(-top, 1f - bottom)
            CropRect(left + mx, top + my, right + mx, bottom + my)
        }
        CropHandle.NONE -> this
    }
}
