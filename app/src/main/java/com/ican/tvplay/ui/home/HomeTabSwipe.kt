package com.ican.tvplay.ui.home

import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 首页分类 pager 的横滑切页手势，行为与 miuix `CrossAxisInterceptor` 一致，
 * 唯一区别是：按下点落在 hero / 继续观看横滑区矩形内时不拦截，让内部组件自己处理拖动。
 */
@Composable
fun Modifier.heroAwareHomePagerSwipe(
    pagerState: PagerState,
    heroRect: () -> Rect?,
    historyRect: () -> Rect? = { null },
    rootOrigin: () -> Offset,
): Modifier {
    val currentHeroRect by rememberUpdatedState(heroRect)
    val currentHistoryRect by rememberUpdatedState(historyRect)
    val currentRootOrigin by rememberUpdatedState(rootOrigin)
    val layoutDirection = LocalLayoutDirection.current
    val minFlingVelocity = with(LocalDensity.current) { 400.dp.toPx() }
    return pointerInput(pagerState, layoutDirection, minFlingVelocity) {
        val scrollSign = if (layoutDirection == LayoutDirection.Rtl) 1f else -1f
        coroutineScope {
            var motionJob: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val point = down.position + currentRootOrigin()
                val hero = currentHeroRect()
                val history = currentHistoryRect()
                if ((hero != null && hero.contains(point)) || (history != null && history.contains(point))) {
                    // hero / 继续观看横滑区内：不消费，交给内部组件
                    return@awaitEachGesture
                }

                val velocityTracker = VelocityTracker()
                velocityTracker.resetTracking()
                velocityTracker.addPointerInputChange(down)

                motionJob?.cancel()
                val events = Channel<PagerDragEvent>(Channel.UNLIMITED)
                motionJob = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        pagerState.scroll(MutatePriority.UserInput) {
                            for (dragEvent in events) {
                                when (dragEvent) {
                                    is PagerDragEvent.Delta -> scrollBy(dragEvent.value)
                                    is PagerDragEvent.End -> {
                                        val position =
                                            pagerState.currentPage + pagerState.currentPageOffsetFraction
                                        val target = when {
                                            dragEvent.velocity > minFlingVelocity ->
                                                ceil(position).toInt()
                                            dragEvent.velocity < -minFlingVelocity ->
                                                floor(position).toInt()
                                            else -> position.roundToInt()
                                        }
                                        pagerState.animateToPage(this, target, dragEvent.velocity)
                                        break
                                    }
                                }
                            }
                        }
                    } finally {
                        events.cancel()
                    }
                }

                var pointerId = down.id
                var accumulated = Offset.Zero
                var dragging = false
                var ended = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (change.isConsumed) break
                        if (!change.pressed) {
                            val replacement = event.changes.firstOrNull { it.pressed }
                            if (replacement != null) {
                                pointerId = replacement.id
                                velocityTracker.resetTracking()
                                velocityTracker.addPointerInputChange(replacement)
                                continue
                            }
                            velocityTracker.addPointerInputChange(change)
                            val velocity = if (dragging) {
                                change.consume()
                                velocityTracker.calculateVelocity(
                                    Velocity(
                                        viewConfiguration.maximumFlingVelocity,
                                        viewConfiguration.maximumFlingVelocity,
                                    ),
                                ).x * scrollSign
                            } else {
                                0f
                            }
                            events.trySend(PagerDragEvent.End(velocity))
                            ended = true
                            break
                        }

                        velocityTracker.addPointerInputChange(change)
                        val delta = change.position - change.previousPosition
                        accumulated += delta
                        if (!dragging) {
                            val x = abs(accumulated.x)
                            val y = abs(accumulated.y)
                            if (x > viewConfiguration.touchSlop && x > y) {
                                dragging = true
                                change.consume()
                                val overSlop = accumulated.x - sign(accumulated.x) * viewConfiguration.touchSlop
                                events.trySend(PagerDragEvent.Delta(overSlop * scrollSign))
                            } else if (y > viewConfiguration.touchSlop) {
                                // 竖向意图：让给首页列表
                                break
                            }
                        } else {
                            change.consume()
                            events.trySend(PagerDragEvent.Delta(delta.x * scrollSign))
                        }
                    }
                } finally {
                    if (!ended) events.trySend(PagerDragEvent.End(0f))
                    events.close()
                }
            }
        }
    }
}

private sealed interface PagerDragEvent {
    data class Delta(val value: Float) : PagerDragEvent
    data class End(val velocity: Float) : PagerDragEvent
}

private suspend fun PagerState.animateToPage(
    scrollScope: ScrollScope,
    target: Int,
    initialVelocity: Float = 0f,
) = with(scrollScope) {
    if (pageCount == 0) return@with
    val destination = target.coerceIn(0, pageCount - 1)
    val pageSize = layoutInfo.pageSize + layoutInfo.pageSpacing
    updateTargetPage(destination)
    if (pageSize > 0) {
        val distance = (destination - currentPage - currentPageOffsetFraction) * pageSize
        var previousValue = 0f
        animate(
            initialValue = 0f,
            targetValue = distance,
            initialVelocity = initialVelocity,
            animationSpec = PagerNavigationSpringSpec,
        ) { currentValue, _ ->
            previousValue += scrollBy(currentValue - previousValue)
        }
    }
    if (pageCount > 0) updateCurrentPage(destination.coerceAtMost(pageCount - 1))
}
