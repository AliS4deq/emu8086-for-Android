package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Classic Windows 3D raised bevel border (1dp white top/left, 1dp dark shadow + inner shadow bottom/right).
 */
fun Modifier.winBevelRaised(
    outerDark: Color = Emu8086Colors.BevelDarkShadow,
    innerShadow: Color = Emu8086Colors.BevelShadow,
    highlight: Color = Emu8086Colors.BevelLight
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val stroke = 1.dp.toPx()

    // Outer top & left highlight
    drawLine(highlight, Offset(0f, stroke / 2f), Offset(w, stroke / 2f), stroke)
    drawLine(highlight, Offset(stroke / 2f, 0f), Offset(stroke / 2f, h), stroke)

    // Inner bottom & right shadow
    drawLine(innerShadow, Offset(stroke, h - stroke * 1.5f), Offset(w - stroke, h - stroke * 1.5f), stroke)
    drawLine(innerShadow, Offset(w - stroke * 1.5f, stroke), Offset(w - stroke * 1.5f, h - stroke), stroke)

    // Outer bottom & right dark shadow
    drawLine(outerDark, Offset(0f, h - stroke / 2f), Offset(w, h - stroke / 2f), stroke)
    drawLine(outerDark, Offset(w - stroke / 2f, 0f), Offset(w - stroke / 2f, h), stroke)
}

/**
 * Classic Windows 3D sunken bevel border (dark top/left, white bottom/right) for editor/list wells.
 */
fun Modifier.winBevelSunken(
    outerShadow: Color = Emu8086Colors.BevelShadow,
    innerDark: Color = Emu8086Colors.BevelDarkShadow,
    highlight: Color = Emu8086Colors.BevelLight
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val stroke = 1.dp.toPx()

    // Outer top & left shadow
    drawLine(outerShadow, Offset(0f, stroke / 2f), Offset(w, stroke / 2f), stroke)
    drawLine(outerShadow, Offset(stroke / 2f, 0f), Offset(stroke / 2f, h), stroke)

    // Inner top & left dark shadow
    drawLine(innerDark, Offset(stroke, stroke * 1.5f), Offset(w - stroke, stroke * 1.5f), stroke)
    drawLine(innerDark, Offset(stroke * 1.5f, stroke), Offset(stroke * 1.5f, h - stroke), stroke)

    // Bottom & right highlight
    drawLine(highlight, Offset(0f, h - stroke / 2f), Offset(w, h - stroke / 2f), stroke)
    drawLine(highlight, Offset(w - stroke / 2f, 0f), Offset(w - stroke / 2f, h), stroke)
}

/**
 * Thin 1dp classic etched separator border.
 */
fun Modifier.winThinBorder(color: Color = Emu8086Colors.BevelShadow): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val stroke = 1.dp.toPx()
    drawLine(color, Offset(0f, 0f), Offset(w, 0f), stroke)
    drawLine(color, Offset(0f, h), Offset(w, h), stroke)
    drawLine(color, Offset(0f, 0f), Offset(0f, h), stroke)
    drawLine(color, Offset(w, 0f), Offset(w, h), stroke)
}

/**
 * Light classic status bar backdrop (#FFFFFF) matching emu8086 4.08's white window title bar
 * so dark system icons (clock, Wi-Fi, battery) remain razor-sharp on all devices.
 */
@Composable
fun WinLightStatusBarBackdrop() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Emu8086Colors.DesktopTitleBarBg)
            .statusBarsPadding()
    )
}

/**
 * Classic light Windows desktop window title bar matching emu8086 4.08 Reference Images 1 & 2.
 */
@Composable
fun WinDesktopTitleBar(
    title: String,
    modifier: Modifier = Modifier,
    leadingBadge: (@Composable () -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    redCloseButton: Boolean = false,
    compact: Boolean = false,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.DesktopTitleBarBg)
                .padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingBadge != null) {
                leadingBadge()
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = title,
                color = Emu8086Colors.TextPrimary,
                fontFamily = EmuUiFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = if (compact) 11.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingContent != null) {
                trailingContent()
            }
            if (onClose != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .testTag("close_${title.lowercase().replace(' ', '_')}")
                        .size(width = if (redCloseButton) 22.dp else 24.dp, height = if (compact) 18.dp else 20.dp)
                        .background(
                            if (redCloseButton) Emu8086Colors.CloseButtonRed else Emu8086Colors.DesktopTitleBarBg
                        )
                        .then(if (redCloseButton) Modifier.winBevelRaised() else Modifier)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close $title",
                        tint = if (redCloseButton) Emu8086Colors.SurfaceWhite else Emu8086Colors.TextPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Emu8086Colors.DesktopTitleBarBorder)
        )
    }
}

/**
 * Classic Windows sub-window title bar supporting both light emu8086 4.08 chrome (default for
 * desktop parity) and classic blue gradient style.
 */
@Composable
fun WinClassicTitleBar(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leadingBadge: (@Composable () -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    redCloseButton: Boolean = false,
    lightChrome: Boolean = true,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    if (lightChrome) {
        WinDesktopTitleBar(
            title = title,
            modifier = modifier,
            leadingBadge = leadingBadge ?: icon?.let { ic ->
                {
                    Icon(
                        imageVector = ic,
                        contentDescription = null,
                        tint = Emu8086Colors.TitleBarStart,
                        modifier = Modifier.size(14.dp)
                    )
                }
            },
            onClose = onClose,
            redCloseButton = redCloseButton,
            compact = true,
            trailingContent = trailingContent
        )
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Emu8086Colors.TitleBarStart, Emu8086Colors.TitleBarEnd)
                    )
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingBadge != null) {
                leadingBadge()
                Spacer(modifier = Modifier.width(5.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Emu8086Colors.TitleBarText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = title,
                color = Emu8086Colors.TitleBarText,
                fontFamily = EmuUiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingContent != null) {
                trailingContent()
            }
            if (onClose != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .testTag("close_${title.lowercase().replace(' ', '_')}")
                        .size(22.dp)
                        .background(if (redCloseButton) Emu8086Colors.CloseButtonRed else Emu8086Colors.ButtonFace)
                        .winBevelRaised()
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close $title",
                        tint = if (redCloseButton) Emu8086Colors.SurfaceWhite else Emu8086Colors.TextPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Classic emu8086 icon-stacked-ABOVE-lowercase-label toolbar button (Reference Images 1 & 2).
 */
@Composable
fun WinToolbarIconButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Emu8086Colors.TextPrimary,
    enabled: Boolean = true,
    active: Boolean = false,
    raised: Boolean = false,
    hasDropdown: Boolean = false,
    compact: Boolean = false,
    tag: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val sunken = active || (isPressed && enabled)

    Row(
        modifier = modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minWidth = if (compact) 44.dp else 52.dp, minHeight = if (compact) 36.dp else 44.dp)
            .background(
                when {
                    sunken -> Emu8086Colors.ButtonPressed
                    raised -> Emu8086Colors.DesktopToolbarBg
                    else -> Color.Transparent
                }
            )
            .composed {
                when {
                    sunken -> winBevelSunken()
                    raised -> winBevelRaised()
                    else -> this
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            )
            .padding(
                horizontal = if (compact) 5.dp else 7.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) iconTint else Emu8086Colors.BevelShadow,
                modifier = Modifier.size(if (compact) 16.dp else 18.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                color = if (enabled) Emu8086Colors.TextPrimary else Emu8086Colors.BevelShadow,
                fontFamily = EmuUiFontFamily,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (compact) 10.sp else 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        if (hasDropdown) {
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = if (enabled) Emu8086Colors.TextPrimary else Emu8086Colors.BevelShadow,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

/**
 * Classic Windows etched GroupBox with embedded title label sitting in the top-left border line
 * (matching the `registers` frame in Reference Image 2).
 */
@Composable
fun WinClassicGroupBox(
    title: String,
    modifier: Modifier = Modifier,
    bgColor: Color = Emu8086Colors.DesktopToolbarBg,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = modifier.background(bgColor)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    val w = size.width
                    val h = size.height
                    // Subtle etched outer/inner classic Windows group frame
                    drawLine(Emu8086Colors.GroupBoxBorder, Offset(0f, stroke / 2f), Offset(w, stroke / 2f), stroke)
                    drawLine(Emu8086Colors.GroupBoxBorder, Offset(stroke / 2f, 0f), Offset(stroke / 2f, h), stroke)
                    drawLine(Emu8086Colors.GroupBoxBorder, Offset(0f, h - stroke / 2f), Offset(w, h - stroke / 2f), stroke)
                    drawLine(Emu8086Colors.GroupBoxBorder, Offset(w - stroke / 2f, 0f), Offset(w - stroke / 2f, h), stroke)
                }
                .padding(top = 8.dp, start = 4.dp, end = 4.dp, bottom = 4.dp),
            content = content
        )
        Text(
            text = title,
            fontFamily = EmuUiFontFamily,
            fontSize = 11.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier
                .padding(start = 8.dp)
                .background(bgColor)
                .padding(horizontal = 3.dp)
        )
    }
}

/**
 * Classic Windows 3D beveled button with depressed press state.
 */
@Composable
fun WinClassicButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Emu8086Colors.TitleBarStart,
    iconContentDescription: String? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    minHeight: Dp = 32.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    tag: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val sunken = active || (isPressed && enabled)

    Row(
        modifier = modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .defaultMinSize(minHeight = minHeight)
            .background(if (sunken) Emu8086Colors.ButtonPressed else Emu8086Colors.DesktopToolbarBg)
            .composed { if (sunken) winBevelSunken() else winBevelRaised() }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = iconContentDescription,
                tint = if (enabled) iconTint else Emu8086Colors.BevelShadow,
                modifier = Modifier.size(15.dp)
            )
            if (text.isNotEmpty()) {
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
        if (text.isNotEmpty()) {
            Text(
                text = text,
                color = if (enabled) Emu8086Colors.TextPrimary else Emu8086Colors.BevelShadow,
                fontFamily = EmuUiFontFamily,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WinVerticalDivider(height: Dp = 28.dp) {
    Row(modifier = Modifier.padding(horizontal = 3.dp)) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(height)
                .background(Emu8086Colors.BevelShadow)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(height)
                .background(Emu8086Colors.BevelLight)
        )
    }
}

/**
 * Horizontally scrollable classic toolbar row with subtle edge fade and clickable
 * chevron indicators when off-screen buttons exist on narrow landscape screens.
 */
@Composable
fun WinScrollableToolbarRow(
    modifier: Modifier = Modifier,
    showScrollCues: Boolean = false,
    horizontalSpacing: Dp = 2.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable RowScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            content = content
        )

        if (showScrollCues && scrollState.canScrollBackward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(22.dp)
                    .height(34.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Emu8086Colors.DesktopToolbarBg,
                                Emu8086Colors.DesktopToolbarBg.copy(alpha = 0.85f),
                                Color.Transparent
                            )
                        )
                    )
                    .clickable {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value - 220).coerceAtLeast(0))
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = "Scroll toolbar left",
                    tint = Emu8086Colors.TitleBarStart,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (showScrollCues && scrollState.canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(22.dp)
                    .height(34.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Emu8086Colors.DesktopToolbarBg.copy(alpha = 0.85f),
                                Emu8086Colors.DesktopToolbarBg
                            )
                        )
                    )
                    .clickable {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value + 220).coerceAtMost(scrollState.maxValue))
                        }
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Scroll toolbar right",
                    tint = Emu8086Colors.TitleBarStart,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Classic desktop emu8086 vertical scrollbar track with arrow endcaps and live thumb tracking.
 */
@Composable
fun WinClassicVerticalScrollbar(
    fraction: Float,
    modifier: Modifier = Modifier,
    trackWidth: Dp = 12.dp
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .width(trackWidth)
            .background(Emu8086Colors.ScrollbarTrack)
            .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(Emu8086Colors.DesktopToolbarBg)
                .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▲",
                fontSize = 6.sp,
                color = Emu8086Colors.TextSecondary,
                lineHeight = 7.sp
            )
        }
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(1.dp)
        ) {
            val thumbHeight = (maxHeight * 0.24f).coerceIn(18.dp, 48.dp)
            val travel = (maxHeight - thumbHeight).coerceAtLeast(0.dp)
            Box(
                modifier = Modifier
                    .padding(top = travel * clamped)
                    .fillMaxWidth()
                    .height(thumbHeight)
                    .background(Emu8086Colors.ScrollbarThumb)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(Emu8086Colors.DesktopToolbarBg)
                .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▼",
                fontSize = 6.sp,
                color = Emu8086Colors.TextSecondary,
                lineHeight = 7.sp
            )
        }
    }
}

/**
 * Classic desktop emu8086 horizontal scrollbar track with arrow endcaps and live thumb tracking.
 */
@Composable
fun WinClassicHorizontalScrollbar(
    fraction: Float,
    modifier: Modifier = Modifier,
    trackHeight: Dp = 12.dp
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Row(
        modifier = modifier
            .height(trackHeight)
            .background(Emu8086Colors.ScrollbarTrack)
            .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(trackHeight)
                .background(Emu8086Colors.DesktopToolbarBg)
                .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "◄",
                fontSize = 6.sp,
                color = Emu8086Colors.TextSecondary,
                lineHeight = 7.sp
            )
        }
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(trackHeight)
                .padding(1.dp)
        ) {
            val thumbWidth = (maxWidth * 0.35f).coerceIn(32.dp, 180.dp)
            val travel = (maxWidth - thumbWidth).coerceAtLeast(0.dp)
            Box(
                modifier = Modifier
                    .padding(start = travel * clamped)
                    .width(thumbWidth)
                    .height(trackHeight - 2.dp)
                    .background(Emu8086Colors.ScrollbarThumb)
            )
        }
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(trackHeight)
                .background(Emu8086Colors.DesktopToolbarBg)
                .winThinBorder(Emu8086Colors.DesktopTitleBarBorder),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "►",
                fontSize = 6.sp,
                color = Emu8086Colors.TextSecondary,
                lineHeight = 7.sp
            )
        }
    }
}

/**
 * Prominent classic unified framed "back to editor" + vivid red "X" close cap control
 * for the Emulator title bar on both tablets and phones.
 * Tapping anywhere on either segment returns immediately to the Code Editor.
 */
@Composable
fun WinReturnToEditorButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val controlHeight = if (compact) 28.dp else 30.dp
    val redCapWidth = if (compact) 32.dp else 34.dp

    Row(
        modifier = modifier
            .testTag("debug_back_editor")
            .height(controlHeight)
            .background(if (isPressed) Emu8086Colors.ButtonPressed else Emu8086Colors.DesktopToolbarBg)
            .composed { if (isPressed) winBevelSunken() else winBevelRaised() }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            )
            .padding(1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .height(controlHeight - 2.dp)
                .padding(horizontal = if (compact) 8.dp else 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "back to editor",
                color = Emu8086Colors.CloseCapRedPressed,
                fontFamily = EmuUiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 11.sp else 12.sp,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(controlHeight - 2.dp)
                .background(Emu8086Colors.BevelShadow)
        )
        Box(
            modifier = Modifier
                .testTag("debug_close_x")
                .width(redCapWidth)
                .height(controlHeight - 2.dp)
                .background(if (isPressed) Emu8086Colors.CloseCapRedPressed else Emu8086Colors.CloseCapRed)
                .composed { if (isPressed) winBevelSunken() else winBevelRaised() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Back to editor",
                tint = Emu8086Colors.SurfaceWhite,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}


