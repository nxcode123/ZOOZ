package com.nxc.zooz.home.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

class ParallelogramShape(
    private val skewDp: Dp = 10.dp,
    private val flatStart: Boolean = false,
    private val flatEnd: Boolean = false
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val skewPx = with(density) { skewDp.toPx() }
        val actualSkew = if (layoutDirection == LayoutDirection.Rtl) -skewPx else skewPx

        val path = Path().apply {
            if (actualSkew >= 0f) {
                val topLeftX = if (flatStart) 0f else actualSkew
                val bottomRightX = if (flatEnd) size.width else size.width - actualSkew
                moveTo(topLeftX, 0f)
                lineTo(size.width, 0f)
                lineTo(bottomRightX, size.height)
                lineTo(0f, size.height)
            } else {
                val absSkew = -actualSkew
                val topRightX = if (flatEnd) size.width - absSkew else size.width
                val bottomLeftX = if (flatStart) 0f else absSkew
                moveTo(0f, 0f)
                lineTo(topRightX, 0f)
                lineTo(size.width, size.height)
                lineTo(bottomLeftX, size.height)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun ParallelogramIconButton(
    onClick: () -> Unit,
    accentColor: Color,
    contentDescription: String?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    width: Dp = 46.dp,
    height: Dp = 32.dp,
    iconSize: Dp = 18.dp,
    skewDp: Dp = 10.dp,
    flatStart: Boolean = false,
    flatEnd: Boolean = false,
    containerColor: Color = Color(0xFF141A24),
    borderColor: Color? = null,
    iconTint: Color = accentColor,
    fillAlpha: Float = 0f,
    borderAlpha: Float = 0.55f
) {
    val finalBorderColor = borderColor ?: accentColor.copy(alpha = borderAlpha)
    val shape = ParallelogramShape(skewDp, flatStart, flatEnd)
    val contentPadding = Modifier.padding(
        start = if (flatEnd) skewDp / 2 else 0.dp,
        end = if (flatStart) skewDp / 2 else 0.dp
    )
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(containerColor)
            .then(
                if (fillAlpha > 0f) {
                    Modifier.background(accentColor.copy(alpha = fillAlpha))
                } else {
                    Modifier
                }
            )
            .border(BorderStroke(1.dp, finalBorderColor), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(iconSize)
                .then(contentPadding),
            tint = iconTint
        )
    }
}

@Composable
fun ParallelogramIconButtonCustom(
    onClick: () -> Unit,
    accentColor: Color,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    width: Dp = 46.dp,
    height: Dp = 32.dp,
    skewDp: Dp = 10.dp,
    flatStart: Boolean = false,
    flatEnd: Boolean = false,
    containerColor: Color = Color(0xFF141A24),
    borderColor: Color? = null,
    fillAlpha: Float = 0f,
    borderAlpha: Float = 0.55f,
    content: @Composable () -> Unit
) {
    val finalBorderColor = borderColor ?: accentColor.copy(alpha = borderAlpha)
    val shape = ParallelogramShape(skewDp, flatStart, flatEnd)
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(containerColor)
            .then(
                if (fillAlpha > 0f) {
                    Modifier.background(accentColor.copy(alpha = fillAlpha))
                } else {
                    Modifier
                }
            )
            .border(BorderStroke(1.dp, finalBorderColor), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.padding(
                start = if (flatEnd) skewDp / 2 else 0.dp,
                end = if (flatStart) skewDp / 2 else 0.dp
            ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
fun ParallelogramPillButton(
    onClick: () -> Unit,
    accentColor: Color,
    text: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
    iconSize: Dp = 17.dp,
    skewDp: Dp = 10.dp,
    flatStart: Boolean = false,
    flatEnd: Boolean = false,
    containerColor: Color = Color(0xFF2B2110),
    borderColor: Color? = null,
    contentColor: Color = accentColor,
    fillAlpha: Float = 0f,
    borderAlpha: Float = 0.55f
) {
    val finalBorderColor = borderColor ?: accentColor.copy(alpha = borderAlpha)
    val shape = ParallelogramShape(skewDp, flatStart, flatEnd)
    val contentPadding = Modifier.padding(
        start = if (flatEnd) skewDp / 2 else 0.dp,
        end = if (flatStart) skewDp / 2 else 0.dp
    )
    Box(
        modifier = modifier
            .height(height)
            .wrapContentWidth()
            .clip(shape)
            .background(containerColor)
            .then(
                if (fillAlpha > 0f) {
                    Modifier.background(accentColor.copy(alpha = fillAlpha))
                } else {
                    Modifier
                }
            )
            .border(BorderStroke(1.dp, finalBorderColor), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = contentPadding,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
