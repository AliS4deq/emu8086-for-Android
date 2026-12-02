package com.example.ui.debugger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core8086.CpuStateSnapshot
import com.example.core8086.ExtendedFieldParseResult
import com.example.core8086.ExtendedValueConverter
import com.example.core8086.ExtendedValueField
import com.example.core8086.ExtendedValueMode
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicTitleBar
import com.example.ui.theme.winBevelRaised
import com.example.ui.theme.winBevelSunken
import com.example.ui.theme.winThinBorder

/**
 * Pixel-accurate replica of classic emu8086 "extended value viewer" window with live
 * bi-directional editing across Hex, Binary, Octal, 8-bit Unsigned/Signed Decimal,
 * ASCII, and 16-bit Unsigned/Signed Decimal.
 */
@Composable
fun ExtendedValueViewerPanel(
    regs: CpuStateSnapshot,
    watchedRegister: String,
    mode: ExtendedValueMode,
    onSelectRegister: (String) -> Unit,
    onSelectMode: (ExtendedValueMode) -> Unit,
    onLiveRegisterValueChange: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    onClose: (() -> Unit)? = null,
    compactPhone: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    val currentRegValue = ExtendedValueConverter.readRegisterValue(regs, watchedRegister)
    val display = remember(currentRegValue, mode) {
        if (mode == ExtendedValueMode.WORD) {
            ExtendedValueConverter.fromWord(currentRegValue)
        } else {
            ExtendedValueConverter.fromByte(currentRegValue)
        }
    }

    var focusedField by remember { mutableStateOf<ExtendedValueField?>(null) }
    var draftText by remember { mutableStateOf("") }
    var isDraftError by remember { mutableStateOf(false) }
    var lastCommittedValue by remember { mutableIntStateOf(currentRegValue) }

    // Clear draft state when switching watched register or word/byte mode.
    LaunchedEffect(watchedRegister, mode) {
        focusedField = null
        draftText = ""
        isDraftError = false
        lastCommittedValue = currentRegValue
    }

    // When CPU steps, steps back, runs, or reloads externally, sync viewer live immediately.
    LaunchedEffect(currentRegValue) {
        if (currentRegValue != lastCommittedValue) {
            lastCommittedValue = currentRegValue
            focusedField = null
            draftText = ""
            isDraftError = false
        }
    }

    fun handleFocusChange(field: ExtendedValueField, gained: Boolean) {
        if (gained) {
            if (focusedField != field) {
                focusedField = field
                draftText = display.textFor(field)
                isDraftError = false
            }
        } else {
            if (focusedField == field) {
                focusedField = null
                draftText = ""
                isDraftError = false
            }
        }
    }

    fun handleDraftChange(field: ExtendedValueField, newRaw: String) {
        val prevText = if (focusedField == field) draftText else display.textFor(field)
        focusedField = field

        val isAsciiField = field == ExtendedValueField.ASCII_H || field == ExtendedValueField.ASCII_L
        val parseResult = ExtendedValueConverter.parseFieldEdit(
            field = field,
            rawInput = newRaw,
            currentValue = currentRegValue,
            mode = mode,
            previousText = prevText
        )

        when (parseResult) {
            is ExtendedFieldParseResult.Valid -> {
                isDraftError = false
                if (isAsciiField) {
                    val ch = ExtendedValueConverter.extractAsciiChar(newRaw, prevText)
                    draftText = ch?.toString() ?: ""
                } else {
                    draftText = newRaw
                }
                lastCommittedValue = parseResult.newValue
                onLiveRegisterValueChange(watchedRegister, parseResult.newValue)
            }
            ExtendedFieldParseResult.Incomplete -> {
                draftText = newRaw
                isDraftError = false
            }
            ExtendedFieldParseResult.Invalid -> {
                draftText = newRaw
                isDraftError = true
            }
        }
    }

    @Composable
    fun fieldValueFor(field: ExtendedValueField): String =
        if (focusedField == field) draftText else display.textFor(field)

    fun fieldErrorFor(field: ExtendedValueField): Boolean =
        focusedField == field && isDraftError

    val labelWidth = if (compactPhone) 54.dp else 66.dp
    val colGap = if (compactPhone) 5.dp else 8.dp
    val outerPadH = if (compactPhone) 6.dp else 8.dp
    val innerPadH = if (compactPhone) 6.dp else 8.dp
    val groupPadH = if (compactPhone) 5.dp else 6.dp
    val binFontSize = if (compactPhone) 10.5.sp else 12.sp
    val stdFontSize = if (compactPhone) 11.5.sp else 12.sp
    val boxHeight = if (compactPhone) 28.dp else 26.dp
    val isWordMode = mode == ExtendedValueMode.WORD

    Column(
        modifier = modifier
            .background(Emu8086Colors.WindowBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(3.dp) else Modifier)
    ) {
        if (showHeader) {
            WinClassicTitleBar(
                title = "extended value viewer",
                onClose = onClose,
                redCloseButton = true
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = outerPadH, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Row 1: watch: [ AX ▼ ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "watch:",
                    fontFamily = EmuUiFontFamily,
                    fontSize = 12.sp,
                    color = Emu8086Colors.TextPrimary
                )
                WatchRegisterComboBox(
                    selectedRegister = watchedRegister,
                    options = if (isWordMode) {
                        ExtendedValueConverter.WORD_REGISTERS
                    } else {
                        ExtendedValueConverter.BYTE_REGISTERS
                    },
                    onSelect = { reg ->
                        focusManager.clearFocus()
                        onSelectRegister(reg)
                    }
                )
            }

            // Top Row 2: (*) word   ( ) byte
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactPhone) 32.dp else 42.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerRadioButton(
                    label = "word",
                    selected = isWordMode,
                    onClick = {
                        focusManager.clearFocus()
                        onSelectMode(ExtendedValueMode.WORD)
                    },
                    tag = "viewer_radio_word"
                )
                ViewerRadioButton(
                    label = "byte",
                    selected = !isWordMode,
                    onClick = {
                        focusManager.clearFocus()
                        onSelectMode(ExtendedValueMode.BYTE)
                    },
                    tag = "viewer_radio_byte"
                )
            }

            // Main Outer Recessed Group Frame
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .winThinBorder(Emu8086Colors.GroupBoxBorder)
                    .padding(horizontal = innerPadH, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Column Headers: H | L (or active byte reg in byte mode)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(labelWidth))
                    Text(
                        text = if (isWordMode) "H" else watchedRegister,
                        fontFamily = EmuUiFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = Emu8086Colors.TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    if (isWordMode) {
                        Spacer(modifier = Modifier.width(colGap))
                        Text(
                            text = "L",
                            fontFamily = EmuUiFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = Emu8086Colors.TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Row 1: hex:
                DualBaseRow(
                    label = "hex:",
                    labelWidth = labelWidth,
                    colGap = colGap,
                    showLowColumn = isWordMode,
                    highValue = fieldValueFor(ExtendedValueField.HEX_H),
                    lowValue = fieldValueFor(ExtendedValueField.HEX_L),
                    highError = fieldErrorFor(ExtendedValueField.HEX_H),
                    lowError = fieldErrorFor(ExtendedValueField.HEX_L),
                    keyboardType = KeyboardType.Ascii,
                    fontSize = stdFontSize,
                    boxHeight = boxHeight,
                    highTag = "viewer_hex_h",
                    lowTag = "viewer_hex_l",
                    onHighChange = { handleDraftChange(ExtendedValueField.HEX_H, it) },
                    onLowChange = { handleDraftChange(ExtendedValueField.HEX_L, it) },
                    onHighFocus = { handleFocusChange(ExtendedValueField.HEX_H, it) },
                    onLowFocus = { handleFocusChange(ExtendedValueField.HEX_L, it) },
                    onDone = { focusManager.clearFocus() }
                )

                // Row 2: bin:
                DualBaseRow(
                    label = "bin:",
                    labelWidth = labelWidth,
                    colGap = colGap,
                    showLowColumn = isWordMode,
                    highValue = fieldValueFor(ExtendedValueField.BIN_H),
                    lowValue = fieldValueFor(ExtendedValueField.BIN_L),
                    highError = fieldErrorFor(ExtendedValueField.BIN_H),
                    lowError = fieldErrorFor(ExtendedValueField.BIN_L),
                    keyboardType = KeyboardType.Number,
                    fontSize = binFontSize,
                    boxHeight = boxHeight,
                    highTag = "viewer_bin_h",
                    lowTag = "viewer_bin_l",
                    onHighChange = { handleDraftChange(ExtendedValueField.BIN_H, it) },
                    onLowChange = { handleDraftChange(ExtendedValueField.BIN_L, it) },
                    onHighFocus = { handleFocusChange(ExtendedValueField.BIN_H, it) },
                    onLowFocus = { handleFocusChange(ExtendedValueField.BIN_L, it) },
                    onDone = { focusManager.clearFocus() }
                )

                // Row 3: oct:
                DualBaseRow(
                    label = "oct:",
                    labelWidth = labelWidth,
                    colGap = colGap,
                    showLowColumn = isWordMode,
                    highValue = fieldValueFor(ExtendedValueField.OCT_H),
                    lowValue = fieldValueFor(ExtendedValueField.OCT_L),
                    highError = fieldErrorFor(ExtendedValueField.OCT_H),
                    lowError = fieldErrorFor(ExtendedValueField.OCT_L),
                    keyboardType = KeyboardType.Number,
                    fontSize = stdFontSize,
                    boxHeight = boxHeight,
                    highTag = "viewer_oct_h",
                    lowTag = "viewer_oct_l",
                    onHighChange = { handleDraftChange(ExtendedValueField.OCT_H, it) },
                    onLowChange = { handleDraftChange(ExtendedValueField.OCT_L, it) },
                    onHighFocus = { handleFocusChange(ExtendedValueField.OCT_H, it) },
                    onLowFocus = { handleFocusChange(ExtendedValueField.OCT_L, it) },
                    onDone = { focusManager.clearFocus() }
                )

                Spacer(modifier = Modifier.height(1.dp))

                // Nested Classic GroupBox: decimal 8 bit
                WinClassicGroupBox(title = "decimal 8 bit", innerPadH = groupPadH) {
                    DualBaseRow(
                        label = "unsigned:",
                        labelWidth = if (compactPhone) 56.dp else labelWidth - 4.dp,
                        colGap = colGap,
                        showLowColumn = isWordMode,
                        highValue = fieldValueFor(ExtendedValueField.DEC8_UNSIGNED_H),
                        lowValue = fieldValueFor(ExtendedValueField.DEC8_UNSIGNED_L),
                        highError = fieldErrorFor(ExtendedValueField.DEC8_UNSIGNED_H),
                        lowError = fieldErrorFor(ExtendedValueField.DEC8_UNSIGNED_L),
                        keyboardType = KeyboardType.Number,
                        fontSize = stdFontSize,
                        boxHeight = boxHeight,
                        highTag = "viewer_dec8u_h",
                        lowTag = "viewer_dec8u_l",
                        onHighChange = { handleDraftChange(ExtendedValueField.DEC8_UNSIGNED_H, it) },
                        onLowChange = { handleDraftChange(ExtendedValueField.DEC8_UNSIGNED_L, it) },
                        onHighFocus = { handleFocusChange(ExtendedValueField.DEC8_UNSIGNED_H, it) },
                        onLowFocus = { handleFocusChange(ExtendedValueField.DEC8_UNSIGNED_L, it) },
                        onDone = { focusManager.clearFocus() }
                    )
                    DualBaseRow(
                        label = "signed:",
                        labelWidth = if (compactPhone) 56.dp else labelWidth - 4.dp,
                        colGap = colGap,
                        showLowColumn = isWordMode,
                        highValue = fieldValueFor(ExtendedValueField.DEC8_SIGNED_H),
                        lowValue = fieldValueFor(ExtendedValueField.DEC8_SIGNED_L),
                        highError = fieldErrorFor(ExtendedValueField.DEC8_SIGNED_H),
                        lowError = fieldErrorFor(ExtendedValueField.DEC8_SIGNED_L),
                        keyboardType = KeyboardType.Ascii,
                        fontSize = stdFontSize,
                        boxHeight = boxHeight,
                        highTag = "viewer_dec8s_h",
                        lowTag = "viewer_dec8s_l",
                        onHighChange = { handleDraftChange(ExtendedValueField.DEC8_SIGNED_H, it) },
                        onLowChange = { handleDraftChange(ExtendedValueField.DEC8_SIGNED_L, it) },
                        onHighFocus = { handleFocusChange(ExtendedValueField.DEC8_SIGNED_H, it) },
                        onLowFocus = { handleFocusChange(ExtendedValueField.DEC8_SIGNED_L, it) },
                        onDone = { focusManager.clearFocus() }
                    )
                    DualBaseRow(
                        label = "ascii:",
                        labelWidth = if (compactPhone) 56.dp else labelWidth - 4.dp,
                        colGap = colGap,
                        showLowColumn = isWordMode,
                        highValue = fieldValueFor(ExtendedValueField.ASCII_H),
                        lowValue = fieldValueFor(ExtendedValueField.ASCII_L),
                        highError = fieldErrorFor(ExtendedValueField.ASCII_H),
                        lowError = fieldErrorFor(ExtendedValueField.ASCII_L),
                        keyboardType = KeyboardType.Ascii,
                        fontSize = stdFontSize,
                        boxHeight = boxHeight,
                        highTag = "viewer_ascii_h",
                        lowTag = "viewer_ascii_l",
                        onHighChange = { handleDraftChange(ExtendedValueField.ASCII_H, it) },
                        onLowChange = { handleDraftChange(ExtendedValueField.ASCII_L, it) },
                        onHighFocus = { handleFocusChange(ExtendedValueField.ASCII_H, it) },
                        onLowFocus = { handleFocusChange(ExtendedValueField.ASCII_L, it) },
                        onDone = { focusManager.clearFocus() }
                    )
                }

                // Nested Classic GroupBox: decimal 16 bit (visible in WORD mode)
                if (isWordMode) {
                    Spacer(modifier = Modifier.height(1.dp))
                    WinClassicGroupBox(title = "decimal 16 bit", innerPadH = groupPadH) {
                        SingleWideBaseRow(
                            label = "unsigned:",
                            labelWidth = if (compactPhone) 56.dp else labelWidth - 4.dp,
                            value = fieldValueFor(ExtendedValueField.DEC16_UNSIGNED),
                            isError = fieldErrorFor(ExtendedValueField.DEC16_UNSIGNED),
                            keyboardType = KeyboardType.Number,
                            fontSize = stdFontSize,
                            boxHeight = boxHeight,
                            tag = "viewer_dec16u",
                            onValueChange = { handleDraftChange(ExtendedValueField.DEC16_UNSIGNED, it) },
                            onFocusChange = { handleFocusChange(ExtendedValueField.DEC16_UNSIGNED, it) },
                            onDone = { focusManager.clearFocus() }
                        )
                        SingleWideBaseRow(
                            label = "signed:",
                            labelWidth = if (compactPhone) 56.dp else labelWidth - 4.dp,
                            value = fieldValueFor(ExtendedValueField.DEC16_SIGNED),
                            isError = fieldErrorFor(ExtendedValueField.DEC16_SIGNED),
                            keyboardType = KeyboardType.Ascii,
                            fontSize = stdFontSize,
                            boxHeight = boxHeight,
                            tag = "viewer_dec16s",
                            onValueChange = { handleDraftChange(ExtendedValueField.DEC16_SIGNED, it) },
                            onFocusChange = { handleFocusChange(ExtendedValueField.DEC16_SIGNED, it) },
                            onDone = { focusManager.clearFocus() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchRegisterComboBox(
    selectedRegister: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .testTag("viewer_watch_dropdown")
                .width(104.dp)
                .height(25.dp)
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .clickable { expanded = true }
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Classic Windows active blue highlight + subtle dotted focus rectangle
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Emu8086Colors.ActiveDisasmBlue)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        drawRect(
                            color = Emu8086Colors.ActiveSourceLineYellow.copy(alpha = 0.7f),
                            topLeft = Offset(stroke, stroke),
                            size = Size(size.width - stroke * 2f, size.height - stroke * 2f),
                            style = Stroke(
                                width = stroke,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 2f), 0f)
                            )
                        )
                    }
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = selectedRegister,
                    fontFamily = EmuMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Emu8086Colors.SurfaceWhite
                )
            }
            Spacer(modifier = Modifier.width(1.dp))
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight()
                    .background(Emu8086Colors.ButtonFace)
                    .winBevelRaised(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Select register to watch",
                    tint = Emu8086Colors.TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(Emu8086Colors.SurfaceWhite)
                .winThinBorder(Emu8086Colors.BevelDarkShadow)
        ) {
            options.forEach { reg ->
                val isSelected = reg.equals(selectedRegister, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = reg,
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (isSelected) Emu8086Colors.SurfaceWhite else Emu8086Colors.TextPrimary
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(reg)
                    },
                    modifier = Modifier
                        .testTag("viewer_watch_option_${reg.lowercase()}")
                        .background(if (isSelected) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.SurfaceWhite)
                )
            }
        }
    }
}

@Composable
private fun ViewerRadioButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = Emu8086Colors.SurfaceWhite, radius = radius - 1f, center = center)
            drawCircle(
                color = Emu8086Colors.BevelDarkShadow,
                radius = radius - 1f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
            if (selected) {
                drawCircle(color = Emu8086Colors.TextPrimary, radius = radius * 0.42f, center = center)
            }
        }
        Text(
            text = label,
            fontFamily = EmuUiFontFamily,
            fontSize = 12.sp,
            color = Emu8086Colors.TextPrimary
        )
    }
}

/**
 * Classic Windows GroupBox frame with a thin border rectangle whose top line breaks cleanly
 * behind the left-aligned title label (matching "decimal 8 bit" and "decimal 16 bit").
 */
@Composable
private fun WinClassicGroupBox(
    title: String,
    innerPadH: androidx.compose.ui.unit.Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp)
                .winThinBorder(Emu8086Colors.GroupBoxBorder)
                .padding(start = innerPadH, end = innerPadH, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            content = content
        )
        Text(
            text = title,
            fontFamily = EmuUiFontFamily,
            fontSize = 11.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier
                .padding(start = 8.dp)
                .background(Emu8086Colors.WindowBg)
                .padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun DualBaseRow(
    label: String,
    labelWidth: androidx.compose.ui.unit.Dp,
    colGap: androidx.compose.ui.unit.Dp,
    showLowColumn: Boolean,
    highValue: String,
    lowValue: String,
    highError: Boolean,
    lowError: Boolean,
    keyboardType: KeyboardType,
    fontSize: androidx.compose.ui.unit.TextUnit,
    boxHeight: androidx.compose.ui.unit.Dp,
    highTag: String,
    lowTag: String,
    onHighChange: (String) -> Unit,
    onLowChange: (String) -> Unit,
    onHighFocus: (Boolean) -> Unit,
    onLowFocus: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = EmuUiFontFamily,
            fontSize = 11.sp,
            color = Emu8086Colors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.width(labelWidth)
        )
        SunkenValueInputBox(
            value = highValue,
            isError = highError,
            keyboardType = keyboardType,
            fontSize = fontSize,
            boxHeight = boxHeight,
            tag = highTag,
            onValueChange = onHighChange,
            onFocusChange = onHighFocus,
            onDone = onDone,
            modifier = Modifier.weight(1f)
        )
        if (showLowColumn) {
            Spacer(modifier = Modifier.width(colGap))
            SunkenValueInputBox(
                value = lowValue,
                isError = lowError,
                keyboardType = keyboardType,
                fontSize = fontSize,
                boxHeight = boxHeight,
                tag = lowTag,
                onValueChange = onLowChange,
                onFocusChange = onLowFocus,
                onDone = onDone,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SingleWideBaseRow(
    label: String,
    labelWidth: androidx.compose.ui.unit.Dp,
    value: String,
    isError: Boolean,
    keyboardType: KeyboardType,
    fontSize: androidx.compose.ui.unit.TextUnit,
    boxHeight: androidx.compose.ui.unit.Dp,
    tag: String,
    onValueChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = EmuUiFontFamily,
            fontSize = 11.sp,
            color = Emu8086Colors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.width(labelWidth)
        )
        SunkenValueInputBox(
            value = value,
            isError = isError,
            keyboardType = keyboardType,
            fontSize = fontSize,
            boxHeight = boxHeight,
            tag = tag,
            onValueChange = onValueChange,
            onFocusChange = onFocusChange,
            onDone = onDone,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SunkenValueInputBox(
    value: String,
    isError: Boolean,
    keyboardType: KeyboardType,
    fontSize: androidx.compose.ui.unit.TextUnit,
    boxHeight: androidx.compose.ui.unit.Dp,
    tag: String,
    onValueChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(boxHeight)
            .background(if (isError) Emu8086Colors.InvalidInputPink else Emu8086Colors.SurfaceWhite)
            .winBevelSunken()
            .padding(horizontal = 3.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Emu8086Colors.TextPrimary),
            textStyle = TextStyle(
                fontFamily = EmuMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = Emu8086Colors.TextPrimary,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false
            ),
            keyboardActions = KeyboardActions(
                onDone = { onDone() }
            ),
            modifier = Modifier
                .testTag(tag)
                .fillMaxWidth()
                .onFocusChanged { focusState -> onFocusChange(focusState.isFocused) }
        )
    }
}
