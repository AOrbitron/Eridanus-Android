package com.eridanus.assistant.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class EridanusColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val tile: Color,
    val border: Color,
    val borderHi: Color,
    val ink: Color,
    val muted: Color,
    val solid: Color,
    val solidFg: Color,
    val ok: Color,
    val okSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val err: Color,
    val errSoft: Color,
    val qqBg: Color,
    val qqPanel: Color,
    val qqBubble: Color,
    val qqSelf: Color,
    val qqBorder: Color,
    val qqMuted: Color,
    val qqBlueSoft: Color
)

private val LightEridanusColors = EridanusColors(
    isDark = false,
    bg = Color(0xFFF3F3F5),
    card = Color(0xFFFFFFFF),
    tile = Color(0xFFF2F2F5),
    border = Color(0x1A121316),
    borderHi = Color(0x47121316),
    ink = Color(0xFF111216),
    muted = Color(0xFF555861),
    solid = Color(0xFF141519),
    solidFg = Color(0xFFFFFFFF),
    ok = Color(0xFF12B76A),
    okSoft = Color(0x2412B76A),
    warn = Color(0xFFD97706),
    warnSoft = Color(0x24D97706),
    err = Color(0xFFDC2626),
    errSoft = Color(0x22DC2626),
    qqBg = Color(0xFFF5F6F7),
    qqPanel = Color(0xFFFFFFFF),
    qqBubble = Color(0xFFFFFFFF),
    qqSelf = Color(0xFF0099FF),
    qqBorder = Color(0xFFE5E7EB),
    qqMuted = Color(0xFF7B818C),
    qqBlueSoft = Color(0x220099FF)
)

private val DarkEridanusColors = EridanusColors(
    isDark = true,
    bg = Color(0xFF07080D),
    card = Color(0xFF171A21),
    tile = Color(0xFF1E222B),
    border = Color(0x1AFFFFFF),
    borderHi = Color(0x40FFFFFF),
    ink = Color(0xFFF3F5FA),
    muted = Color(0xFF939DB2),
    solid = Color(0xFFF3F5FA),
    solidFg = Color(0xFF101218),
    ok = Color(0xFF32D583),
    okSoft = Color(0x2932D583),
    warn = Color(0xFFFBBF24),
    warnSoft = Color(0x29FBBF24),
    err = Color(0xFFF87171),
    errSoft = Color(0x29F87171),
    qqBg = Color(0xFF111113),
    qqPanel = Color(0xFF18181B),
    qqBubble = Color(0xFF26262A),
    qqSelf = Color(0xFF0066CC),
    qqBorder = Color(0xFF2A2A2E),
    qqMuted = Color(0xFF8E8E93),
    qqBlueSoft = Color(0x2B0099FF)
)

val LocalEridanusColors = staticCompositionLocalOf { LightEridanusColors }

val EridanusColorsCurrent: EridanusColors
    @Composable get() = LocalEridanusColors.current

@Composable
fun EridanusTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkEridanusColors else LightEridanusColors
    val m3Scheme = if (useDark) {
        darkColorScheme(
            primary = palette.solid,
            onPrimary = palette.solidFg,
            primaryContainer = palette.tile,
            onPrimaryContainer = palette.ink,
            secondary = palette.qqSelf,
            onSecondary = Color.White,
            secondaryContainer = palette.tile,
            onSecondaryContainer = palette.ink,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.tile,
            onSurfaceVariant = palette.muted,
            outline = palette.borderHi,
            error = palette.err,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = palette.solid,
            onPrimary = palette.solidFg,
            primaryContainer = palette.tile,
            onPrimaryContainer = palette.ink,
            secondary = palette.qqSelf,
            onSecondary = Color.White,
            secondaryContainer = palette.tile,
            onSecondaryContainer = palette.ink,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.tile,
            onSurfaceVariant = palette.muted,
            outline = palette.borderHi,
            error = palette.err,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalEridanusColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}

@Composable
fun EridanusCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalEridanusColors.current
    if (onClick != null) {
        Surface(
            modifier = modifier,
            onClick = onClick,
            shape = RoundedCornerShape(cornerRadius),
            color = c.card,
            border = BorderStroke(1.dp, c.border),
            shadowElevation = if (c.isDark) 0.dp else 1.dp
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(cornerRadius),
            color = c.card,
            border = BorderStroke(1.dp, c.border),
            shadowElevation = if (c.isDark) 0.dp else 1.dp
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun EridanusTile(
    modifier: Modifier = Modifier,
    padding: Dp = 12.dp,
    cornerRadius: Dp = 12.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalEridanusColors.current
    if (onClick != null) {
        Surface(
            modifier = modifier,
            onClick = onClick,
            shape = RoundedCornerShape(cornerRadius),
            color = c.tile,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(cornerRadius),
            color = c.tile,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    dotColor: Color? = null,
    bgColor: Color? = null,
    fgColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val c = LocalEridanusColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor ?: c.tile)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = fgColor ?: c.ink,
            maxLines = 1
        )
    }
}

@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
) {
    val c = LocalEridanusColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.solid,
            contentColor = c.solidFg
        ),
        contentPadding = contentPadding
    ) {
        Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun GhostPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
) {
    val c = LocalEridanusColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, c.borderHi),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = textColor ?: c.ink
        ),
        contentPadding = contentPadding
    ) {
        Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val c = LocalEridanusColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.ink
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = c.muted
                )
            }
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

@Composable
fun EmptyPlaceholder(
    text: String,
    modifier: Modifier = Modifier
) {
    val c = LocalEridanusColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, fontSize = 13.sp, color = c.muted)
    }
}
