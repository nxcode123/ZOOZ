package com.nxc.zooz.settings.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.theme.ZoozBrandFont

@Composable
fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontFamily = ZoozBrandFont,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF22D3EE),
        modifier = modifier.padding(vertical = 4.dp)
    )
}
