package com.nxc.zooz.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.core.theme.ZoozBrandFont

@Composable
fun ZoozBrandFooter(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 24.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(1.dp)
                .background(Color(0xFF22D3EE).copy(alpha = 0.35f))
        )
        Spacer(modifier = Modifier.height(10.dp))

        val footerText = buildAnnotatedString {
            withStyle(
                style = SpanStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = Color(0xFF7C8B9E)
                )
            ) {
                append("Kabeh Dulur")
            }
            withStyle(
                style = SpanStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = Color(0xFF475569)
                )
            ) {
                append(" | ")
            }
            withStyle(
                style = SpanStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            ) {
                append("All U Need")
            }
            withStyle(
                style = SpanStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = Color(0xFF475569)
                )
            ) {
                append(" | ")
            }
            withStyle(
                style = SpanStyle(
                    fontFamily = ZoozBrandFont,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFF94A3B8)
                )
            ) {
                append("NXC Dev")
            }
        }

        Text(
            text = footerText,
            maxLines = 1
        )
    }
}
