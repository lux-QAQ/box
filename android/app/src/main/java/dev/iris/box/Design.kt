package dev.iris.box

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
    palette: Int = defaultPalette,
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
            secondaryContainer = blend(scheme.secondaryContainer),
            onSecondaryContainer = blend(scheme.onSecondaryContainer),
            surfaceContainerHigh = blend(scheme.surfaceContainerHigh),
            surfaceContainerHighest = blend(scheme.surfaceContainerHighest),
            tertiary = blend(scheme.tertiary),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SummaryCard(
    label: String,
    value: String,
    tag: String,
    icon: Int,
    onTag: (() -> Unit)? = null,
    footer: @Composable () -> Unit,
) {
    val ink = colors.onPrimaryContainer
    val wash = colors.primary
    val mint = lerp(colors.primaryContainer, colors.surface, .24f)
    val sage = lerp(colors.secondaryContainer, colors.surfaceContainerHigh, .63f)
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(46.dp))
            .drawWithCache {
                val gradient =
                    Brush.linearGradient(
                        listOf(mint, sage),
                        end = Offset(size.width, size.height * .66f),
                    )
                val radius = size.width.coerceAtMost(400.dp.toPx()) * .168f
                onDrawBehind {
                    drawRect(gradient)
                    drawCircle(
                        wash.copy(.066f),
                        radius,
                        Offset(size.width - radius * .58f, radius * .38f),
                    )
                    drawCircle(
                        wash.copy(.038f),
                        radius * .91f,
                        Offset(size.width + radius * .13f, radius * 1.45f),
                    )
                }
            }
            .padding(horizontal = 24.dp, vertical = 23.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.align(Alignment.CenterVertically)) {
                    Text(label, style = fonts.bodyMedium)
                    AnimatedContent(value, label = "summary") {
                        Text(
                            it,
                            style = fonts.displaySmall,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-1).sp,
                        )
                    }
                }
                val action =
                    if (onTag == null) Modifier
                    else
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = "服务详情",
                            onClick = onTag,
                        )
                Box(
                    Modifier.align(Alignment.CenterVertically)
                        .clip(CircleShape)
                        .then(action)
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.background(colors.surface.copy(.74f), CircleShape)
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Glyph(icon, size = 18.dp)
                        Text(tag, style = fonts.labelLarge)
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                footer()
            }
        }
    }
}

@Composable
internal fun Stat(icon: Int, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Glyph(icon, size = 19.dp)
        Text(value, style = fonts.bodyMedium)
    }
}

@Composable
internal fun MainAction(label: String, icon: Int, enabled: Boolean = true, click: () -> Unit) {
    Button(
        onClick = click,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp, pressedElevation = 0.dp),
    ) {
        Glyph(icon, size = 21.dp)
        Spacer(Modifier.width(9.dp))
        Text(label, style = fonts.titleMedium)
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
        Glyph(icon, tint = colors.primary)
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

@Composable
internal fun ModeChoice(s: IrisState, choose: (Boolean) -> Unit) {
    val tun = s.mode == "tun"
    ChoiceRow(
        listOf("TProxy", "TUN"),
        if (tun) 1 else 0,
        !s.locked && !s.external && !s.module.running,
    ) {
        if ((it == 1) != tun) choose(it == 1)
    }
}

@Composable
internal fun ChoiceRow(
    options: List<String>,
    selected: Int,
    enabled: Boolean,
    change: (Int) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .alpha(if (enabled) 1f else .7f)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .padding(4.dp)
    ) {
        val width = maxWidth / options.size
        val left by
            animateDpAsState(
                width * selected,
                spring(dampingRatio = .85f, stiffness = 460f),
                label = "selection",
            )
        Box(
            Modifier.offset(x = left)
                .width(width)
                .height(44.dp)
                .background(colors.surfaceContainerLowest, CircleShape)
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier.weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = index == selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { change(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (index == selected) colors.primary else colors.onSurfaceVariant,
                        style = fonts.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
