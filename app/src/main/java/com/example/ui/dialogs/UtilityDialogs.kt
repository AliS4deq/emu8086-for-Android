package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core8086.AssemblerError
import com.example.core8086.BuiltInExamples
import com.example.core8086.CodeExample
import com.example.core8086.CodeTemplateOption
import com.example.core8086.Disassembler8086
import com.example.data.SavedProgramEntity
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicButton
import com.example.ui.theme.WinClassicTitleBar
import com.example.ui.theme.winBevelRaised
import com.example.ui.theme.winBevelSunken
import com.example.ui.theme.winThinBorder

@Composable
fun WinClassicDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    leadingBadge: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val isPhone = minOf(maxWidth, maxHeight) < 600.dp
            val frameModifier = if (isPhone) {
                modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = (maxHeight * 0.90f).coerceAtLeast(220.dp))
                    .imePadding()
            } else {
                modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 560.dp)
            }
            Column(
                modifier = frameModifier
                    .background(Emu8086Colors.WindowBg)
                    .winBevelRaised()
                    .padding(3.dp)
            ) {
                WinClassicTitleBar(
                    title = title,
                    leadingBadge = leadingBadge,
                    onClose = onDismiss
                )
                Box(modifier = Modifier.padding(8.dp)) {
                    content()
                }
            }
        }
    }
}

/**
 * Tiny retro green/gold CPU chip badge matching classic emu8086 title bar icon.
 */
@Composable
fun RetroCpuChipBadge() {
    Box(
        modifier = Modifier
            .size(16.dp)
            .background(Emu8086Colors.ChipGreen)
            .winThinBorder(Emu8086Colors.ChipGold),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Memory,
            contentDescription = null,
            tint = Emu8086Colors.ChipGold,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun WinClassicRadioCircle(selected: Boolean) {
    Canvas(modifier = Modifier.size(15.dp)) {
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
}

@Composable
private fun WinClassicRadioOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WinClassicRadioCircle(selected = selected)
        Text(
            text = label,
            fontFamily = EmuUiFontFamily,
            fontSize = 12.sp,
            color = Emu8086Colors.TextPrimary
        )
    }
}

/**
 * Exact replica of classic emu8086 "choose code template" dialog triggered on New / Ctrl+N.
 */
@Composable
fun ChooseCodeTemplateDialog(
    onConfirm: (CodeTemplateOption, Boolean) -> Unit,
    onOpenFasmExample: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedOption by remember { mutableStateOf(CodeTemplateOption.COM_TEMPLATE) }
    var useFasmSyntax by remember { mutableStateOf(false) }

    WinClassicDialogFrame(
        title = "choose code template",
        leadingBadge = { RetroCpuChipBadge() },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            WinClassicRadioOptionRow(
                label = "COM template - simple and tiny executable file format, pure machine code.",
                selected = selectedOption == CodeTemplateOption.COM_TEMPLATE,
                onClick = { selectedOption = CodeTemplateOption.COM_TEMPLATE },
                tag = "template_radio_com",
                modifier = Modifier.fillMaxWidth()
            )
            WinClassicRadioOptionRow(
                label = "EXE template - advanced executable file, header, relocation, checksum.",
                selected = selectedOption == CodeTemplateOption.EXE_TEMPLATE,
                onClick = { selectedOption = CodeTemplateOption.EXE_TEMPLATE },
                tag = "template_radio_exe",
                modifier = Modifier.fillMaxWidth()
            )
            WinClassicRadioOptionRow(
                label = "BIN template - pure binary file, allows all sorts of customizations (advanced)",
                selected = selectedOption == CodeTemplateOption.BIN_TEMPLATE,
                onClick = { selectedOption = CodeTemplateOption.BIN_TEMPLATE },
                tag = "template_radio_bin",
                modifier = Modifier.fillMaxWidth()
            )
            WinClassicRadioOptionRow(
                label = "BOOT template - for creating floppy disk boot records (very advanced)",
                selected = selectedOption == CodeTemplateOption.BOOT_TEMPLATE,
                onClick = { selectedOption = CodeTemplateOption.BOOT_TEMPLATE },
                tag = "template_radio_boot",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Row 5: Side-by-side centered "empty workspace" | "the emulator"
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tightSpacing = if (maxWidth < 360.dp) 10.dp else 28.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(tightSpacing, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WinClassicRadioOptionRow(
                        label = "empty workspace",
                        selected = selectedOption == CodeTemplateOption.EMPTY_WORKSPACE,
                        onClick = { selectedOption = CodeTemplateOption.EMPTY_WORKSPACE },
                        tag = "template_radio_empty"
                    )
                    WinClassicRadioOptionRow(
                        label = "the emulator",
                        selected = selectedOption == CodeTemplateOption.THE_EMULATOR,
                        onClick = { selectedOption = CodeTemplateOption.THE_EMULATOR },
                        tag = "template_radio_emulator"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Row 6: Flat Assembler / Intel syntax checkbox + clickable example link
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .testTag("template_fasm_checkbox")
                        .size(16.dp)
                        .background(Emu8086Colors.SurfaceWhite)
                        .winBevelSunken()
                        .clickable { useFasmSyntax = !useFasmSyntax },
                    contentAlignment = Alignment.Center
                ) {
                    if (useFasmSyntax) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "FASM syntax enabled",
                            tint = Emu8086Colors.TextPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "use Flat Assembler / Intel syntax",
                            fontFamily = EmuUiFontFamily,
                            fontSize = 12.sp,
                            color = Emu8086Colors.TextPrimary,
                            modifier = Modifier.clickable { useFasmSyntax = !useFasmSyntax }
                        )
                    }
                    Text(
                        text = "[see: fasm_compatibility.asm in examples]",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        color = Emu8086Colors.SyntaxInstruction,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .testTag("template_fasm_example_link")
                            .clickable(onClick = onOpenFasmExample)
                            .padding(top = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom centered OK and Cancel buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                WinClassicButton(
                    text = "OK",
                    onClick = { onConfirm(selectedOption, useFasmSyntax) },
                    minHeight = 34.dp,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                    tag = "template_ok_button"
                )
                WinClassicButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    minHeight = 34.dp,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    tag = "template_cancel_button"
                )
            }
        }
    }
}

/**
 * Classic warning prompt before discarding unsaved editor modifications for a new template.
 */
@Composable
fun DiscardChangesConfirmDialog(
    fileName: String,
    onConfirmDiscard: () -> Unit,
    onCancel: () -> Unit
) {
    WinClassicDialogFrame(
        title = "emu8086 — Unsaved Changes",
        onDismiss = onCancel
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Warning",
                    tint = Emu8086Colors.WarningAmber,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "\"$fileName\" has unsaved edits.\n\nDiscard your unsaved changes and replace the editor workspace?",
                    fontFamily = EmuUiFontFamily,
                    fontSize = 12.sp,
                    color = Emu8086Colors.TextPrimary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                WinClassicButton(
                    text = "Discard & Load",
                    onClick = onConfirmDiscard,
                    tag = "confirm_discard_button"
                )
                WinClassicButton(
                    text = "Cancel",
                    onClick = onCancel,
                    tag = "cancel_discard_button"
                )
            }
        }
    }
}

/**
 * Classic Windows modal CPU Runtime Fault dialog (DIV/IDIV by zero, quotient overflow, invalid opcode).
 */
@Composable
fun EmulatorFaultDialog(
    errorMessage: String,
    cs: Int,
    ip: Int,
    canStepBack: Boolean,
    onStepBack: () -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    WinClassicDialogFrame(
        title = "8086 CPU Runtime Fault",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Error,
                    contentDescription = "CPU Fault",
                    tint = Emu8086Colors.ErrorRed,
                    modifier = Modifier.size(28.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = errorMessage,
                        fontFamily = EmuUiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Emu8086Colors.ErrorRed
                    )
                    Text(
                        text = "CPU halted cleanly at CS:IP = ${Disassembler8086.formatHex16(cs)}:${Disassembler8086.formatHex16(ip)}h",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        color = Emu8086Colors.TextSecondary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                WinClassicButton(
                    text = "Step Back",
                    enabled = canStepBack,
                    onClick = { onDismiss(); onStepBack() },
                    tag = "fault_step_back_button"
                )
                WinClassicButton(
                    text = "Reload",
                    onClick = { onDismiss(); onReload() },
                    tag = "fault_reload_button"
                )
                WinClassicButton(
                    text = "Close",
                    onClick = onDismiss,
                    tag = "fault_close_button"
                )
            }
        }
    }
}

/**
 * Classic emu8086 modal notice shown when a program cleanly returns control to DOS
 * via top-level RET (CS:0000 -> INT 20h), INT 20h, or INT 21h AH=4Ch.
 */
@Composable
fun ProgramTerminatedDialog(
    message: String,
    canStepBack: Boolean,
    onStepBack: () -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    WinClassicDialogFrame(
        title = "emu8086 — Program Terminated",
        leadingBadge = { RetroCpuChipBadge() },
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = "Program returned control to OS",
                    tint = Emu8086Colors.TitleBarStart,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = message,
                    fontFamily = EmuUiFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = Emu8086Colors.TextPrimary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                WinClassicButton(
                    text = "Step Back",
                    enabled = canStepBack,
                    onClick = { onDismiss(); onStepBack() },
                    tag = "terminated_step_back_button"
                )
                WinClassicButton(
                    text = "Reload",
                    onClick = { onDismiss(); onReload() },
                    tag = "terminated_reload_button"
                )
                WinClassicButton(
                    text = "OK",
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 5.dp),
                    tag = "terminated_ok_button"
                )
            }
        }
    }
}

@Composable
fun ExamplesDialog(
    onSelect: (CodeExample) -> Unit,
    onDismiss: () -> Unit
) {
    WinClassicDialogFrame(title = "emu8086 — Built-in Code Examples", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Select an 8086 assembly example to load into the editor:",
                fontFamily = EmuUiFontFamily,
                fontSize = 12.sp,
                color = Emu8086Colors.TextPrimary
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(BuiltInExamples.all, key = { it.id }) { example ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Emu8086Colors.PanelBg)
                            .winBevelRaised()
                            .clickable { onSelect(example) }
                            .padding(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = example.title,
                                fontFamily = EmuUiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Emu8086Colors.TitleBarStart,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = example.fileName,
                                fontFamily = EmuMonoFontFamily,
                                fontSize = 11.sp,
                                color = Emu8086Colors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = example.subtitle,
                            fontFamily = EmuUiFontFamily,
                            fontSize = 11.sp,
                            color = Emu8086Colors.TextSecondary
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
fun SavedProgramsDialog(
    programs: List<SavedProgramEntity>,
    onOpenProgram: (SavedProgramEntity) -> Unit,
    onDeleteProgram: (Long) -> Unit,
    onImportAsm: () -> Unit,
    onExportAsm: () -> Unit,
    onDismiss: () -> Unit
) {
    WinClassicDialogFrame(title = "Local Workspace & .asm Files", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WinClassicButton(
                    text = "Import .asm",
                    icon = Icons.Filled.FileOpen,
                    onClick = { onDismiss(); onImportAsm() }
                )
                WinClassicButton(
                    text = "Export .asm",
                    icon = Icons.Filled.FileUpload,
                    onClick = { onDismiss(); onExportAsm() }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 300.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(4.dp)
            ) {
                if (programs.isEmpty()) {
                    Text(
                        text = "No programs saved in local workspace yet.\nUse File -> Save to store your .asm programs here.",
                        fontFamily = EmuUiFontFamily,
                        fontSize = 12.sp,
                        color = Emu8086Colors.TextSecondary,
                        modifier = Modifier.align(Alignment.Center).padding(12.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(programs, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Emu8086Colors.PanelBg)
                                    .winThinBorder()
                                    .clickable { onOpenProgram(item) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontFamily = EmuMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Emu8086Colors.TitleBarStart
                                    )
                                    Text(
                                        text = "${item.code.lines().size} lines",
                                        fontFamily = EmuUiFontFamily,
                                        fontSize = 10.sp,
                                        color = Emu8086Colors.TextSecondary
                                    )
                                }
                                WinClassicButton(
                                    text = "",
                                    icon = Icons.Filled.Delete,
                                    iconTint = Emu8086Colors.ErrorRed,
                                    onClick = { onDeleteProgram(item.id) },
                                    minHeight = 28.dp,
                                    contentPadding = PaddingValues(4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
fun SaveAsDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    WinClassicDialogFrame(title = "Save Program to Workspace", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "File name (.asm):",
                fontFamily = EmuUiFontFamily,
                fontSize = 12.sp,
                color = Emu8086Colors.TextPrimary
            )
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 13.sp, color = Emu8086Colors.TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                WinClassicButton(text = "Cancel", onClick = onDismiss)
                WinClassicButton(text = "Save", onClick = { onSave(name) })
            }
        }
    }
}

@Composable
fun CompileResultDialog(
    errors: List<AssemblerError>,
    summary: String?,
    onJumpToLine: (Int) -> Unit,
    onEmulateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val isSuccess = errors.isEmpty()
    WinClassicDialogFrame(
        title = if (isSuccess) "Assembler — Compilation Succeeded" else "Assembler — Syntax Errors (${errors.size})",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isSuccess) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Emu8086Colors.SurfaceWhite)
                        .winBevelSunken()
                        .padding(10.dp)
                ) {
                    Text(
                        text = summary ?: "Compiled with 0 errors.",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 12.sp,
                        color = Emu8086Colors.SuccessGreen
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .background(Emu8086Colors.SurfaceWhite)
                        .winBevelSunken()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(errors) { err ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Emu8086Colors.PanelBg)
                                .winThinBorder(Emu8086Colors.ErrorRed)
                                .clickable { onJumpToLine(err.lineNumber) }
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "Line ${err.lineNumber}: ${err.message}",
                                fontFamily = EmuMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Emu8086Colors.ErrorRed
                            )
                            Text(
                                text = "Token: ${err.token}",
                                fontFamily = EmuMonoFontFamily,
                                fontSize = 11.sp,
                                color = Emu8086Colors.TextSecondary
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                if (isSuccess) {
                    WinClassicButton(text = "Emulate Now", onClick = { onDismiss(); onEmulateNow() })
                }
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
fun BaseConverterDialog(onDismiss: () -> Unit) {
    var is16Bit by remember { mutableStateOf(true) }
    var currentVal by remember { mutableStateOf(0x0041) } // 'A' = 65 = 0041h
    var hexInput by remember { mutableStateOf("0041") }
    var uDecInput by remember { mutableStateOf("65") }
    var sDecInput by remember { mutableStateOf("65") }
    var binInput by remember { mutableStateOf("0000000001000001") }
    var asciiInput by remember { mutableStateOf("A") }

    fun syncFromValue(raw: Int, bit16: Boolean) {
        val mask = if (bit16) 0xFFFF else 0xFF
        val v = raw and mask
        currentVal = v
        hexInput = if (bit16) "%04X".format(v) else "%02X".format(v)
        uDecInput = v.toString()
        sDecInput = if (bit16) v.toShort().toString() else v.toByte().toString()
        binInput = v.toString(2).padStart(if (bit16) 16 else 8, '0')
        val low = v and 0xFF
        asciiInput = if (low in 32..126) low.toChar().toString() else ""
    }

    WinClassicDialogFrame(title = "Math — Base Converter (8-bit / 16-bit)", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WinClassicButton(
                    text = "8-bit (Byte)",
                    active = !is16Bit,
                    onClick = { is16Bit = false; syncFromValue(currentVal, false) }
                )
                WinClassicButton(
                    text = "16-bit (Word)",
                    active = is16Bit,
                    onClick = { is16Bit = true; syncFromValue(currentVal, true) }
                )
            }

            ConverterRow("Hexadecimal:", hexInput) { input ->
                hexInput = input
                input.trim().removeSuffix("h").removeSuffix("H").toIntOrNull(16)?.let { syncFromValue(it, is16Bit) }
            }
            ConverterRow("Unsigned Dec:", uDecInput) { input ->
                uDecInput = input
                input.trim().toIntOrNull(10)?.let { syncFromValue(it, is16Bit) }
            }
            ConverterRow("Signed Dec:", sDecInput) { input ->
                sDecInput = input
                input.trim().toIntOrNull(10)?.let { syncFromValue(it, is16Bit) }
            }
            ConverterRow("Binary:", binInput) { input ->
                binInput = input
                input.trim().replace(" ", "").removeSuffix("b").toIntOrNull(2)?.let { syncFromValue(it, is16Bit) }
            }
            ConverterRow("ASCII Char:", asciiInput) { input ->
                asciiInput = input
                if (input.isNotEmpty()) syncFromValue(input.last().code, is16Bit)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun ConverterRow(label: String, value: String, onValueChange: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontFamily = EmuUiFontFamily,
            fontSize = 12.sp,
            color = Emu8086Colors.TextPrimary,
            modifier = Modifier.width(100.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 13.sp, color = Emu8086Colors.TextPrimary),
            modifier = Modifier
                .weight(1f)
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(horizontal = 6.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun AsciiTableDialog(onDismiss: () -> Unit) {
    val codes = remember { (32..126).toList() }
    WinClassicDialogFrame(title = "Math — ASCII Codes Table (20h–7Eh)", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(codes.size) { index ->
                    val code = codes[index]
                    Row(
                        modifier = Modifier
                            .background(Emu8086Colors.PanelBg)
                            .winThinBorder()
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${"%02X".format(code)}h/${code}",
                            fontFamily = EmuMonoFontFamily,
                            fontSize = 10.sp,
                            color = Emu8086Colors.TextSecondary
                        )
                        Text(
                            text = code.toChar().toString(),
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Emu8086Colors.TitleBarStart
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

private data class RefEntry(val op: String, val syntax: String, val desc: String)

private val REF_ENTRIES = listOf(
    RefEntry("MOV", "MOV dst, src", "Copies byte or word from src to dst. Flags unaffected."),
    RefEntry("XCHG", "XCHG op1, op2", "Swaps contents of two registers or register & memory."),
    RefEntry("PUSH / POP", "PUSH src | POP dst", "Pushes/pops 16-bit word on SS:SP stack (SP -= 2 / SP += 2)."),
    RefEntry("LEA", "LEA reg16, mem", "Loads effective offset address of memory operand into reg16."),
    RefEntry("ADD / ADC", "ADD dst, src", "Adds src (+CF for ADC) to dst. Updates CF, OF, SF, ZF, AF, PF."),
    RefEntry("SUB / SBB", "SUB dst, src", "Subtracts src (+CF for SBB) from dst. Updates all arithmetic flags."),
    RefEntry("INC / DEC", "INC dst | DEC dst", "Adds/subtracts 1. Preserves CF; updates OF, SF, ZF, AF, PF."),
    RefEntry("CMP", "CMP op1, op2", "Computes op1 - op2 and updates flags without modifying operands."),
    RefEntry("MUL / IMUL", "MUL src", "Unsigned/Signed multiply: AL*src -> AX, or AX*src -> DX:AX."),
    RefEntry("DIV / IDIV", "DIV src", "Unsigned/Signed divide: AX/src -> AL(q), AH(r); DX:AX/src -> AX(q), DX(r)."),
    RefEntry("AND/OR/XOR", "XOR dst, src", "Bitwise logic. Clears CF & OF; updates SF, ZF, PF."),
    RefEntry("SHL / SHR / SAR", "SHL dst, cnt", "Bit shifts by 1, CL, or immediate count. Last shifted bit -> CF."),
    RefEntry("ROL / ROR / RCL / RCR", "ROL dst, cnt", "Bit rotations (with or without Carry Flag)."),
    RefEntry("JMP / CALL / RET", "CALL proc", "Unconditional jump, subroutine call (pushes IP), and return."),
    RefEntry("Jcc", "JE, JNE, JA, JB, JG, JL...", "Conditional branch based on ZF, CF, SF, OF, PF flags."),
    RefEntry("LOOP / JCXZ", "LOOP label", "Decrements CX and jumps if CX != 0 (LOOPE/LOOPNE check ZF too)."),
    RefEntry("MOVSB / STOSB / LODSB", "REP MOVSB", "String transfer using DS:SI and ES:DI; steps by +/-1 based on DF."),
    RefEntry("INT 21h", "AH=01,02,07,09,0A,4Ch", "DOS Services: 01h read+echo, 02h write DL, 09h print DS:DX '$', 0Ah line input, 4Ch exit."),
    RefEntry("INT 10h", "AH=02h, 06h, 0Eh", "BIOS Video: 02h set cursor DH/DL, 06h scroll/clear, 0Eh teletype AL."),
    RefEntry("INT 16h", "AH=00h", "BIOS Keyboard: Waits for keypress, returns ASCII in AL and scancode in AH.")
)

@Composable
fun InstructionReferenceDialog(onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) REF_ENTRIES
        else REF_ENTRIES.filter {
            it.op.contains(query, ignoreCase = true) ||
                it.syntax.contains(query, ignoreCase = true) ||
                it.desc.contains(query, ignoreCase = true)
        }
    }

    WinClassicDialogFrame(title = "Help — 8086 Instruction & Interrupt Reference", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(6.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Filter instructions (e.g. MOV, INT 21h, LOOP)...", color = Emu8086Colors.BevelShadow, fontSize = 11.sp)
                    inner()
                }
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Emu8086Colors.PanelBg)
                            .winThinBorder()
                            .padding(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = item.op,
                                fontFamily = EmuMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Emu8086Colors.SyntaxInstruction
                            )
                            Text(
                                text = item.syntax,
                                fontFamily = EmuMonoFontFamily,
                                fontSize = 11.sp,
                                color = Emu8086Colors.SyntaxRegister
                            )
                        }
                        Text(
                            text = item.desc,
                            fontFamily = EmuUiFontFamily,
                            fontSize = 11.sp,
                            color = Emu8086Colors.TextPrimary
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

/**
 * Classic emu8086 Programmer Calculator supporting 16-bit & 32-bit arithmetic and bitwise operations
 * (+, -, *, /, %, AND, OR, XOR, SHL, SHR) with simultaneous Hex / Unsigned Dec / Signed Dec / Binary output.
 */
@Composable
fun ProgrammerCalculatorDialog(onDismiss: () -> Unit) {
    var operandA by remember { mutableStateOf("0032") }
    var operandB by remember { mutableStateOf("0001") }
    var inputBase by remember { mutableStateOf("HEX") } // HEX, DEC, BIN
    var selectedOp by remember { mutableStateOf("+") }
    val operators = listOf("+", "-", "*", "/", "%", "AND", "OR", "XOR", "SHL", "SHR")

    fun parseOperand(raw: String): Long? {
        val cleaned = raw.trim().uppercase().removeSuffix("H").removePrefix("0X")
        if (cleaned.isEmpty()) return 0L
        return when (inputBase) {
            "HEX" -> cleaned.toLongOrNull(16)
            "BIN" -> cleaned.replace(" ", "").toLongOrNull(2)
            else -> cleaned.toLongOrNull(10)
        }
    }

    val valA = parseOperand(operandA)
    val valB = parseOperand(operandB)
    val resultPair: Pair<Long?, String?> = remember(valA, valB, selectedOp) {
        if (valA == null || valB == null) {
            null to "Invalid $inputBase operand"
        } else {
            when (selectedOp) {
                "+" -> (valA + valB) to null
                "-" -> (valA - valB) to null
                "*" -> (valA * valB) to null
                "/" -> if (valB == 0L) null to "Division by zero" else (valA / valB) to null
                "%" -> if (valB == 0L) null to "Modulo by zero" else (valA % valB) to null
                "AND" -> (valA and valB) to null
                "OR" -> (valA or valB) to null
                "XOR" -> (valA xor valB) to null
                "SHL" -> (valA shl (valB.toInt() and 31)) to null
                "SHR" -> (valA ushr (valB.toInt() and 31)) to null
                else -> valA to null
            }
        }
    }

    WinClassicDialogFrame(title = "emu8086 — programmer calculator", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Input base selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Input Base:", fontFamily = EmuUiFontFamily, fontSize = 11.sp, color = Emu8086Colors.TextPrimary)
                for (base in listOf("HEX", "DEC", "BIN")) {
                    WinClassicButton(
                        text = base,
                        active = inputBase == base,
                        minHeight = 24.dp,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        onClick = { inputBase = base },
                        tag = "calc_base_${base.lowercase()}"
                    )
                }
            }

            // Operands row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Operand A ($inputBase)", fontFamily = EmuUiFontFamily, fontSize = 10.sp, color = Emu8086Colors.TextSecondary)
                    BasicTextField(
                        value = operandA,
                        onValueChange = { operandA = it.uppercase().take(20) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Emu8086Colors.TextPrimary),
                        modifier = Modifier
                            .testTag("calc_operand_a")
                            .fillMaxWidth()
                            .background(if (valA == null) Emu8086Colors.InvalidInputPink else Emu8086Colors.SurfaceWhite)
                            .winBevelSunken()
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = selectedOp,
                    fontFamily = EmuMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Emu8086Colors.SyntaxInstruction,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Operand B ($inputBase)", fontFamily = EmuUiFontFamily, fontSize = 10.sp, color = Emu8086Colors.TextSecondary)
                    BasicTextField(
                        value = operandB,
                        onValueChange = { operandB = it.uppercase().take(20) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Emu8086Colors.TextPrimary),
                        modifier = Modifier
                            .testTag("calc_operand_b")
                            .fillMaxWidth()
                            .background(if (valB == null) Emu8086Colors.InvalidInputPink else Emu8086Colors.SurfaceWhite)
                            .winBevelSunken()
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                }
            }

            // Operator buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (op in operators) {
                    WinClassicButton(
                        text = op,
                        active = selectedOp == op,
                        minHeight = 26.dp,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                        onClick = { selectedOp = op },
                        tag = "calc_op_${op.lowercase()}"
                    )
                }
            }

            // Live 16-bit & 32-bit Result box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val res = resultPair.first
                val err = resultPair.second
                if (err != null || res == null) {
                    Text(
                        text = err ?: "Error",
                        fontFamily = EmuMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Emu8086Colors.ErrorRed
                    )
                } else {
                    val word16 = (res and 0xFFFFL).toInt()
                    val signed16 = word16.toShort().toInt()
                    val bin16 = word16.toString(2).padStart(16, '0').chunked(4).joinToString(" ")
                    Text(
                        text = "HEX (16-bit): ${"%04X".format(word16)}h   (32-bit: ${"%08X".format(res.toInt())}h)",
                        fontFamily = EmuMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Emu8086Colors.SyntaxInstruction
                    )
                    Text(
                        text = "DEC (Unsigned): $word16   |   Signed 16-bit: $signed16",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        color = Emu8086Colors.TextPrimary
                    )
                    Text(
                        text = "BIN (16-bit): $bin16",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        color = Emu8086Colors.SyntaxComment
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

/**
 * Classic emu8086 Editor Options Dialog (Word Wrap, INS/OVR mode, Editor Font Size 11sp..16sp).
 */
@Composable
fun EditorOptionsDialog(
    wordWrap: Boolean,
    insertMode: Boolean,
    fontSizeSp: Int,
    onToggleWordWrap: () -> Unit,
    onToggleInsertMode: () -> Unit,
    onSelectFontSize: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    WinClassicDialogFrame(title = "emu8086 — editor options", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Word Wrap long lines", fontFamily = EmuUiFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary)
                WinClassicButton(
                    text = if (wordWrap) "Enabled" else "Disabled",
                    active = wordWrap,
                    minHeight = 28.dp,
                    onClick = onToggleWordWrap,
                    tag = "options_word_wrap"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Typing Mode (INS / OVR)", fontFamily = EmuUiFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary)
                WinClassicButton(
                    text = if (insertMode) "Insert (INS)" else "Overwrite (OVR)",
                    active = !insertMode,
                    minHeight = 28.dp,
                    onClick = onToggleInsertMode,
                    tag = "options_insert_mode"
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Editor Font Size: ${fontSizeSp}sp", fontFamily = EmuUiFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (size in listOf(11, 12, 13, 14, 15, 16)) {
                        WinClassicButton(
                            text = "${size}",
                            active = fontSizeSp == size,
                            minHeight = 28.dp,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
                            onClick = { onSelectFontSize(size) },
                            tag = "options_font_$size"
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "OK", onClick = onDismiss, tag = "options_ok_button")
            }
        }
    }
}

/**
 * Classic emu8086 4.08 About Dialog with retro chip badge and keyboard shortcuts.
 */
@Composable
fun AboutEmu8086Dialog(onDismiss: () -> Unit) {
    WinClassicDialogFrame(
        title = "about emu8086",
        leadingBadge = { RetroCpuChipBadge() },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RetroCpuChipBadge()
                Column {
                    Text(
                        text = "emu8086 — assembler and microprocessor emulator 4.08",
                        fontFamily = EmuUiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Emu8086Colors.TextPrimary
                    )
                    Text(
                        text = "16-bit Intel 8086 Real-Mode CPU, Assembler, Disassembler & DOS/BIOS Emulator",
                        fontFamily = EmuUiFontFamily,
                        fontSize = 11.sp,
                        color = Emu8086Colors.TextSecondary
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("Keyboard Shortcuts:", fontFamily = EmuMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text("  F5      — Compile & Emulate (Editor) / Run (Debugger)", fontFamily = EmuMonoFontFamily, fontSize = 11.sp)
                Text("  F8      — Single Step", fontFamily = EmuMonoFontFamily, fontSize = 11.sp)
                Text("  F6      — Step Back (Undo Execution)", fontFamily = EmuMonoFontFamily, fontSize = 11.sp)
                Text("  Ctrl+S  — Save to Workspace", fontFamily = EmuMonoFontFamily, fontSize = 11.sp)
                Text("  Ctrl+N  — New Template", fontFamily = EmuMonoFontFamily, fontSize = 11.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WinClassicButton(text = "OK", onClick = onDismiss, tag = "about_ok_button")
            }
        }
    }
}

