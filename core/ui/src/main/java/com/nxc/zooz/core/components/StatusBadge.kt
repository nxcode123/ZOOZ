package com.nxc.zooz.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.theme.ZoozErrorColor
import com.nxc.zooz.core.theme.ZoozSuccessColor
import com.nxc.zooz.core.theme.ZoozWarningColor

@Composable
fun StatusBadge(
    label: String,
    severity: BadgeSeverity,
    modifier: Modifier = Modifier
) {
    val dotColor: Color
    val containerColor: Color
    val contentColor: Color

    when (severity) {
        BadgeSeverity.SUCCESS -> {
            dotColor       = ZoozSuccessColor
            containerColor = ZoozSuccessColor.copy(alpha = 0.12f)
            contentColor   = ZoozSuccessColor
        }
        BadgeSeverity.WARNING -> {
            dotColor       = ZoozWarningColor
            containerColor = ZoozWarningColor.copy(alpha = 0.12f)
            contentColor   = ZoozWarningColor
        }
        BadgeSeverity.ERROR -> {
            dotColor       = ZoozErrorColor
            containerColor = ZoozErrorColor.copy(alpha = 0.12f)
            contentColor   = ZoozErrorColor
        }
        BadgeSeverity.INFO -> {
            dotColor       = MaterialTheme.colorScheme.secondary
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
            contentColor   = MaterialTheme.colorScheme.onSecondaryContainer
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Leading dot indicator
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )

        Text(
            text        = label.uppercase(),
            color       = contentColor,
            style       = MaterialTheme.typography.labelSmall,
            fontWeight  = FontWeight.Bold
        )
    }
}
