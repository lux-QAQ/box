package dev.iris.box

import android.os.Build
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

private val day =
    lightColorScheme(
        primary = Color(0xff006D5B),
        onPrimary = Color.White,
        primaryContainer = Color(0xffCCF3E4),
        onPrimaryContainer = Color(0xff07463B),
        secondary = Color(0xff3F6962),
        secondaryContainer = Color(0xffD9F1E8),
        onSecondaryContainer = Color(0xff115346),
        onSecondary = Color.White,
        background = Color(0xffF3F6F4),
        surface = Color(0xffFCFEFC),
        onBackground = Color(0xff142622),
        onSurface = Color(0xff142622),
        onSurfaceVariant = Color(0xff586D67),
        outline = Color(0xff789089),
        outlineVariant = Color(0xffDFE9E4),
        surfaceContainerLowest = Color.White,
        surfaceContainer = Color(0xffEDF3EF),
        surfaceContainerHigh = Color(0xffE4EEE9),
        surfaceContainerHighest = Color(0xffDEE9E4),
        surfaceVariant = Color(0xffEDF4F0),
        surfaceTint = Color(0xff006D5B),
        inverseSurface = Color(0xff193431),
    )
private val night =
    darkColorScheme(
        primary = Color(0xff8CE1C6),
        onPrimary = Color(0xff00382E),
        primaryContainer = Color(0xff164E43),
        onPrimaryContainer = Color(0xffA6F3D8),
        secondary = Color(0xffB0CDC3),
        secondaryContainer = Color(0xff26483F),
        onSecondaryContainer = Color(0xffB7F6DD),
        background = Color(0xff0D1514),
        surface = Color(0xff131F1D),
        onBackground = Color(0xffE3EFEA),
        onSurface = Color(0xffE3EFEA),
        onSurfaceVariant = Color(0xffADBFBA),
        outline = Color(0xff75958C),
        outlineVariant = Color(0xff2E403B),
        surfaceContainerLowest = Color(0xff182522),
        surfaceContainer = Color(0xff20302C),
        surfaceContainerHigh = Color(0xff243B35),
        surfaceContainerHighest = Color(0xff304840),
        surfaceVariant = Color(0xff263832),
        surfaceTint = Color(0xff8CE1C6),
    )
internal val colors
    @Composable get() = MaterialTheme.colorScheme
internal val fonts
    @Composable get() = MaterialTheme.typography
internal val panelShape = RoundedCornerShape(26.dp)
internal val pagePadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp)

@Composable
internal fun IrisTheme(dark: Boolean, dynamic: Boolean = false, content: @Composable () -> Unit) {
    val palette =
        if (dynamic && Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(LocalContext.current)
            else dynamicLightColorScheme(LocalContext.current)
        } else if (dark) night else day
    MaterialTheme(colorScheme = palette, content = content)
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
internal fun Badge(icon: Int, prominent: Boolean = false) {
    Box(
        Modifier.size(44.dp)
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
        action.fillMaxWidth().heightIn(min = 74.dp).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                label,
                style = fonts.titleMedium,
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
        style = fonts.labelLarge,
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
