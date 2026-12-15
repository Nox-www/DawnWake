package com.dawnwake.app.engine

/**
 * The alarm deadline is a wall-clock time. Light is earned only by frames that can
 * actually be presented, before the alarm deadline. At the deadline the service
 * takes over and prioritizes waking the user rather than extending the sunrise.
 */
internal class VisibleLightRamp(
    private val minimumFadeMs: Long = 60_000L,
    initialProgress: Float = 0f
) {
    private var fraction = initialProgress.coerceIn(0f, 1f).toDouble()
    private var lastFrameMs: Long? = null

    val progress: Float get() = fraction.toFloat()

    init {
        require(minimumFadeMs > 0)
    }

    fun sample(uptimeMs: Long, remainingMs: Long, visible: Boolean): Float {
        val previous = lastFrameMs
        lastFrameMs = if (visible) uptimeMs else null
        if (!visible || previous == null || fraction >= 1.0) return progress

        // A suspended process or blocked main thread did not display the missing frames.
        val delta = (uptimeMs - previous).coerceIn(0L, 1_250L)
        if (delta == 0L) return progress
        val left = remainingMs.coerceAtLeast(0L).toDouble()
        val normalStep = (1.0 - fraction) * delta / (left + delta)
        val safeStep = delta.toDouble() / minimumFadeMs
        fraction = (fraction + minOf(normalStep, safeStep)).coerceAtMost(1.0)
        return progress
    }
}
