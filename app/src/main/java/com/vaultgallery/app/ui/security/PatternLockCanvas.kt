package com.vaultgallery.app.ui.security

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot

/**
 * Interactive 3x3 Android-style pattern lock grid (dots indexed 0..8).
 * Automatically includes intermediate collinear dots (e.g. 0->2 includes 1).
 */
@Composable
fun PatternLockGrid(
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onPatternComplete: (List<Int>) -> Unit
) {
    val activeColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val idleDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val lineColor = activeColor.copy(alpha = 0.75f)

    val selectedDots = remember { mutableStateListOf<Int>() }
    var currentTouch by remember { mutableStateOf<Offset?>(null) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        selectedDots.clear()
                        currentTouch = startOffset
                        hitTestDot(startOffset, size.width.toFloat(), size.height.toFloat())?.let {
                            selectedDots.add(it)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = change.position
                        currentTouch = pos
                        val hit = hitTestDot(pos, size.width.toFloat(), size.height.toFloat())
                        if (hit != null && !selectedDots.contains(hit)) {
                            val prev = selectedDots.lastOrNull()
                            if (prev != null) {
                                intermediateDot(prev, hit)?.let { mid ->
                                    if (!selectedDots.contains(mid)) selectedDots.add(mid)
                                }
                            }
                            selectedDots.add(hit)
                        }
                    },
                    onDragEnd = {
                        currentTouch = null
                        if (selectedDots.isNotEmpty()) {
                            val result = selectedDots.toList()
                            selectedDots.clear()
                            onPatternComplete(result)
                        }
                    },
                    onDragCancel = {
                        currentTouch = null
                        selectedDots.clear()
                    }
                )
            }
    ) {
        val centers = dotCenters(size.width, size.height)

        // Draw connecting lines
        for (i in 0 until selectedDots.size - 1) {
            val from = centers[selectedDots[i]]
            val to = centers[selectedDots[i + 1]]
            drawLine(
                color = lineColor,
                start = from,
                end = to,
                strokeWidth = 10f,
                cap = StrokeCap.Round
            )
        }
        val touch = currentTouch
        val lastDot = selectedDots.lastOrNull()
        if (touch != null && lastDot != null) {
            drawLine(
                color = lineColor.copy(alpha = 0.45f),
                start = centers[lastDot],
                end = touch,
                strokeWidth = 8f,
                cap = StrokeCap.Round
            )
        }

        // Draw 9 dots
        centers.forEachIndexed { idx, center ->
            val selected = selectedDots.contains(idx)
            if (selected) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.22f),
                    radius = 44f,
                    center = center
                )
            }
            drawCircle(
                color = if (selected) activeColor else idleDotColor,
                radius = if (selected) 20f else 14f,
                center = center
            )
        }
    }
}

private fun dotCenters(width: Float, height: Float): List<Offset> {
    val cellW = width / 3f
    val cellH = height / 3f
    return buildList {
        for (row in 0..2) {
            for (col in 0..2) {
                add(Offset(col * cellW + cellW / 2f, row * cellH + cellH / 2f))
            }
        }
    }
}

private fun hitTestDot(pos: Offset, width: Float, height: Float): Int? {
    val centers = dotCenters(width, height)
    val hitRadius = minOf(width, height) / 7.5f
    centers.forEachIndexed { index, center ->
        if (hypot(pos.x - center.x, pos.y - center.y) <= hitRadius) {
            return index
        }
    }
    return null
}

private fun intermediateDot(a: Int, b: Int): Int? {
    val r1 = a / 3
    val c1 = a % 3
    val r2 = b / 3
    val c2 = b % 3
    val dr = r2 - r1
    val dc = c2 - c1
    if (dr % 2 == 0 && dc % 2 == 0) {
        val midR = r1 + dr / 2
        val midC = c1 + dc / 2
        return midR * 3 + midC
    }
    return null
}
