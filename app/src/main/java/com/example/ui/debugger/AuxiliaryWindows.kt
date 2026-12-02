package com.example.ui.debugger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.core8086.ConsoleInputRequest
import com.example.core8086.CpuStateSnapshot
import com.example.core8086.Disassembler8086
import com.example.core8086.DosConsoleSnapshot
import com.example.core8086.LexicalFlagAnalyser
import com.example.ui.ConsolePalette
import com.example.ui.LiveVariableItem
import com.example.ui.StackWordRow
import com.example.ui.VarDisplayFormat
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicButton
import com.example.ui.theme.WinClassicTitleBar
import com.example.ui.theme.winBevelRaised
import com.example.ui.theme.winBevelSunken
import com.example.ui.theme.winThinBorder
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Draggable classic Windows XP floating sub-window for Tablet overlay tools.
 */
@Composable
fun DraggableFloatingWindow(
    title: String,
    initialX: Float,
    initialY: Float,
    width: Dp,
    height: Dp,
    zIndex: Float,
    onBringToFront: () -> Unit,
    onClose: () -> Unit,
    leadingBadge: (@Composable () -> Unit)? = null,
    redCloseButton: Boolean = false,
    lightChrome: Boolean = true,
    headerExtra: (@Composable () -> Unit)? = null,
    maxContainerWidth: Dp? = null,
    maxContainerHeight: Dp? = null,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val effectiveWidth = if (maxContainerWidth != null) {
        minOf(width, (maxContainerWidth - 6.dp).coerceAtLeast(116.dp))
    } else {
        width
    }
    val effectiveHeight = if (maxContainerHeight != null) {
        minOf(height, (maxContainerHeight - 4.dp).coerceAtLeast(120.dp))
    } else {
        height
    }
    val maxOffsetX = if (maxContainerWidth != null) {
        with(density) { (maxContainerWidth - effectiveWidth).coerceAtLeast(0.dp).toPx() }
    } else {
        Float.MAX_VALUE
    }
    val maxOffsetY = if (maxContainerHeight != null) {
        with(density) { (maxContainerHeight - effectiveHeight).coerceAtLeast(0.dp).toPx() }
    } else {
        Float.MAX_VALUE
    }

    var offsetX by remember { mutableFloatStateOf(initialX) }
    var offsetY by remember { mutableFloatStateOf(initialY) }

    val clampedX = offsetX.coerceIn(0f, maxOffsetX)
    val clampedY = offsetY.coerceIn(0f, maxOffsetY)

    Column(
        modifier = Modifier
            .zIndex(zIndex)
            .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
            .width(effectiveWidth)
            .height(effectiveHeight)
            .background(Emu8086Colors.DesktopToolbarBg)
            .winBevelRaised()
            .clickable(onClick = onBringToFront)
            .padding(2.dp)
    ) {
        WinClassicTitleBar(
            title = title,
            leadingBadge = leadingBadge,
            onClose = onClose,
            redCloseButton = redCloseButton,
            lightChrome = lightChrome,
            trailingContent = { headerExtra?.invoke() },
            modifier = Modifier.pointerInput(maxOffsetX, maxOffsetY) {
                detectDragGestures(
                    onDragStart = { onBringToFront() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX.coerceIn(0f, maxOffsetX) + dragAmount.x).coerceIn(0f, maxOffsetX)
                        offsetY = (offsetY.coerceIn(0f, maxOffsetY) + dragAmount.y).coerceIn(0f, maxOffsetY)
                    }
                )
            }
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

/**
 * Classic [F] icon badge for the "lexical flag analyser" title bar.
 */
@Composable
fun FlagAnalyserTitleBadge() {
    Box(
        modifier = Modifier
            .size(16.dp)
            .background(Emu8086Colors.SurfaceWhite)
            .winThinBorder(Emu8086Colors.BevelDarkShadow),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "F",
            fontFamily = EmuMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = Emu8086Colors.FlagZeroBlue
        )
    }
}

/**
 * Exact Classic emu8086 Vertical Flags Window:
 * Top-to-bottom order: CF, ZF, SF, OF, PF, AF, IF, DF.
 * Each row has a left label and a right classic Windows sunken ComboBox ([ 0 ▼ ] / [ 1 ▼ ])
 * with 0 in bold Blue (#0000FF) and 1 in bold Red (#CC0000), plus a bottom "analyse" button.
 */
@Composable
fun FlagsPanel(
    regs: CpuStateSnapshot,
    onSetFlag: (String, Boolean) -> Unit,
    onToggleAnalyser: () -> Unit,
    isAnalyserOpen: Boolean,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    onClose: (() -> Unit)? = null,
    compactPhone: Boolean = false,
    shortLandscape: Boolean = false
) {
    val flagsList = listOf(
        "CF" to regs.cf,
        "ZF" to regs.zf,
        "SF" to regs.sf,
        "OF" to regs.of,
        "PF" to regs.pf,
        "AF" to regs.af,
        "IF" to regs.intf,
        "DF" to regs.df
    )

    Column(
        modifier = modifier
            .background(Emu8086Colors.DesktopToolbarBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(2.dp) else Modifier.padding(2.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(title = "flags", redCloseButton = true, onClose = onClose)
        }
        // Always keep the 8 flag rows scrollable and PIN the bottom 'analyse' button outside the scroll area
        // so 'analyse' is NEVER clipped or pushed off-screen on short landscape phones or tablets.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (shortLandscape) 4.dp else 6.dp, vertical = if (shortLandscape) 2.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (shortLandscape) 2.dp else 4.dp)
        ) {
            for ((code, isSet) in flagsList) {
                FlagComboRow(
                    flagCode = code,
                    isSet = isSet,
                    onSelectValue = { newValue -> onSetFlag(code, newValue) },
                    compactPhone = compactPhone && !shortLandscape
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (shortLandscape) 4.dp else 5.dp, vertical = 3.dp)
        ) {
            WinClassicButton(
                text = "analyse",
                active = isAnalyserOpen,
                onClick = onToggleAnalyser,
                minHeight = if (shortLandscape) 24.dp else 28.dp,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.fillMaxWidth(),
                tag = "flags_analyse_button"
            )
        }
    }
}

@Composable
private fun FlagComboRow(
    flagCode: String,
    isSet: Boolean,
    onSelectValue: (Boolean) -> Unit,
    compactPhone: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val boxHeight = if (compactPhone) 30.dp else 24.dp
    val boxWidth = if (compactPhone) 86.dp else 68.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = flagCode,
            fontFamily = EmuMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (compactPhone) 13.sp else 12.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier.width(if (compactPhone) 32.dp else 26.dp)
        )

        Box {
            // Classic Windows sunken ComboBox [ 0 ▼ ] / [ 1 ▼ ]
            Row(
                modifier = Modifier
                    .testTag("flag_${flagCode.lowercase()}")
                    .width(boxWidth)
                    .height(boxHeight)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .clickable { expanded = true }
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSet) "1" else "0",
                    fontFamily = EmuMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (isSet) Emu8086Colors.FlagOneRed else Emu8086Colors.FlagZeroBlue,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(width = 18.dp, height = 20.dp)
                        .background(Emu8086Colors.ButtonFace)
                        .winBevelRaised(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Select $flagCode value",
                        tint = Emu8086Colors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .width(72.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winThinBorder(Emu8086Colors.BevelDarkShadow)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "0",
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Emu8086Colors.FlagZeroBlue,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectValue(false)
                    },
                    modifier = Modifier
                        .testTag("flag_${flagCode.lowercase()}_opt_0")
                        .height(34.dp)
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "1",
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Emu8086Colors.FlagOneRed,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectValue(true)
                    },
                    modifier = Modifier
                        .testTag("flag_${flagCode.lowercase()}_opt_1")
                        .height(34.dp)
                )
            }
        }
    }
}

/**
 * Exact Classic emu8086 "lexical flag analyser" panel.
 * Updates live in real time on every CPU step, reset, or manual flag change.
 */
@Composable
fun LexicalFlagAnalyserPanel(
    regs: CpuStateSnapshot,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    onClose: (() -> Unit)? = null,
    compactPhone: Boolean = false
) {
    val analysisText = remember(regs.flags) { LexicalFlagAnalyser.formatFullText(regs) }

    Column(
        modifier = modifier
            .testTag("lexical_flag_analyser_panel")
            .background(Emu8086Colors.DesktopToolbarBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(2.dp) else Modifier.padding(2.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(
                title = "lexical flag analyser",
                leadingBadge = { FlagAnalyserTitleBadge() },
                onClose = onClose
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(horizontal = if (compactPhone) 6.dp else 8.dp, vertical = if (compactPhone) 5.dp else 6.dp)
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
        ) {
            Text(
                text = analysisText,
                fontFamily = EmuMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compactPhone) 10.5.sp else 11.5.sp,
                lineHeight = if (compactPhone) 14.sp else 15.5.sp,
                color = Emu8086Colors.TextPrimary,
                softWrap = false,
                modifier = Modifier.testTag("lexical_flag_analyser_text")
            )
        }
    }
}

/**
 * Stack Window: Live 16-bit word view centered on SS:SP with top-of-stack indicator.
 */
@Composable
fun StackPanel(
    ss: Int,
    sp: Int,
    rows: List<StackWordRow>,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    Column(
        modifier = modifier
            .background(Emu8086Colors.WindowBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(3.dp) else Modifier.padding(4.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(title = "Stack (SS:SP = ${Disassembler8086.formatHex16(ss)}:${Disassembler8086.formatHex16(sp)})")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.ButtonFace)
                .winThinBorder()
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text("Ptr", fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.width(34.dp))
            Text("SS:Offset", fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("Word (Hex)", fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.width(76.dp))
        }
        LazyColumn(
            modifier = Modifier
                .testTag("stack_list")
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(2.dp)
        ) {
            items(rows) { row ->
                val bg = if (row.isTopOfStack) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.SurfaceWhite
                val fg = if (row.isTopOfStack) Emu8086Colors.ActiveDisasmText else Emu8086Colors.TextPrimary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (row.isTopOfStack) "SP▶" else "",
                        fontFamily = EmuMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (row.isTopOfStack) Emu8086Colors.ActiveSourceLineYellow else fg,
                        modifier = Modifier.width(34.dp)
                    )
                    Text(
                        text = "${Disassembler8086.formatHex16(row.segment)}:${Disassembler8086.formatHex16(row.offset)}",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        color = fg,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${Disassembler8086.formatHex16(row.wordValue)}h",
                        fontFamily = EmuMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = fg,
                        modifier = Modifier.width(76.dp)
                    )
                }
            }
        }
    }
}

/**
 * Variables Window: Lists all assembled DB/DW variables with live values switchable between
 * Hex, Unsigned Dec, Signed Dec, Binary, and ASCII.
 */
@Composable
fun VariablesPanel(
    variables: List<LiveVariableItem>,
    selectedFormat: VarDisplayFormat,
    onSelectFormat: (VarDisplayFormat) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    Column(
        modifier = modifier
            .background(Emu8086Colors.WindowBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(3.dp) else Modifier.padding(4.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(title = "Variables (${variables.size})")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (fmt in VarDisplayFormat.entries) {
                WinClassicButton(
                    text = fmt.label,
                    active = fmt == selectedFormat,
                    onClick = { onSelectFormat(fmt) },
                    minHeight = 24.dp,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    tag = "vars_fmt_${fmt.name.lowercase()}"
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(4.dp)
        ) {
            if (variables.isEmpty()) {
                Text(
                    text = "No DB/DW variables declared in this program.",
                    fontFamily = EmuUiFontFamily,
                    fontSize = 11.sp,
                    color = Emu8086Colors.TextSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(variables) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Emu8086Colors.PanelBg)
                                .winThinBorder()
                                .padding(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.descriptor.name} (${if (item.descriptor.isWord) "DW" else "DB"}[${item.descriptor.elementCount}])",
                                    fontFamily = EmuMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Emu8086Colors.TitleBarStart
                                )
                                Text(
                                    text = item.addressLabel,
                                    fontFamily = EmuMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = Emu8086Colors.TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.formattedValue,
                                fontFamily = EmuMonoFontFamily,
                                fontSize = 11.sp,
                                color = Emu8086Colors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Authentic 16-color DOS CGA/EGA text-mode palette (attributes 0x0..0xF).
 */
private val DOS_16_COLORS = arrayOf(
    Color(0xFF000000), // 0: Black
    Color(0xFF0000AA), // 1: Blue
    Color(0xFF00AA00), // 2: Green
    Color(0xFF00AAAA), // 3: Cyan
    Color(0xFFAA0000), // 4: Red
    Color(0xFFAA00AA), // 5: Magenta
    Color(0xFFAA5500), // 6: Brown
    Color(0xFFAAAAAA), // 7: Light Gray
    Color(0xFF555555), // 8: Dark Gray
    Color(0xFF5555FF), // 9: Light Blue
    Color(0xFF55FF55), // 10: Light Green
    Color(0xFF55FFFF), // 11: Light Cyan
    Color(0xFFFF5555), // 12: Light Red
    Color(0xFFFF55FF), // 13: Light Magenta
    Color(0xFFFFFF55), // 14: Yellow
    Color(0xFFFFFFFF)  // 15: White
)

/**
 * Classic 80x25 DOS Emulator Screen directly rendering live B800:0000 video RAM
 * with full 16-color DOS attributes in DOS Gray mode and monochrome phosphor in Green/Amber CRT modes.
 */
@Composable
fun DosConsoleScreenPanel(
    console: DosConsoleSnapshot,
    palette: ConsolePalette,
    onCyclePalette: () -> Unit,
    onSendChar: (Char) -> Unit,
    onSendLine: (String) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    compactPhone: Boolean = false
) {
    var cursorBlinkOn by remember { mutableStateOf(true) }
    var inputText by remember { mutableStateOf("") }
    var fitToWidth by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            cursorBlinkOn = !cursorBlinkOn
        }
    }

    val monoFgColor = when (palette) {
        ConsolePalette.CLASSIC_GRAY -> Emu8086Colors.ConsoleClassicGray
        ConsolePalette.PHOSPHOR_GREEN -> Emu8086Colors.ConsolePhosphorGreen
        ConsolePalette.AMBER_CRT -> Emu8086Colors.ConsoleAmberCrt
    }
    val useFull16Color = palette == ConsolePalette.CLASSIC_GRAY
    val waiting = console.inputRequest !is ConsoleInputRequest.None
    val waitingLabel = when (console.inputRequest) {
        is ConsoleInputRequest.DosBufferedInput -> "INT 21h (0Ah): Type line & press Send/Enter"
        is ConsoleInputRequest.DosReadCharEcho -> "INT 21h (01h): Waiting for 1 key (echo)"
        is ConsoleInputRequest.DosReadCharNoEcho -> "INT 21h (07h/08h): Waiting for 1 key"
        is ConsoleInputRequest.BiosWaitKey -> "INT 16h (00h): Press any key"
        ConsoleInputRequest.None -> "80x25 DOS Video (B800h) — Cursor (${console.cursorRow}, ${console.cursorCol})"
    }

    Column(
        modifier = modifier
            .background(Emu8086Colors.WindowBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(3.dp) else Modifier.padding(2.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(
                title = "Emulator Screen (80x25)",
                trailingContent = {
                    if (compactPhone) {
                        WinClassicButton(
                            text = if (fitToWidth) "1:1" else "Fit",
                            active = fitToWidth,
                            onClick = { fitToWidth = !fitToWidth },
                            minHeight = 20.dp,
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 1.dp),
                            tag = "console_fit_toggle"
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    WinClassicButton(
                        text = palette.label,
                        onClick = onCyclePalette,
                        minHeight = 20.dp,
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            )
        }

        // 80x25 black DOS CRT surface
        BoxWithConstraints(
            modifier = Modifier
                .testTag("dos_console_screen")
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.ConsoleBg)
                .winBevelSunken()
                .padding(6.dp)
        ) {
            val useFitMode = compactPhone && fitToWidth
            val consoleFontSp = if (useFitMode) {
                ((maxWidth.value - 4f) / (80f * 0.62f)).coerceIn(5.0f, 11.0f)
            } else {
                11f
            }
            val consoleLineHeightSp = if (useFitMode) (consoleFontSp * 1.28f) else 14f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .then(if (!useFitMode) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            ) {
                Column {
                    val showCursorNow = console.cursorVisible && cursorBlinkOn
                    val attrs = console.attributes
                    for (r in console.lines.indices) {
                        val rawLine = console.lines[r]
                        val rowBase = r * 80
                        val annotatedRow = buildAnnotatedString {
                            val len = rawLine.length
                            var c = 0
                            while (c < len) {
                                val isCursorCell = showCursorNow && r == console.cursorRow && c == console.cursorCol
                                if (isCursorCell) {
                                    val attr = if (rowBase + c < attrs.size) attrs[rowBase + c] else 0x07
                                    val curFg = if (useFull16Color) DOS_16_COLORS[attr and 0x0F] else monoFgColor
                                    pushStyle(SpanStyle(color = curFg, background = Emu8086Colors.ConsoleBg))
                                    append('█')
                                    pop()
                                    c++
                                    continue
                                }

                                val attr = if (rowBase + c < attrs.size) attrs[rowBase + c] else 0x07
                                val runStart = c
                                c++
                                while (c < len) {
                                    if (showCursorNow && r == console.cursorRow && c == console.cursorCol) break
                                    val nextAttr = if (rowBase + c < attrs.size) attrs[rowBase + c] else 0x07
                                    if (nextAttr != attr) break
                                    c++
                                }

                                val fgNibble = attr and 0x0F
                                val bgNibble = (attr ushr 4) and 0x0F
                                val style = if (useFull16Color) {
                                    SpanStyle(
                                        color = DOS_16_COLORS[fgNibble],
                                        background = if (bgNibble == 0) Color.Unspecified else DOS_16_COLORS[bgNibble]
                                    )
                                } else {
                                    if (bgNibble != 0) {
                                        SpanStyle(color = Emu8086Colors.ConsoleBg, background = monoFgColor)
                                    } else {
                                        SpanStyle(color = monoFgColor)
                                    }
                                }
                                pushStyle(style)
                                append(rawLine.substring(runStart, c))
                                pop()
                            }
                        }
                        Text(
                            text = annotatedRow,
                            fontFamily = EmuMonoFontFamily,
                            fontSize = consoleFontSp.sp,
                            lineHeight = consoleLineHeightSp.sp,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Interactive keyboard bar for INT 21h / INT 16h
        if (compactPhone && waiting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.ActiveSourceLineYellow)
                    .winThinBorder()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = waitingLabel,
                    fontFamily = EmuUiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Emu8086Colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { newText ->
                            when (console.inputRequest) {
                                is ConsoleInputRequest.DosReadCharEcho,
                                is ConsoleInputRequest.DosReadCharNoEcho,
                                is ConsoleInputRequest.BiosWaitKey -> {
                                    if (newText.isNotEmpty()) {
                                        onSendChar(newText.last())
                                        inputText = ""
                                    }
                                }
                                else -> inputText = newText
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                onSendLine(inputText)
                                inputText = ""
                            }
                        ),
                        textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 13.sp, color = Emu8086Colors.TextPrimary),
                        modifier = Modifier
                            .testTag("console_keyboard_input")
                            .weight(1f)
                            .background(Emu8086Colors.SurfaceWhite)
                            .winBevelSunken()
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                    WinClassicButton(
                        text = "Enter",
                        onClick = {
                            onSendLine(inputText)
                            inputText = ""
                        },
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        tag = "console_send_button"
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (waiting) Emu8086Colors.ActiveSourceLineYellow else Emu8086Colors.PanelBg)
                    .winThinBorder()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = waitingLabel,
                    fontFamily = EmuUiFontFamily,
                    fontWeight = if (waiting) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 10.sp,
                    color = Emu8086Colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (waiting) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { newText ->
                            when (console.inputRequest) {
                                is ConsoleInputRequest.DosReadCharEcho,
                                is ConsoleInputRequest.DosReadCharNoEcho,
                                is ConsoleInputRequest.BiosWaitKey -> {
                                    if (newText.isNotEmpty()) {
                                        onSendChar(newText.last())
                                        inputText = ""
                                    }
                                }
                                else -> inputText = newText
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                onSendLine(inputText)
                                inputText = ""
                            }
                        ),
                        textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary),
                        modifier = Modifier
                            .testTag("console_keyboard_input")
                            .width(120.dp)
                            .background(Emu8086Colors.SurfaceWhite)
                            .winBevelSunken()
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                    )
                    WinClassicButton(
                        text = "Enter",
                        onClick = {
                            onSendLine(inputText)
                            inputText = ""
                        },
                        minHeight = 26.dp,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        tag = "console_send_button"
                    )
                }
            }
        }
    }
}
