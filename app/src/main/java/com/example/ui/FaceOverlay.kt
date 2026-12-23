package com.example.ui

import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ml.DetectedFace
import com.example.ui.theme.CameraBadgeDarkScrim
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.SkyBlueContainer
import com.example.ui.theme.SkyBlueHighlight
import com.example.ui.theme.SkyBluePrimary
import com.example.ui.theme.UnknownAmber
import com.example.ui.theme.UnknownAmberContainer
import com.example.ui.theme.VerifiedGreen
import com.example.ui.theme.VerifiedGreenContainer
import com.example.viewmodel.RecognitionStatus
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 120Hz-optimized animated rounded bounding box overlay with floating identity badge.
 * Maps normalized image coordinates accurately onto a FILL_CENTER PreviewView viewport.
 */
@Composable
fun FaceOverlay(
    trackedFace: DetectedFace?,
    frameWidth: Int,
    frameHeight: Int,
    recognitionStatus: RecognitionStatus,
    onUnknownBadgeTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }

        val targetRect = remember(trackedFace, frameWidth, frameHeight, viewportWidthPx, viewportHeightPx) {
            if (trackedFace == null || frameWidth <= 0 || frameHeight <= 0) {
                null
            } else {
                mapNormalizedBoxToViewport(
                    box = trackedFace.normalizedBox,
                    frameWidth = frameWidth.toFloat(),
                    frameHeight = frameHeight.toFloat(),
                    viewportWidth = viewportWidthPx,
                    viewportHeight = viewportHeightPx
                )
            }
        }

        val springSpec = remember {
            spring<Float>(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            )
        }

        val animatedLeft by animateFloatAsState(
            targetValue = targetRect?.left ?: viewportWidthPx * 0.22f,
            animationSpec = springSpec,
            label = "box_left"
        )
        val animatedTop by animateFloatAsState(
            targetValue = targetRect?.top ?: viewportHeightPx * 0.24f,
            animationSpec = springSpec,
            label = "box_top"
        )
        val animatedRight by animateFloatAsState(
            targetValue = targetRect?.right ?: viewportWidthPx * 0.78f,
            animationSpec = springSpec,
            label = "box_right"
        )
        val animatedBottom by animateFloatAsState(
            targetValue = targetRect?.bottom ?: viewportHeightPx * 0.62f,
            animationSpec = springSpec,
            label = "box_bottom"
        )
        val boxAlpha by animateFloatAsState(
            targetValue = if (trackedFace != null) 1f else 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "box_alpha"
        )

        val accentColor by animateColorAsState(
            targetValue = when (recognitionStatus) {
                is RecognitionStatus.Matched -> VerifiedGreen
                is RecognitionStatus.Unknown -> SkyBluePrimary
                RecognitionStatus.Scanning -> SkyBluePrimary
                RecognitionStatus.Idle -> SkyBlueContainer
            },
            animationSpec = tween(durationMillis = 220),
            label = "box_color"
        )

        val infiniteTransition = rememberInfiniteTransition(label = "scan_pulse")
        val scanProgress by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scan_line"
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (boxAlpha <= 0.01f) {
                // Subtle idle centering guide brackets
                val guideSize = minOf(size.width, size.height) * 0.62f
                val left = (size.width - guideSize) / 2f
                val top = (size.height - guideSize * 1.15f) / 2f
                val guideW = guideSize
                val guideH = guideSize * 1.18f
                drawCornerBrackets(
                    left = left,
                    top = top,
                    right = left + guideW,
                    bottom = top + guideH,
                    cornerLength = 34.dp.toPx(),
                    cornerRadius = 26.dp.toPx(),
                    strokeWidth = 3.dp.toPx(),
                    color = Color.White.copy(alpha = 0.72f)
                )
                return@Canvas
            }

            val boxWidth = (animatedRight - animatedLeft).coerceAtLeast(1f)
            val boxHeight = (animatedBottom - animatedTop).coerceAtLeast(1f)
            val radius = 26.dp.toPx().coerceAtMost(minOf(boxWidth, boxHeight) * 0.35f)

            // Soft pastel glow border
            drawRoundRect(
                color = accentColor.copy(alpha = 0.12f * boxAlpha),
                topLeft = Offset(animatedLeft, animatedTop),
                size = Size(boxWidth, boxHeight),
                cornerRadius = CornerRadius(radius, radius)
            )

            drawRoundRect(
                color = Color.White.copy(alpha = 0.55f * boxAlpha),
                topLeft = Offset(animatedLeft, animatedTop),
                size = Size(boxWidth, boxHeight),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Crisp rounded corner viewfinder arcs
            drawCornerBrackets(
                left = animatedLeft,
                top = animatedTop,
                right = animatedRight,
                bottom = animatedBottom,
                cornerLength = (minOf(boxWidth, boxHeight) * 0.24f).coerceIn(22.dp.toPx(), 44.dp.toPx()),
                cornerRadius = radius,
                strokeWidth = 3.5.dp.toPx(),
                color = accentColor.copy(alpha = boxAlpha)
            )

            // Gentle scan bar while verifying
            if (recognitionStatus == RecognitionStatus.Scanning) {
                val barY = animatedTop + boxHeight * (0.12f + 0.76f * scanProgress)
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            SkyBlueContainer.copy(alpha = 0.92f * boxAlpha),
                            SkyBluePrimary.copy(alpha = 0.85f * boxAlpha),
                            SkyBlueContainer.copy(alpha = 0.92f * boxAlpha),
                            Color.Transparent
                        ),
                        startX = animatedLeft + 12.dp.toPx(),
                        endX = animatedRight - 12.dp.toPx()
                    ),
                    start = Offset(animatedLeft + 12.dp.toPx(), barY),
                    end = Offset(animatedRight - 12.dp.toPx(), barY),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Floating pill badge accurately centered below or above the tracked face box
        var badgeWidthPx by remember { mutableIntStateOf(0) }
        var badgeHeightPx by remember { mutableIntStateOf(0) }
        val badgeVisible = trackedFace != null && recognitionStatus != RecognitionStatus.Idle
        AnimatedVisibility(
            visible = badgeVisible,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)
            ),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .onSizeChanged { size ->
                    badgeWidthPx = size.width
                    badgeHeightPx = size.height
                }
                .offset {
                    val marginPx = 28
                    val gapPx = 28
                    val centerX = ((animatedLeft + animatedRight) / 2f).roundToInt()
                    val halfW = (badgeWidthPx / 2).coerceAtLeast(1)
                    val maxX = (viewportWidthPx.roundToInt() - badgeWidthPx - marginPx).coerceAtLeast(marginPx)
                    val desiredX = (centerX - halfW).coerceIn(marginPx, maxX)

                    val maxBelowY = viewportHeightPx - badgeHeightPx - 260f
                    val desiredY = if (animatedBottom + gapPx < maxBelowY) {
                        (animatedBottom + gapPx).roundToInt()
                    } else {
                        (animatedTop - badgeHeightPx - gapPx).coerceAtLeast(190f).roundToInt()
                    }
                    IntOffset(x = desiredX, y = desiredY)
                }
        ) {
            FaceResultPill(
                status = recognitionStatus,
                onUnknownTap = onUnknownBadgeTap
            )
        }
    }
}

@Composable
private fun FaceResultPill(
    status: RecognitionStatus,
    onUnknownTap: () -> Unit
) {
    when (status) {
        is RecognitionStatus.Matched -> {
            val confidencePercent = (status.match.similarity * 100f).roundToInt().coerceIn(1, 100)
            Surface(
                shape = CircleShape,
                color = CameraBadgeDarkScrim,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, VerifiedGreenContainer),
                modifier = Modifier.testTag("matched_face_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = VerifiedGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = status.match.face.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CharcoalInk
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = VerifiedGreenContainer
                    ) {
                        Text(
                            text = "$confidencePercent%",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        RecognitionStatus.Unknown -> {
            Surface(
                shape = CircleShape,
                color = SkyBlueHighlight,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, SkyBlueContainer),
                modifier = Modifier
                    .testTag("unknown_face_pill")
                    .clickable(onClick = onUnknownTap)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAddAlt1,
                        contentDescription = null,
                        tint = SkyBluePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "New face",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CharcoalInk
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = UnknownAmberContainer
                    ) {
                        Text(
                            text = "Tap to save",
                            style = MaterialTheme.typography.labelSmall,
                            color = UnknownAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        RecognitionStatus.Scanning -> {
            Surface(
                shape = CircleShape,
                color = CameraBadgeDarkScrim,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, SkyBlueHighlight)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = SkyBluePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Verifying face…",
                        style = MaterialTheme.typography.labelMedium,
                        color = CharcoalInk
                    )
                }
            }
        }

        RecognitionStatus.Idle -> Unit
    }
}

private fun mapNormalizedBoxToViewport(
    box: RectF,
    frameWidth: Float,
    frameHeight: Float,
    viewportWidth: Float,
    viewportHeight: Float
): RectF {
    // Matches PreviewView.ScaleType.FILL_CENTER scaling
    val scale = max(viewportWidth / frameWidth, viewportHeight / frameHeight)
    val scaledW = frameWidth * scale
    val scaledH = frameHeight * scale
    val offsetX = (scaledW - viewportWidth) / 2f
    val offsetY = (scaledH - viewportHeight) / 2f

    return RectF(
        box.left * scaledW - offsetX,
        box.top * scaledH - offsetY,
        box.right * scaledW - offsetX,
        box.bottom * scaledH - offsetY
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerLength: Float,
    cornerRadius: Float,
    strokeWidth: Float,
    color: Color
) {
    val r = cornerRadius
    val l = cornerLength.coerceAtLeast(r + 4f)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

    // Top-left
    drawPath(
        path = Path().apply {
            moveTo(left, top + l)
            lineTo(left, top + r)
            quadraticTo(left, top, left + r, top)
            lineTo(left + l, top)
        },
        color = color,
        style = stroke
    )
    // Top-right
    drawPath(
        path = Path().apply {
            moveTo(right - l, top)
            lineTo(right - r, top)
            quadraticTo(right, top, right, top + r)
            lineTo(right, top + l)
        },
        color = color,
        style = stroke
    )
    // Bottom-left
    drawPath(
        path = Path().apply {
            moveTo(left, bottom - l)
            lineTo(left, bottom - r)
            quadraticTo(left, bottom, left + r, bottom)
            lineTo(left + l, bottom)
        },
        color = color,
        style = stroke
    )
    // Bottom-right
    drawPath(
        path = Path().apply {
            moveTo(right - l, bottom)
            lineTo(right - r, bottom)
            quadraticTo(right, bottom, right, bottom - r)
            lineTo(right, bottom - l)
        },
        color = color,
        style = stroke
    )
}
