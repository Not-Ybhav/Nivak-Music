package com.nivak.player.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LiquidMotionTest {

    @Test
    fun notificationFrame_openEndpointsAndOvershoot() {
        assertThat(notificationDuration(opening = true)).isEqualTo(500)
        assertThat(notificationDuration(opening = false)).isEqualTo(340)

        val start = notificationFrame(0f, opening = true)
        assertThat(start).isEqualTo(ClosedNotificationFrame)

        val mid = notificationFrame(275f, opening = true)
        assertThat(mid.width).isGreaterThan(1f)
        assertThat(mid.focus).isAtLeast(0.99f)

        val end = notificationFrame(500f, opening = true)
        assertThat(end).isEqualTo(ExpandedNotificationFrame)
    }

    @Test
    fun notificationFrame_closeCompletesCleanlyAndCarriesMomentum() {
        val midOpen = notificationFrame(150f, opening = true)
        val interruptedClose = notificationFrame(16f, opening = false, from = midOpen)
        assertThat(interruptedClose.width).isLessThan(1f)

        val end = notificationFrame(340f, opening = false, from = midOpen)
        assertThat(end).isEqualTo(ClosedNotificationFrame)
    }

    @Test
    fun popupMorphSample_handsBackTriggerAtEndOfClose() {
        val expandedSample = PopupMorphSample(ExpandedNotificationFrame, triggerAlpha = 0f)
        val earlyClose = popupMorphSample(100f, opening = false, from = expandedSample)
        assertThat(earlyClose.triggerAlpha).isEqualTo(0f)

        val settled = popupMorphSample(340f, opening = false, from = expandedSample)
        assertThat(settled.frame).isEqualTo(ClosedNotificationFrame)
        assertThat(settled.triggerAlpha).isEqualTo(1f)
    }

    @Test
    fun computeLiquidPopupBounds_anchorsStartAndEndCorrectly() {
        val source = Rect(left = 900f, top = 40f, right = 980f, bottom = 120f)
        val target = Rect(left = 60f, top = 300f, right = 980f, bottom = 1100f)

        val atStart = computeLiquidPopupBounds(
            source = source,
            target = target,
            origin = Offset.Zero,
            frame = ClosedNotificationFrame,
            anchorEdge = LiquidAnchorEdge.TOP_END,
            rtl = false,
            maxCornerRadiusPx = 64f,
        )
        assertThat(atStart.rect.left).isWithin(0.01f).of(source.left)
        assertThat(atStart.rect.top).isWithin(0.01f).of(source.top)
        assertThat(atStart.rect.width).isWithin(0.01f).of(source.width)

        val atEnd = computeLiquidPopupBounds(
            source = source,
            target = target,
            origin = Offset.Zero,
            frame = ExpandedNotificationFrame,
            anchorEdge = LiquidAnchorEdge.TOP_END,
            rtl = false,
            maxCornerRadiusPx = 64f,
        )
        assertThat(atEnd.rect).isEqualTo(target)
        assertThat(atEnd.cornerRadiusPx).isEqualTo(64f)

        val bottomAtStart = computeLiquidPopupBounds(
            source = source,
            target = target,
            origin = Offset.Zero,
            frame = ClosedNotificationFrame,
            anchorEdge = LiquidAnchorEdge.BOTTOM_CENTER,
            rtl = false,
            maxCornerRadiusPx = 64f,
        )
        assertThat(bottomAtStart.rect.bottom).isWithin(0.01f).of(source.bottom)
        assertThat(bottomAtStart.rect.center.x).isWithin(0.01f).of(source.center.x)
    }

    @Test
    fun previewSize_scalesProportionallyAndRejectsZero() {
        assertThat(previewSize(0, 100)).isEqualTo(IntSize.Zero)
        assertThat(previewSize(1080, 2400, maxDimension = 144)).isEqualTo(IntSize(65, 144))
        assertThat(previewSize(100, 100, maxDimension = 144)).isEqualTo(IntSize(100, 100))
    }
}
