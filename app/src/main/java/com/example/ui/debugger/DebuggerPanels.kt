package com.example.ui.debugger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core8086.CpuStateSnapshot
import com.example.core8086.DisassembledRow
import com.example.core8086.Disassembler8086
import com.example.ui.MemoryByteRow
import com.example.ui.dialogs.RetroCpuChipBadge
import com.example.ui.dialogs.WinClassicDialogFrame
import com.example.ui.editor.AsmSyntaxHighlighter
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicButton
import com.example.ui.theme.WinClassicGroupBox
import com.example.ui.theme.WinClassicTitleBar
import com.example.ui.theme.WinClassicVerticalScrollbar
import com.example.ui.theme.winBevelRaised
import com.example.ui.theme.winBevelSunken
import com.example.ui.theme.winThinBorder

/**
 * Exact Classic emu8086 4.08 Far-Left Column: `registers` Etched GroupBox (Reference Image 2).
 * AX..DX split into narrow white sunken H / L 2-hex boxes; CS..ES single 4-hex boxes.
 * Recently modified registers glow Light Blue (#ADD8E6); tapping any register opens extended value viewer.
 */
@Composable
fun RegistersPanel(
    regs: CpuStateSnapshot,
    changedRegs: Set<String>,
    onEditRegister: (String) -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
    showScrollHint: Boolean = false
) {
    val scroll = rememberScrollState()
    WinClassicGroupBox(
        title = "registers",
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 2.dp else 3.dp)
            ) {
                // Header row for H / L
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(24.dp))
                    Text(
                        text = "H",
                        fontFamily = EmuUiFontFamily,
                        fontSize = 10.sp,
                        color = Emu8086Colors.TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "L",
                        fontFamily = EmuUiFontFamily,
                        fontSize = 10.sp,
                        color = Emu8086Colors.TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }

                SplitRegRow("AX", "AH", regs.ah, "AL", regs.al, changedRegs, onEditRegister, compactHeight)
                SplitRegRow("BX", "BH", regs.bh, "BL", regs.bl, changedRegs, onEditRegister, compactHeight)
                SplitRegRow("CX", "CH", regs.ch, "CL", regs.cl, changedRegs, onEditRegister, compactHeight)
                SplitRegRow("DX", "DH", regs.dh, "DL", regs.dl, changedRegs, onEditRegister, compactHeight)

                Spacer(modifier = Modifier.height(if (compactHeight) 2.dp else 4.dp))

                SingleRegRow("CS", regs.cs, "CS" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("IP", regs.ip, "IP" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("SS", regs.ss, "SS" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("SP", regs.sp, "SP" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("BP", regs.bp, "BP" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("SI", regs.si, "SI" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("DI", regs.di, "DI" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("DS", regs.ds, "DS" in changedRegs, onEditRegister, compactHeight)
                SingleRegRow("ES", regs.es, "ES" in changedRegs, onEditRegister, compactHeight)
            }

            if (showScrollHint && scroll.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Emu8086Colors.DesktopToolbarBg.copy(alpha = 0.94f))
                        .padding(vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "▼ SP–ES",
                        fontFamily = EmuUiFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Emu8086Colors.TitleBarStart
                    )
                }
            }
        }
    }
}

@Composable
private fun SplitRegRow(
    fullName: String,
    highName: String,
    highVal: Int,
    lowName: String,
    lowVal: Int,
    changedRegs: Set<String>,
    onEdit: (String) -> Unit,
    compactHeight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = fullName,
            fontFamily = EmuUiFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = if (compactHeight) 10.sp else 11.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier
                .width(24.dp)
                .clickable { onEdit(fullName) }
        )
        HexValueBox(
            valueText = Disassembler8086.formatHex8(highVal),
            highlighted = highName in changedRegs,
            tag = "reg_${highName.lowercase()}",
            onClick = { onEdit(highName) },
            compactHeight = compactHeight,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(3.dp))
        HexValueBox(
            valueText = Disassembler8086.formatHex8(lowVal),
            highlighted = lowName in changedRegs,
            tag = "reg_${lowName.lowercase()}",
            onClick = { onEdit(lowName) },
            compactHeight = compactHeight,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SingleRegRow(
    name: String,
    value: Int,
    highlighted: Boolean,
    onEdit: (String) -> Unit,
    compactHeight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            fontFamily = EmuUiFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = if (compactHeight) 10.sp else 11.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier
                .width(24.dp)
                .clickable { onEdit(name) }
        )
        HexValueBox(
            valueText = Disassembler8086.formatHex16(value),
            highlighted = highlighted,
            tag = "reg_${name.lowercase()}",
            onClick = { onEdit(name) },
            compactHeight = compactHeight,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HexValueBox(
    valueText: String,
    highlighted: Boolean,
    tag: String,
    onClick: () -> Unit,
    compactHeight: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag(tag)
            .background(if (highlighted) Emu8086Colors.RegisterChangedLightBlue else Emu8086Colors.SurfaceWhite)
            .winBevelSunken()
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = if (compactHeight) 2.dp else 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = valueText,
            fontFamily = EmuMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (compactHeight) 10.5.sp else 11.5.sp,
            color = Emu8086Colors.TextPrimary,
            maxLines = 1
        )
    }
}

/**
 * Exact Classic emu8086 4.08 Column 2: Live Memory Column (Reference Image 2).
 * - NO window title bar; centered editable white sunken `0700:0100` address box at top.
 * - Tall white sunken scrollable list displaying 1 byte per row:
 *   `07100: B0 176 ░` / `0711A: 00 000 NULL`
 * - ALL byte rows belonging to the currently executing instruction at CS:IP are highlighted
 *   in solid Blue (#0000FF) with crisp bold white text.
 */
@Composable
fun LiveMemoryPanel(
    segment: Int,
    offset: Int,
    rows: List<MemoryByteRow>,
    currentInstPhysStart: Int,
    currentInstLength: Int,
    onUpdateAddressCombined: (String) -> Unit,
    onEditByte: (MemoryByteRow) -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false
) {
    val formattedAddr = remember(segment, offset) {
        "${Disassembler8086.formatHex16(segment)}:${Disassembler8086.formatHex16(offset)}"
    }
    var addrText by remember(formattedAddr) { mutableStateOf(formattedAddr) }
    val listState = rememberLazyListState()

    val firstActiveIdx = remember(rows, currentInstPhysStart) {
        rows.indexOfFirst { it.physicalAddress == currentInstPhysStart }
    }
    LaunchedEffect(firstActiveIdx) {
        if (firstActiveIdx >= 0) {
            listState.animateScrollToItem((firstActiveIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier.background(Emu8086Colors.DesktopToolbarBg),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Centered editable Seg:Off box matching Reference Image 2 (`0700:0100`)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = addrText,
                onValueChange = { addrText = it.uppercase().take(11) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { onUpdateAddressCombined(addrText) }
                ),
                textStyle = TextStyle(
                    fontFamily = EmuMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compactHeight) 11.sp else 12.sp,
                    color = Emu8086Colors.TextPrimary,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier
                    .testTag("memory_addr_input")
                    .width(96.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        // Tall white sunken memory byte list + classic right scrollbar track
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(1.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .testTag("memory_byte_list")
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                itemsIndexed(rows, key = { _, r -> r.physicalAddress }) { _, row ->
                    val isCurrentInstByte = row.physicalAddress in currentInstPhysStart until (currentInstPhysStart + currentInstLength.coerceAtLeast(1))
                    val bg = if (isCurrentInstByte) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.SurfaceWhite
                    val lineStyled = remember(row.physicalAddress, row.byteValue, isCurrentInstByte) {
                        buildAnnotatedString {
                            val addrColor = if (isCurrentInstByte) Emu8086Colors.ActiveDisasmText else Emu8086Colors.MemAddrGray
                            val hexColor = if (isCurrentInstByte) Emu8086Colors.ActiveDisasmText else Emu8086Colors.MemHexGreen
                            val decColor = if (isCurrentInstByte) Emu8086Colors.ActiveDisasmText else Emu8086Colors.MemAddrGray
                            val ascColor = if (isCurrentInstByte) Emu8086Colors.ActiveDisasmText else Emu8086Colors.TextPrimary

                            pushStyle(SpanStyle(color = addrColor, fontWeight = FontWeight.Bold))
                            append("${row.physHex5}: ")
                            pop()
                            pushStyle(SpanStyle(color = hexColor, fontWeight = FontWeight.Bold))
                            append("${row.hexStr} ")
                            pop()
                            pushStyle(SpanStyle(color = decColor, fontWeight = FontWeight.Bold))
                            append("${row.decZeroPadded} ")
                            pop()
                            pushStyle(SpanStyle(color = ascColor, fontWeight = FontWeight.Bold))
                            append(row.cp437Label)
                            pop()
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .clickable { onEditByte(row) }
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lineStyled,
                            fontFamily = EmuMonoFontFamily,
                            fontSize = if (compactHeight) 10.sp else 11.sp,
                            lineHeight = if (compactHeight) 12.sp else 13.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
            // Classic vertical scrollbar synced to memory list scroll position
            val memScrollFrac = if (rows.size > 1) {
                listState.firstVisibleItemIndex.toFloat() / (rows.size - 1).coerceAtLeast(1).toFloat()
            } else {
                0f
            }
            WinClassicVerticalScrollbar(
                fraction = memScrollFrac,
                trackWidth = 10.dp,
                modifier = Modifier.fillMaxHeight()
            )
        }
    }
}

/**
 * Exact Classic emu8086 4.08 Column 3: Disassembler Column (Reference Image 2).
 * - NO window title bar; centered editable white sunken `0700:0100` address box at top.
 * - Clean bold monospace instruction list (`MOV AL, 032h`, `INC AL`, `HLT`, `NOP`, `ADD [BX + SI], AL`).
 * - Active instruction at `CS:IP` highlighted in solid Blue (#0000FF) with bold white text.
 */
@Composable
fun DisassemblerPanel(
    cs: Int,
    ip: Int,
    disasmSegment: Int,
    disasmOffset: Int,
    rows: List<DisassembledRow>,
    onUpdateDisasmAddressCombined: (String) -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false
) {
    val formattedAddr = remember(disasmSegment, disasmOffset) {
        "${Disassembler8086.formatHex16(disasmSegment)}:${Disassembler8086.formatHex16(disasmOffset)}"
    }
    var addrText by remember(formattedAddr) { mutableStateOf(formattedAddr) }
    val listState = rememberLazyListState()
    val activeIdx = remember(cs, ip, rows) {
        rows.indexOfFirst { it.segment == cs && it.offset == ip }
    }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier.background(Emu8086Colors.DesktopToolbarBg),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Left-aligned / centered editable `0700:0100` box directly above the disassembly list
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(12.dp))
            BasicTextField(
                value = addrText,
                onValueChange = { addrText = it.uppercase().take(11) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { onUpdateDisasmAddressCombined(addrText) }
                ),
                textStyle = TextStyle(
                    fontFamily = EmuMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compactHeight) 11.sp else 12.sp,
                    color = Emu8086Colors.TextPrimary,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier
                    .testTag("disasm_addr_input")
                    .width(96.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        // Tall white sunken disassembly column + classic scrollbar track
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(1.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .testTag("disassembler_list")
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                itemsIndexed(rows) { _, row ->
                    val isCurrent = row.segment == cs && row.offset == ip
                    val bg = if (isCurrent) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.SurfaceWhite
                    val fg = if (isCurrent) Emu8086Colors.ActiveDisasmText else Emu8086Colors.TextPrimary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.mnemonicText,
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactHeight) 10.5.sp else 11.5.sp,
                            lineHeight = if (compactHeight) 12.5.sp else 14.sp,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            // Classic vertical scrollbar synced to disassembler scroll position
            val disasmScrollFrac = if (rows.size > 1) {
                listState.firstVisibleItemIndex.toFloat() / (rows.size - 1).coerceAtLeast(1).toFloat()
            } else {
                0f
            }
            WinClassicVerticalScrollbar(
                fraction = disasmScrollFrac,
                trackWidth = 10.dp,
                modifier = Modifier.fillMaxHeight()
            )
        }
    }
}

/**
 * Exact Classic emu8086 4.08 `original source code` panel (Reference Image 2).
 * - Light classic chrome, narrow gray left strip (#9E9E9E), 2-digit zero-padded gray line numbers,
 *   bold syntax-highlighted source code, and bright yellow (#FFFF00) executing line highlight.
 */
@Composable
fun OriginalSourcePanel(
    sourceLines: List<String>,
    activeLine: Int?,
    modifier: Modifier = Modifier,
    showHeader: Boolean = false,
    onClose: (() -> Unit)? = null,
    compactHeight: Boolean = false
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activeLine) {
        if (activeLine != null && activeLine >= 1) {
            listState.animateScrollToItem((activeLine - 4).coerceAtLeast(0))
        }
    }

    val hScroll = rememberScrollState()
    val paddedLines = remember(sourceLines) {
        if (sourceLines.size >= 18) sourceLines else sourceLines + List(18 - sourceLines.size) { "" }
    }

    Column(
        modifier = modifier
            .background(Emu8086Colors.DesktopToolbarBg)
            .then(if (showHeader) Modifier.winBevelRaised().padding(2.dp) else Modifier.padding(2.dp))
    ) {
        if (showHeader) {
            WinClassicTitleBar(
                title = "original source code",
                leadingBadge = { RetroCpuChipBadge() },
                onClose = onClose
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(1.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .testTag("original_source_list")
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                itemsIndexed(paddedLines) { index, line ->
                    val lineNo = index + 1
                    val isExecuting = lineNo == activeLine
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Emu8086Colors.SurfaceWhite),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Narrow gray left margin strip
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(if (compactHeight) 15.dp else 17.dp)
                                .background(Emu8086Colors.EditorMarginStrip)
                        )
                        // 2-digit zero-padded gray line number
                        Text(
                            text = lineNo.toString().padStart(2, '0'),
                            fontFamily = EmuMonoFontFamily,
                            fontSize = if (compactHeight) 10.sp else 11.sp,
                            color = Emu8086Colors.EditorLineNumberGray,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(22.dp)
                                .padding(end = 4.dp)
                        )
                        // Syntax-highlighted source line with bright yellow active execution highlight
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isExecuting) Emu8086Colors.ActiveSourceLineYellow
                                    else Emu8086Colors.SurfaceWhite
                                )
                                .horizontalScroll(hScroll)
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = remember(line) { AsmSyntaxHighlighter.highlight(line) },
                                fontFamily = EmuMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compactHeight) 10.5.sp else 11.5.sp,
                                lineHeight = if (compactHeight) 13.sp else 15.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            // Classic vertical scrollbar synced to original source scroll position
            val srcScrollFrac = if (paddedLines.size > 1) {
                listState.firstVisibleItemIndex.toFloat() / (paddedLines.size - 1).coerceAtLeast(1).toFloat()
            } else {
                0f
            }
            WinClassicVerticalScrollbar(
                fraction = srcScrollFrac,
                trackWidth = 10.dp,
                modifier = Modifier.fillMaxHeight()
            )
        }
    }
}

@Composable
fun MemoryByteEditDialog(
    cell: MemoryByteRow,
    onApply: (String) -> String?,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf(cell.hexStr) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    WinClassicDialogFrame(title = "Edit Memory Byte [${cell.physHex5} / ${cell.segOffHex}]", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Hex: ${cell.hexStr}h | Dec: ${cell.decZeroPadded} | CP437: '${cell.cp437Label}'",
                fontFamily = EmuMonoFontFamily,
                fontSize = 11.sp,
                color = Emu8086Colors.TextSecondary
            )
            BasicTextField(
                value = input,
                onValueChange = { input = it; errorMsg = null },
                singleLine = true,
                textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 14.sp, color = Emu8086Colors.TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(8.dp)
            )
            if (errorMsg != null) {
                Text(errorMsg!!, color = Emu8086Colors.ErrorRed, fontSize = 11.sp, fontFamily = EmuUiFontFamily)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                WinClassicButton(text = "Cancel", onClick = onDismiss)
                WinClassicButton(text = "Write Byte", onClick = { errorMsg = onApply(input) })
            }
        }
    }
}
