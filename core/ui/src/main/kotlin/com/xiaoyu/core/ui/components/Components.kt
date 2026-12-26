package com.xiaoyu.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaoyu.core.ui.theme.XiaoyuTokens

/** 小鱼的品牌标记：一大一小两只对话气泡，克制、只指向“聊天”。 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
) {
    val background = MaterialTheme.colorScheme.primary
    val foreground = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        drawRoundRect(
            color = background,
            cornerRadius = CornerRadius(s * 0.28f, s * 0.28f),
        )

        // 后面的小气泡
        val backLeft = s * 0.44f
        val backTop = s * 0.23f
        val backWidth = s * 0.38f
        val backHeight = s * 0.29f
        val backColor = foreground.copy(alpha = 0.55f)
        drawRoundRect(
            color = backColor,
            topLeft = Offset(backLeft, backTop),
            size = Size(backWidth, backHeight),
            cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
        )
        val backTail = Path().apply {
            moveTo(backLeft + backWidth * 0.58f, backTop + backHeight)
            lineTo(backLeft + backWidth * 0.84f, backTop + backHeight)
            lineTo(backLeft + backWidth * 0.80f, backTop + backHeight + s * 0.08f)
            close()
        }
        drawPath(backTail, backColor)

        // 前面的主气泡
        val left = s * 0.18f
        val top = s * 0.34f
        val width = s * 0.52f
        val height = s * 0.37f
        drawRoundRect(
            color = foreground,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
        )
        val tail = Path().apply {
            moveTo(left + width * 0.16f, top + height - s * 0.01f)
            lineTo(left + width * 0.38f, top + height - s * 0.01f)
            lineTo(left + width * 0.16f, top + height + s * 0.10f)
            close()
        }
        drawPath(tail, foreground)

        val dotY = top + height * 0.5f
        listOf(0.28f, 0.5f, 0.72f).forEach { fraction ->
            drawCircle(
                color = background,
                radius = s * 0.032f,
                center = Offset(left + width * fraction, dotY),
            )
        }
    }
}

/** 用标题首字 + 稳定配色生成头像，不依赖网络图片。 */
@Composable
fun Avatar(
    title: String,
    seed: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    isGroup: Boolean = false,
) {
    val palette = XiaoyuTokens.extraColors.avatarPalette
    val color = palette[(seed.hashCode() and 0x7fffffff) % palette.size]
    val initial = rememberInitial(title, isGroup)
    val fontSize = when {
        size >= 56.dp -> 22.sp
        size >= 44.dp -> 18.sp
        size >= 34.dp -> 14.sp
        else -> 12.sp
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun rememberInitial(title: String, isGroup: Boolean): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return if (isGroup) "群" else "友"
    val codePoint = trimmed.codePointAt(0)
    return String(Character.toChars(codePoint)).uppercase()
}

@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun FullScreenLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(size = 64.dp)
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text = text)
    }
}
