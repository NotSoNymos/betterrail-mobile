package dev.betterrail.mobile

import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Dot(tint: Color) {
    Box(Modifier.size(7.dp).background(tint, CircleShape))
}

@Composable
internal fun BadgeLetter(label: String, tint: Color) {
    Box(
        Modifier.size(38.dp).background(tint.copy(alpha = .12f), soft),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = tint, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun BrandMark(side: Int = 36) {
    Image(
        androidx.compose.ui.res.painterResource(R.drawable.rail),
        null,
        Modifier.size(side.dp).clip(soft),
    )
}

@Composable
internal fun Banner(title: String, sub: String) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF203347), Color(0xFF123831))))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val scale = 1.dp.toPx()
            for (row in 0..7) for (col in 0..9) {
                drawCircle(
                    mint.copy(alpha = .14f),
                    scale * .85f,
                    Offset(w - col * 14 * scale, row * 14 * scale),
                )
            }
            listOf(blue, mint, gold).forEachIndexed { i, tint ->
                val y = h * (.19f + i * .22f)
                val x = w * (.76f + i * .068f)
                val route =
                    Path().apply {
                        moveTo(x - w * .18f, h + scale)
                        cubicTo(x - w * .18f, y + h * .25f, x - w * .15f, y, x, y)
                        lineTo(w, y)
                    }
                drawPath(route, tint.copy(alpha = .7f), style = Stroke(1.75f * scale))
                drawCircle(Color(0xff173335), 6 * scale, Offset(x, y))
                drawCircle(tint, 4 * scale, Offset(x, y), style = Stroke(2 * scale))
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xff1a2c39),
                        .42f to Color(0xff1a2c39),
                        .77f to Color.Transparent,
                    )
                )
                .padding(20.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(16.dp))
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = mint, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(.7f))
        }
    }
}
