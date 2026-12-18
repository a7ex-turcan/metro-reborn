package io.github.a7exturcan.metroreborn.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Side { Stage, Apps }

enum class Place { Start, Stage, Apps }

/** New pages go at the end: the last page seen is remembered by its position here. */
enum class StagePage(val label: String) {
    NowPlaying("now playing"),
    Photos("photos"),
    NextUp("next up"),
    Weather("weather"),
}

/**
 * Screen pixels per design pixel for the swipes and the arc. They are plain dp on every screen:
 * 120 to open, 110 to close, an arc 56 wide at rest. A tablet gets the same distances and the
 * same arc as a phone.
 */
fun swipeScale(density: Float): Float = density

/** A flick this fast, in dp per second, opens or closes whatever the distance. */
const val FlickDp = 600f

/**
 * Whether letting go finishes the move: the finger went past [threshold], or flicked that way.
 * A flick back the other way cancels it. [velocity] is positive in the direction of the move.
 */
fun settles(moved: Float, threshold: Float, velocity: Float, flick: Float): Boolean =
    velocity > -flick && (moved > threshold || velocity > flick)

/** The settle curve every place change uses. */
val Settle = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
const val SettleMs = 450
const val PageMs = 550

/** Tile flip: 420 ms each, 45 ms later per step of order, orders run 0 to 8. */
private const val FlipMs = 420f
private const val FlipStagger = 45f
private const val MaxOrder = 8f
private const val ClockEnd = FlipMs + FlipStagger * MaxOrder

/**
 * Where the launcher is (Start, the stage, all apps, search) and how far along any move between
 * them is. Gestures write progress here directly; letting go starts the settle animations.
 * Everything the tiles and the stage draw from is read in the draw phase, so a drag does not
 * recompose anything.
 */
class Nav(private val scope: CoroutineScope) {
    var place by mutableStateOf(Place.Start)
        private set

    /** 0 on Start, 1 with the stage fully open. */
    var stageP by mutableFloatStateOf(0f)
        private set

    /** 0 on Start, 1 with all apps fully open. */
    var appsP by mutableFloatStateOf(0f)
        private set

    /** How far Start is pulled down towards search, in pixels. */
    var pullPx by mutableFloatStateOf(0f)

    /** A small nudge to the right when there is no stage to open. */
    var bouncePx by mutableFloatStateOf(0f)
        private set

    var searching by mutableStateOf(false)

    /** Which way the tiles are hinged: right edge for the stage, left edge for all apps. */
    var side by mutableStateOf(Side.Stage)
        private set

    /** True while a finger is driving the move. */
    var live by mutableStateOf(false)
        private set

    /** True while the current move is a closing one, which reverses the flip order. */
    var closing by mutableStateOf(false)
        private set

    /** Android's "remove animations": cross-fades instead of turns, nothing moves on its own. */
    var reduceMotion by mutableStateOf(false)

    var page by mutableStateOf(StagePage.NowPlaying)

    /** Vertical offset of the stage page being dragged, in pixels. */
    var pageDy by mutableFloatStateOf(0f)

    private var clockMs by mutableFloatStateOf(ClockEnd)
    private var relPp = 0f
    private var relClosing = false
    private var relTarget = 0f
    private var settleJob: Job? = null
    private var pageJob: Job? = null
    private var pullJob: Job? = null

    private fun progress(): Float = if (side == Side.Apps) appsP else stageP

    private fun kOf(pp: Float, order: Float, closing: Boolean): Float {
        val dd = if (closing) MaxOrder - order else order
        return ((pp * 1.6f - dd * 0.09f) / 0.55f).coerceIn(0f, 1f)
    }

    /**
     * How far the tile with [order] is flipped away, 0 to 1. While a finger drives it this
     * follows the finger; after letting go each tile finishes on its own, later the lower it is.
     */
    fun flip(order: Float): Float {
        val o = order.coerceIn(0f, MaxOrder)
        // Reduced motion: every tile fades with the move itself, no turn and no ripple.
        if (reduceMotion) return progress()
        if (live) return kOf(progress(), o, closing)
        val start = kOf(relPp, o, relClosing)
        val t = ((clockMs - o * FlipStagger) / FlipMs).coerceIn(0f, 1f)
        return start + (relTarget - start) * FastOutSlowInEasing.transform(t)
    }

    /** A finger has started moving sideways. */
    fun grab(side: Side, closing: Boolean) {
        settleJob?.cancel()
        this.side = side
        this.closing = closing
        live = true
    }

    fun drag(p: Float) {
        val v = p.coerceIn(0f, 1f)
        if (side == Side.Apps) appsP = v else stageP = v
    }

    /** Finger lifted: finish opening or closing. */
    fun release(open: Boolean) = settle(side, open, fromGesture = true)

    fun openStage() {
        if (place == Place.Apps) return
        settle(Side.Stage, open = true, fromGesture = false)
    }

    fun openApps() {
        if (place == Place.Stage) return
        settle(Side.Apps, open = true, fromGesture = false)
    }

    fun closeToStart() {
        when {
            place == Place.Stage || stageP > 0f -> settle(Side.Stage, open = false, fromGesture = false)
            place == Place.Apps || appsP > 0f -> settle(Side.Apps, open = false, fromGesture = false)
        }
    }

    private fun settle(side: Side, open: Boolean, fromGesture: Boolean) {
        settleJob?.cancel()
        this.side = side
        val from = progress()
        relPp = from
        relClosing = if (fromGesture) closing else !open
        relTarget = if (open) 1f else 0f
        live = false
        closing = !open
        place = when {
            !open -> Place.Start
            side == Side.Stage -> Place.Stage
            else -> Place.Apps
        }
        clockMs = 0f
        settleJob = scope.launch {
            launch {
                animate(0f, ClockEnd, animationSpec = tween(ClockEnd.toInt(), easing = LinearEasing)) { v, _ -> clockMs = v }
            }
            animate(from, relTarget, animationSpec = tween(SettleMs, easing = Settle)) { v, _ ->
                if (side == Side.Apps) appsP = v else stageP = v
            }
            closing = false
        }
    }

    /** No stage to open: Start gives a little and springs back. */
    fun bounce(px: Float) {
        scope.launch {
            animate(0f, px, animationSpec = tween(120)) { v, _ -> bouncePx = v }
            animate(px, 0f, animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f)) { v, _ -> bouncePx = v }
        }
    }

    fun settlePull(open: Boolean) {
        pullJob?.cancel()
        if (open) searching = true
        val from = pullPx
        pullJob = scope.launch {
            animate(from, 0f, animationSpec = tween(SettleMs, easing = Settle)) { v, _ -> pullPx = v }
        }
    }

    /**
     * Finishes a vertical drag on the stage: [dir] is +1 for the next page, -1 for the previous
     * one and 0 to stay. [to] is the page that ends up showing.
     */
    fun settlePage(dir: Int, to: StagePage, heightPx: Float) {
        pageJob?.cancel()
        val from = pageDy
        val target = -dir * heightPx
        pageJob = scope.launch {
            animate(from, target, animationSpec = tween(PageMs, easing = Settle)) { v, _ -> pageDy = v }
            page = to
            pageDy = 0f
        }
    }

    fun cancelPageSettle() {
        pageJob?.cancel()
    }

    /** Back to Start with nothing open, as after pressing home. */
    fun home() {
        searching = false
        closeToStart()
    }
}
