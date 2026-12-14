package dev.iris.box

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal val colors
    @Composable get() = MaterialTheme.colorScheme
internal val fonts
    @Composable get() = MaterialTheme.typography
internal val panelShape = RoundedCornerShape(28.dp)
internal val pagePadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp)

@Composable
internal fun IrisTheme(
    dark: Boolean,
    dynamic: Boolean = false,
    palette: Int = 0,
    content: @Composable () -> Unit,
) {
    val scheme =
        if (dynamic && Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(LocalContext.current)
            else dynamicLightColorScheme(LocalContext.current)
        } else remember(dark, palette) { tones(palette, dark) }
    @Composable
    fun blend(color: Color) = animateColorAsState(color, tween(280), label = "theme").value
    val animated =
        scheme.copy(
            primary = blend(scheme.primary),
            onPrimary = blend(scheme.onPrimary),
            primaryContainer = blend(scheme.primaryContainer),
            onPrimaryContainer = blend(scheme.onPrimaryContainer),
            background = blend(scheme.background),
            onBackground = blend(scheme.onBackground),
            surface = blend(scheme.surface),
            onSurface = blend(scheme.onSurface),
            onSurfaceVariant = blend(scheme.onSurfaceVariant),
            surfaceContainerLowest = blend(scheme.surfaceContainerLowest),
            surfaceContainer = blend(scheme.surfaceContainer),
            surfaceContainerLow = blend(scheme.surfaceContainerLow),
            tertiaryContainer = blend(scheme.tertiaryContainer),
        )
    MaterialTheme(
        colorScheme = animated,
        shapes =
            Shapes(
                medium = RoundedCornerShape(20.dp),
                large = panelShape,
                extraLarge = RoundedCornerShape(32.dp),
            ),
        content = content,
    )
}

@Composable
internal fun Glyph(
    id: Int,
    description: String? = null,
    tint: Color = LocalContentColor.current,
    size: Dp = 23.dp,
) = Icon(painterResource(id), description, Modifier.size(size), tint)

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = panelShape,
        colors =
            CardDefaults.cardColors(
                containerColor = colors.surfaceContainerLowest,
                contentColor = colors.onSurface,
            ),
        content = content,
    )
}

@Composable
internal fun FeatureMark(icon: Int) {
    Box(
        Modifier.fillMaxWidth()
            .height(98.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.horizontalGradient(listOf(colors.primaryContainer, colors.tertiaryContainer))
            )
    ) {
        RouteArt(Modifier.matchParentSize(), .6f)
        Box(
            Modifier.align(Alignment.CenterStart)
                .padding(start = 20.dp)
                .size(58.dp)
                .background(colors.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, tint = colors.primary, size = 30.dp)
        }
    }
}

@Composable
internal fun Badge(icon: Int, prominent: Boolean = false) {
    Box(
        Modifier.size(40.dp)
            .background(
                if (prominent) colors.primaryContainer else colors.surfaceContainer,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, tint = colors.primary, size = 22.dp)
    }
}

@Composable
internal fun OptionRow(
    icon: Int,
    label: String,
    detail: String,
    onClick: (() -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val action = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        action.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                label,
                style = fonts.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank())
                Text(detail, color = colors.onSurfaceVariant, style = fonts.bodySmall)
        }
        if (end != null) end()
        else if (onClick != null)
            Glyph(R.drawable.iris_chevron_right, tint = colors.onSurfaceVariant, size = 20.dp)
    }
}

@Composable
internal fun Section(text: String) {
    Text(
        text,
        Modifier.padding(start = 6.dp, top = 6.dp),
        fontWeight = FontWeight.Bold,
        style = fonts.titleSmall,
        color = colors.primary,
    )
}

@Composable
internal fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 6.dp),
        style = fonts.bodySmall,
        color = colors.onSurfaceVariant,
        lineHeight = 20.sp,
    )
}

@Composable
internal fun Confirm(
    title: String,
    body: String,
    action: String,
    dismiss: () -> Unit,
    run: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(body) },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
        confirmButton = {
            Button(
                onClick = {
                    dismiss()
                    run()
                }
            ) {
                Text(action)
            }
        },
    )
}
