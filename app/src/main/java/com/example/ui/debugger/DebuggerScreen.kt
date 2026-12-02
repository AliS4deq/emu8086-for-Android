package com.example.ui.debugger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core8086.ExecutionStatus
import com.example.core8086.ExtendedValueMode
import com.example.ui.DebuggerUiState
import com.example.ui.EditorDialog
import com.example.ui.MemoryByteRow
import com.example.ui.VarDisplayFormat
import com.example.ui.dialogs.EmulatorFaultDialog
import com.example.ui.dialogs.ProgramTerminatedDialog
import com.example.ui.dialogs.RetroCpuChipBadge
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicButton
import com.example.ui.theme.WinDesktopTitleBar
import com.example.ui.theme.WinLightStatusBarBackdrop
import com.example.ui.theme.WinReturnToEditorButton
import com.example.ui.theme.WinScrollableToolbarRow
import com.example.ui.theme.WinToolbarIconButton
import com.example.ui.theme.winBevelSunken

@Composable
fun DebuggerScreen(
    state: DebuggerUiState,
    onBackToEditor: () -> Unit,
    onReload: () -> Unit,
    onSingleStep: () -> Unit,
    onStepBack: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onStepDelayChange: (Int) -> Unit,
    onToggleWindow: (String) -> Unit,
    onSetShowSource: (Boolean) -> Unit,
    onOpenUtilityDialog: (EditorDialog) -> Unit,
    onExportAsmFile: () -> Unit,
    onOpenRegisterEditor: (String) -> Unit,
    onDismissValueViewer: () -> Unit,
    onSelectWatchedRegister: (String) -> Unit,
    onSelectValueViewerMode: (ExtendedValueMode) -> Unit,
    onLiveRegisterValueChange: (String, Int) -> Unit,
    onSetFlag: (String, Boolean) -> Unit,
    onToggleFlagAnalyser: () -> Unit,
    onDismissFlagAnalyser: () -> Unit,
    onDismissFaultDialog: () -> Unit,
    onDismissTerminationDialog: () -> Unit,
    onUpdateMemoryAddressCombined: (String) -> Unit,
    onUpdateDisasmAddressCombined: (String) -> Unit,
    onOpenMemoryByteEditor: (MemoryByteRow) -> Unit,
    onDismissMemoryByteEditor: () -> Unit,
    onApplyMemoryByteEdit: (MemoryByteRow, String) -> String?,
    onSelectVarFormat: (VarDisplayFormat) -> Unit,
    onCycleConsolePalette: () -> Unit,
    onSendConsoleChar: (Char) -> Unit,
    onSendConsoleLine: (String) -> Unit
) {
    BackHandler { onBackToEditor() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Emu8086Colors.DesktopToolbarBg)
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
    ) {
        val isCompactHeight = maxHeight < 520.dp
        val isNarrowLandscape = maxWidth < 800.dp

        // Open `original source code` automatically on wide screens (>= 800dp / tablets),
        // and collapse by default on narrower landscape phones (toggled via bottom `source` button).
        LaunchedEffect(Unit) {
            if (isNarrowLandscape) {
                onSetShowSource(false)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 0. Light white backdrop behind Android status bar matching desktop title bar
            WinLightStatusBarBackdrop()

            // 1. Classic Light Desktop Title Bar with prominent unified "back to editor | red X" control
            WinDesktopTitleBar(
                title = "emulator: ${state.programTitle}",
                leadingBadge = { RetroCpuChipBadge() },
                compact = isCompactHeight,
                onClose = null,
                trailingContent = {
                    if (state.status != ExecutionStatus.READY) {
                        Text(
                            text = statusBadgeText(state),
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (state.status == ExecutionStatus.ERROR) Emu8086Colors.ErrorRed else Emu8086Colors.TitleBarStart,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    WinReturnToEditorButton(
                        onClick = onBackToEditor,
                        compact = isCompactHeight,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            )

            // 2. Classic 8-Item Lowercase Emulator Menu Bar (Reference Image 2)
            EmulatorMenuBar(
                state = state,
                compact = isCompactHeight,
                onBackToEditor = onBackToEditor,
                onReload = onReload,
                onSingleStep = onSingleStep,
                onStepBack = onStepBack,
                onRun = onRun,
                onStop = onStop,
                onToggleWindow = onToggleWindow,
                onToggleFlagAnalyser = onToggleFlagAnalyser,
                onOpenUtilityDialog = onOpenUtilityDialog,
                onExportAsmFile = onExportAsmFile,
                onCycleConsolePalette = onCycleConsolePalette
            )

            // 3. Exact Single-Row Top Execution Toolbar + Inline Tick-Marked Step Delay Slider (Reference Image 2)
            EmulatorExecutionToolbar(
                state = state,
                compact = isCompactHeight,
                onBackToEditor = onBackToEditor,
                onReload = onReload,
                onStepBack = onStepBack,
                onSingleStep = onSingleStep,
                onRun = onRun,
                onStop = onStop,
                onStepDelayChange = onStepDelayChange
            )

            // 4. Optional CPU Fault Banner
            if (state.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Emu8086Colors.ErrorRed)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CPU Fault: ${state.errorMessage}",
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 10.sp,
                        color = Emu8086Colors.SurfaceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 5. Classic 3-Column Horizontal Desktop Workspace + Clamped Floating Sub-Windows
            UnifiedDesktopWorkspace(
                state = state,
                isCompactHeight = isCompactHeight,
                onToggleWindow = onToggleWindow,
                onOpenRegisterEditor = onOpenRegisterEditor,
                onDismissValueViewer = onDismissValueViewer,
                onSelectWatchedRegister = onSelectWatchedRegister,
                onSelectValueViewerMode = onSelectValueViewerMode,
                onLiveRegisterValueChange = onLiveRegisterValueChange,
                onSetFlag = onSetFlag,
                onToggleFlagAnalyser = onToggleFlagAnalyser,
                onDismissFlagAnalyser = onDismissFlagAnalyser,
                onUpdateMemoryAddressCombined = onUpdateMemoryAddressCombined,
                onUpdateDisasmAddressCombined = onUpdateDisasmAddressCombined,
                onOpenMemoryByteEditor = onOpenMemoryByteEditor,
                onSelectVarFormat = onSelectVarFormat,
                onCycleConsolePalette = onCycleConsolePalette,
                onSendConsoleChar = onSendConsoleChar,
                onSendConsoleLine = onSendConsoleLine,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            // 6. Exact Fixed Bottom 8-Button Action Bar (Reference Image 2):
            //    screen | source | reset | aux | vars | debug | stack | flags
            EmulatorBottomActionBar(
                state = state,
                compact = isCompactHeight,
                onToggleWindow = onToggleWindow,
                onReload = onReload,
                onSingleStep = onSingleStep,
                onStepBack = onStepBack,
                onRun = onRun,
                onStop = onStop,
                onOpenUtilityDialog = onOpenUtilityDialog
            )
        }

        // Live Memory Byte Edit Modal
        val editCell = state.editingMemoryCell
        if (editCell != null) {
            MemoryByteEditDialog(
                cell = editCell,
                onApply = { raw -> onApplyMemoryByteEdit(editCell, raw) },
                onDismiss = onDismissMemoryByteEditor
            )
        }

        // Graceful CPU Runtime Fault Dialog
        val faultMsg = state.errorMessage
        if (state.showFaultDialog && faultMsg != null) {
            EmulatorFaultDialog(
                errorMessage = faultMsg,
                cs = state.regs.cs,
                ip = state.regs.ip,
                canStepBack = state.canStepBack,
                onStepBack = onStepBack,
                onReload = onReload,
                onDismiss = onDismissFaultDialog
            )
        }

        // Classic emu8086 Program Terminated Dialog (RET / INT 20h / INT 21h AH=4Ch)
        val termMsg = state.terminationMessage
        if (state.showTerminationDialog && termMsg != null) {
            ProgramTerminatedDialog(
                message = termMsg,
                canStepBack = state.canStepBack,
                onStepBack = onStepBack,
                onReload = onReload,
                onDismiss = onDismissTerminationDialog
            )
        }
    }
}

private fun statusBadgeText(state: DebuggerUiState): String = when (state.status) {
    ExecutionStatus.READY -> "[READY]"
    ExecutionStatus.RUNNING -> "[RUNNING]"
    ExecutionStatus.WAITING_INPUT -> "[WAIT KEY]"
    ExecutionStatus.HALTED -> "[HALTED]"
    ExecutionStatus.ERROR -> "[FAULT]"
}

@Composable
private fun EmulatorMenuBar(
    state: DebuggerUiState,
    compact: Boolean,
    onBackToEditor: () -> Unit,
    onReload: () -> Unit,
    onSingleStep: () -> Unit,
    onStepBack: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onToggleWindow: (String) -> Unit,
    onToggleFlagAnalyser: () -> Unit,
    onOpenUtilityDialog: (EditorDialog) -> Unit,
    onExportAsmFile: () -> Unit,
    onCycleConsolePalette: () -> Unit
) {
    var openMenu by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.DesktopMenuBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // file
            Box {
                EmuMenuLabel("file", openMenu == "FILE", compact, "emu_menu_file") { openMenu = "FILE" }
                DropdownMenu(
                    expanded = openMenu == "FILE",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("load / back to editor") { openMenu = null; onBackToEditor() }
                    EmuMenuItem("reload program") { openMenu = null; onReload() }
                    EmuMenuItem("open saved workspace...") { openMenu = null; onOpenUtilityDialog(EditorDialog.SAVED_FILES) }
                    EmuMenuItem("export .asm file...") { openMenu = null; onExportAsmFile() }
                }
            }

            // math
            Box {
                EmuMenuLabel("math", openMenu == "MATH", compact, "emu_menu_math") { openMenu = "MATH" }
                DropdownMenu(
                    expanded = openMenu == "MATH",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("multi base convertor") { openMenu = null; onOpenUtilityDialog(EditorDialog.BASE_CONVERTER) }
                    EmuMenuItem("programmer calculator") { openMenu = null; onOpenUtilityDialog(EditorDialog.CALCULATOR) }
                    EmuMenuItem("ascii codes table") { openMenu = null; onOpenUtilityDialog(EditorDialog.ASCII_TABLE) }
                }
            }

            // debug
            Box {
                EmuMenuLabel("debug", openMenu == "DEBUG", compact, "emu_menu_debug") { openMenu = "DEBUG" }
                DropdownMenu(
                    expanded = openMenu == "DEBUG",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("single step (F8)", enabled = !state.isRunning && state.status != ExecutionStatus.HALTED && state.status != ExecutionStatus.WAITING_INPUT) {
                        openMenu = null; onSingleStep()
                    }
                    EmuMenuItem("step back (F6)", enabled = !state.isRunning && state.canStepBack) {
                        openMenu = null; onStepBack()
                    }
                    EmuMenuItem(if (state.isRunning) "stop execution" else "run (F5)") {
                        openMenu = null
                        if (state.isRunning) onStop() else onRun()
                    }
                    EmuMenuItem("reload / reset CPU") { openMenu = null; onReload() }
                }
            }

            // view
            Box {
                EmuMenuLabel("view", openMenu == "VIEW", compact, "emu_menu_view") { openMenu = "VIEW" }
                DropdownMenu(
                    expanded = openMenu == "VIEW",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem(if (state.showScreen) "✓ screen (80x25)" else "screen (80x25)") { openMenu = null; onToggleWindow("SCREEN") }
                    EmuMenuItem(if (state.showSource) "✓ original source code" else "original source code") { openMenu = null; onToggleWindow("SOURCE") }
                    EmuMenuItem(if (state.showVars) "✓ variables" else "variables") { openMenu = null; onToggleWindow("VARS") }
                    EmuMenuItem(if (state.showStack) "✓ stack" else "stack") { openMenu = null; onToggleWindow("STACK") }
                    EmuMenuItem(if (state.showFlags) "✓ flags" else "flags") { openMenu = null; onToggleWindow("FLAGS") }
                    EmuMenuItem(if (state.showFlagAnalyser) "✓ lexical flag analyser" else "lexical flag analyser") { openMenu = null; onToggleFlagAnalyser() }
                    EmuMenuItem(if (state.showValueViewer) "✓ extended value viewer" else "extended value viewer") { openMenu = null; onToggleWindow("VIEWER") }
                }
            }

            // external
            Box {
                EmuMenuLabel("external", openMenu == "EXTERNAL", compact, "emu_menu_external") { openMenu = "EXTERNAL" }
                DropdownMenu(
                    expanded = openMenu == "EXTERNAL",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("extended value viewer") { openMenu = null; onToggleWindow("VIEWER") }
                    EmuMenuItem("lexical flag analyser") { openMenu = null; onToggleFlagAnalyser() }
                    EmuMenuItem("multi base convertor") { openMenu = null; onOpenUtilityDialog(EditorDialog.BASE_CONVERTER) }
                }
            }

            // virtual devices
            Box {
                EmuMenuLabel("virtual devices", openMenu == "VDEV", compact, "emu_menu_vdev") { openMenu = "VDEV" }
                DropdownMenu(
                    expanded = openMenu == "VDEV",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("emulator screen (80x25 CRT)") { openMenu = null; onToggleWindow("SCREEN") }
                    EmuMenuItem("cycle CRT palette (${state.consolePalette.label})") { openMenu = null; onCycleConsolePalette() }
                }
            }

            // virtual drive
            Box {
                EmuMenuLabel("virtual drive", openMenu == "VDRIVE", compact, "emu_menu_vdrive") { openMenu = "VDRIVE" }
                DropdownMenu(
                    expanded = openMenu == "VDRIVE",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("workspace files (vdrive)") { openMenu = null; onOpenUtilityDialog(EditorDialog.SAVED_FILES) }
                    EmuMenuItem("export .asm to device storage...") { openMenu = null; onExportAsmFile() }
                }
            }

            // help
            Box {
                EmuMenuLabel("help", openMenu == "HELP", compact, "emu_menu_help") { openMenu = "HELP" }
                DropdownMenu(
                    expanded = openMenu == "HELP",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("8086 instruction set & interrupts") { openMenu = null; onOpenUtilityDialog(EditorDialog.INSTRUCTION_REF) }
                    EmuMenuItem("ascii codes table") { openMenu = null; onOpenUtilityDialog(EditorDialog.ASCII_TABLE) }
                    EmuMenuItem("about emu8086...") { openMenu = null; onOpenUtilityDialog(EditorDialog.ABOUT) }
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

@Composable
private fun EmuMenuLabel(label: String, active: Boolean, compact: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .testTag(tag)
            .background(if (active) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.DesktopMenuBg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.dp else 2.dp)
    ) {
        Text(
            text = label,
            color = if (active) Emu8086Colors.ActiveDisasmText else Emu8086Colors.TextPrimary,
            fontFamily = EmuUiFontFamily,
            fontSize = if (compact) 10.5.sp else 11.5.sp
        )
    }
}

@Composable
private fun EmuMenuItem(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                fontFamily = EmuUiFontFamily,
                fontSize = 12.sp,
                color = if (enabled) Emu8086Colors.TextPrimary else Emu8086Colors.BevelShadow
            )
        },
        enabled = enabled,
        onClick = onClick
    )
}

/**
 * Exact Reference Image 2 Top Execution Toolbar:
 * `Load` | `reload` | `step back` | `single step` | `run` (or `stop`) + inline tick-marked slider above `step delay ms: X`.
 */
@Composable
private fun EmulatorExecutionToolbar(
    state: DebuggerUiState,
    compact: Boolean,
    onBackToEditor: () -> Unit,
    onReload: () -> Unit,
    onStepBack: () -> Unit,
    onSingleStep: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onStepDelayChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        WinScrollableToolbarRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.DesktopToolbarBg),
            showScrollCues = true,
            horizontalSpacing = 3.dp,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = if (compact) 2.dp else 3.dp)
        ) {
            WinToolbarIconButton(
                label = "Load",
                icon = Icons.Filled.FolderOpen,
                iconTint = Emu8086Colors.WarningAmber,
                raised = true,
                compact = compact,
                onClick = onBackToEditor,
                tag = "debug_load"
            )
            WinToolbarIconButton(
                label = "reload",
                icon = Icons.Filled.Refresh,
                iconTint = Emu8086Colors.ActiveDisasmBlue,
                raised = true,
                compact = compact,
                onClick = onReload,
                tag = "debug_reload"
            )
            WinToolbarIconButton(
                label = "step back",
                icon = Icons.Filled.SkipPrevious,
                iconTint = Emu8086Colors.TextSecondary,
                enabled = !state.isRunning && state.canStepBack,
                raised = true,
                compact = compact,
                onClick = onStepBack,
                tag = "debug_step_back"
            )
            WinToolbarIconButton(
                label = "single step",
                icon = Icons.Filled.SkipNext,
                iconTint = Emu8086Colors.SuccessGreen,
                enabled = !state.isRunning && state.status != ExecutionStatus.HALTED && state.status != ExecutionStatus.WAITING_INPUT,
                raised = true,
                compact = compact,
                onClick = onSingleStep,
                tag = "debug_single_step"
            )
            if (state.isRunning) {
                WinToolbarIconButton(
                    label = "stop",
                    icon = Icons.Filled.Stop,
                    iconTint = Emu8086Colors.ErrorRed,
                    raised = true,
                    compact = compact,
                    onClick = onStop,
                    tag = "debug_stop"
                )
            } else {
                WinToolbarIconButton(
                    label = "run",
                    icon = Icons.Filled.FastForward,
                    iconTint = Emu8086Colors.SuccessGreen,
                    enabled = state.status != ExecutionStatus.WAITING_INPUT,
                    raised = true,
                    compact = compact,
                    onClick = onRun,
                    tag = "debug_run"
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Classic inline tick-marked step delay slider directly above `step delay ms: 0` (Reference Image 2)
            Column(
                modifier = Modifier
                    .width(if (compact) 128.dp else 156.dp)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 18.dp else 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Classic Windows tick marks under slider track
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 8.dp)
                    ) {
                        val ticks = 9
                        for (i in 0..ticks) {
                            val x = size.width * (i.toFloat() / ticks.toFloat())
                            val tickH = if (i == 0 || i == ticks) 5.dp.toPx() else 3.dp.toPx()
                            drawLine(
                                color = Emu8086Colors.BevelShadow,
                                start = Offset(x, size.height - tickH),
                                end = Offset(x, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                    Slider(
                        value = state.stepDelayMs.toFloat(),
                        onValueChange = { onStepDelayChange(it.toInt()) },
                        valueRange = 0f..2000f,
                        colors = SliderDefaults.colors(
                            thumbColor = Emu8086Colors.TitleBarStart,
                            activeTrackColor = Emu8086Colors.BevelShadow,
                            inactiveTrackColor = Emu8086Colors.DesktopTitleBarBorder
                        ),
                        modifier = Modifier
                            .testTag("step_delay_slider")
                            .fillMaxWidth()
                            .height(if (compact) 16.dp else 20.dp)
                    )
                }
                Text(
                    text = "step delay ms: ${state.stepDelayMs}",
                    fontFamily = EmuUiFontFamily,
                    fontSize = if (compact) 10.sp else 11.sp,
                    color = Emu8086Colors.TextPrimary,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Subtle recessed steps counter on the right
            Box(
                modifier = Modifier
                    .winBevelSunken()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "steps: ${state.stepsExecuted}",
                    fontFamily = EmuMonoFontFamily,
                    fontSize = 10.sp,
                    color = Emu8086Colors.TextSecondary,
                    maxLines = 1
                )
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
 * Exact Reference Image 2 3-Column Horizontal Desktop Workspace + Clamped Draggable Floating Windows.
 * - Col 1: `registers` GroupBox
 * - Col 2: Live Memory byte column (`0700:0100` + `07100: B0 176 ░`)
 * - Col 3: Disassembler instruction column (`0700:0100` + `MOV AL, 032h`)
 * - Floating clamped windows: `original source code`, `flags` (red X + pinned `analyse`),
 *   `lexical flag analyser` ([F] badge), `extended value viewer`, `stack`, `vars`, `screen`.
 */
@Composable
private fun UnifiedDesktopWorkspace(
    state: DebuggerUiState,
    isCompactHeight: Boolean,
    onToggleWindow: (String) -> Unit,
    onOpenRegisterEditor: (String) -> Unit,
    onDismissValueViewer: () -> Unit,
    onSelectWatchedRegister: (String) -> Unit,
    onSelectValueViewerMode: (ExtendedValueMode) -> Unit,
    onLiveRegisterValueChange: (String, Int) -> Unit,
    onSetFlag: (String, Boolean) -> Unit,
    onToggleFlagAnalyser: () -> Unit,
    onDismissFlagAnalyser: () -> Unit,
    onUpdateMemoryAddressCombined: (String) -> Unit,
    onUpdateDisasmAddressCombined: (String) -> Unit,
    onOpenMemoryByteEditor: (MemoryByteRow) -> Unit,
    onSelectVarFormat: (VarDisplayFormat) -> Unit,
    onCycleConsolePalette: () -> Unit,
    onSendConsoleChar: (Char) -> Unit,
    onSendConsoleLine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var topZ by remember { mutableFloatStateOf(12f) }
    var sourceZ by remember { mutableFloatStateOf(2f) }
    var flagsZ by remember { mutableFloatStateOf(5f) }
    var analyserZ by remember { mutableFloatStateOf(7f) }
    var viewerZ by remember { mutableFloatStateOf(9f) }
    var stackZ by remember { mutableFloatStateOf(3f) }
    var varsZ by remember { mutableFloatStateOf(4f) }
    var screenZ by remember { mutableFloatStateOf(6f) }

    BoxWithConstraints(
        modifier = modifier.padding(horizontal = 3.dp, vertical = 2.dp)
    ) {
        val workspaceW = maxWidth
        val workspaceH = maxHeight
        val regsWidth = if (isCompactHeight) 114.dp else 128.dp
        val memWidth = if (isCompactHeight) 158.dp else 186.dp

        // 3-Column Classic emu8086 Core Layout
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Column 1 (Far Left): Registers GroupBox
            RegistersPanel(
                regs = state.regs,
                changedRegs = state.changedRegs,
                onEditRegister = { reg ->
                    topZ += 1f
                    viewerZ = topZ
                    onOpenRegisterEditor(reg)
                },
                compactHeight = isCompactHeight,
                showScrollHint = isCompactHeight,
                modifier = Modifier
                    .width(regsWidth)
                    .fillMaxHeight()
            )

            // Column 2 (Middle-Left): Live Memory Bytes
            LiveMemoryPanel(
                segment = state.memorySegment,
                offset = state.memoryOffset,
                rows = state.memoryRows,
                currentInstPhysStart = state.currentInstPhysStart,
                currentInstLength = state.currentInstLength,
                onUpdateAddressCombined = onUpdateMemoryAddressCombined,
                onEditByte = onOpenMemoryByteEditor,
                compactHeight = isCompactHeight,
                modifier = Modifier
                    .width(memWidth)
                    .fillMaxHeight()
            )

            // Column 3 (Right): Clean Disassembled Instructions
            DisassemblerPanel(
                cs = state.regs.cs,
                ip = state.regs.ip,
                disasmSegment = state.disasmSegment,
                disasmOffset = state.disasmOffset,
                rows = state.disassemblyRows,
                onUpdateDisasmAddressCombined = onUpdateDisasmAddressCombined,
                compactHeight = isCompactHeight,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        // Floating Clamped Window: `original source code` (positioned on right side like Reference Image 2)
        if (state.showSource) {
            val srcW = (workspaceW * 0.39f).coerceIn(240.dp, 420.dp)
            val srcH = (workspaceH * 0.72f).coerceIn(170.dp, 380.dp)
            val initSrcX = with(density) { (workspaceW - srcW - 4.dp).coerceAtLeast(0.dp).toPx() }
            val initSrcY = with(density) { 12.dp.toPx() }
            DraggableFloatingWindow(
                title = "original source code",
                leadingBadge = { RetroCpuChipBadge() },
                initialX = initSrcX,
                initialY = initSrcY,
                width = srcW,
                height = srcH,
                zIndex = sourceZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; sourceZ = topZ },
                onClose = { onToggleWindow("SOURCE") }
            ) {
                OriginalSourcePanel(
                    sourceLines = state.sourceLines,
                    activeLine = state.activeSourceLine,
                    showHeader = false,
                    compactHeight = isCompactHeight,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `flags` (red close X + always-pinned bottom `analyse` button)
        if (state.showFlags) {
            val flagsW = 114.dp
            val flagsH = if (isCompactHeight) 232.dp else 300.dp
            val initFlagsX = with(density) { (workspaceW * 0.48f).coerceAtMost(workspaceW - flagsW).coerceAtLeast(0.dp).toPx() }
            val initFlagsY = with(density) { 4.dp.toPx() }
            DraggableFloatingWindow(
                title = "flags",
                redCloseButton = true,
                initialX = initFlagsX,
                initialY = initFlagsY,
                width = flagsW,
                height = flagsH,
                zIndex = flagsZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; flagsZ = topZ },
                onClose = { onToggleWindow("FLAGS") }
            ) {
                FlagsPanel(
                    regs = state.regs,
                    onSetFlag = onSetFlag,
                    onToggleAnalyser = {
                        topZ += 1f
                        analyserZ = topZ
                        onToggleFlagAnalyser()
                    },
                    isAnalyserOpen = state.showFlagAnalyser,
                    showHeader = false,
                    shortLandscape = isCompactHeight,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `lexical flag analyser` ([F] badge + white sunken text well)
        if (state.showFlagAnalyser) {
            val anW = if (isCompactHeight) 292.dp else 334.dp
            val anH = if (isCompactHeight) 216.dp else 296.dp
            val initAnX = with(density) { (workspaceW * 0.34f).coerceAtMost(workspaceW - anW).coerceAtLeast(0.dp).toPx() }
            val initAnY = with(density) { (workspaceH - anH - 4.dp).coerceAtLeast(0.dp).toPx() }
            DraggableFloatingWindow(
                title = "lexical flag analyser",
                leadingBadge = { FlagAnalyserTitleBadge() },
                initialX = initAnX,
                initialY = initAnY,
                width = anW,
                height = anH,
                zIndex = analyserZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; analyserZ = topZ },
                onClose = onDismissFlagAnalyser
            ) {
                LexicalFlagAnalyserPanel(
                    regs = state.regs,
                    showHeader = false,
                    compactPhone = isCompactHeight,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `extended value viewer`
        if (state.showValueViewer) {
            val vW = 318.dp
            val vH = if (state.valueViewerMode == ExtendedValueMode.WORD) 396.dp else 306.dp
            val initVX = with(density) { (regsWidth + 8.dp).toPx() }
            val initVY = with(density) { 4.dp.toPx() }
            DraggableFloatingWindow(
                title = "extended value viewer",
                redCloseButton = true,
                initialX = initVX,
                initialY = initVY,
                width = vW,
                height = vH,
                zIndex = viewerZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; viewerZ = topZ },
                onClose = onDismissValueViewer
            ) {
                ExtendedValueViewerPanel(
                    regs = state.regs,
                    watchedRegister = state.watchedRegister,
                    mode = state.valueViewerMode,
                    onSelectRegister = onSelectWatchedRegister,
                    onSelectMode = onSelectValueViewerMode,
                    onLiveRegisterValueChange = onLiveRegisterValueChange,
                    showHeader = false,
                    compactPhone = isCompactHeight,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `stack`
        if (state.showStack) {
            val stW = 250.dp
            val stH = if (isCompactHeight) 220.dp else 280.dp
            val initStX = with(density) { (workspaceW * 0.30f).toPx() }
            val initStY = with(density) { 16.dp.toPx() }
            DraggableFloatingWindow(
                title = "stack (SS:SP)",
                initialX = initStX,
                initialY = initStY,
                width = stW,
                height = stH,
                zIndex = stackZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; stackZ = topZ },
                onClose = { onToggleWindow("STACK") }
            ) {
                StackPanel(
                    ss = state.regs.ss,
                    sp = state.regs.sp,
                    rows = state.stackRows,
                    showHeader = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `variables`
        if (state.showVars) {
            val vrW = 320.dp
            val vrH = if (isCompactHeight) 220.dp else 280.dp
            val initVrX = with(density) { (workspaceW * 0.36f).toPx() }
            val initVrY = with(density) { 24.dp.toPx() }
            DraggableFloatingWindow(
                title = "variables (${state.variables.size})",
                initialX = initVrX,
                initialY = initVrY,
                width = vrW,
                height = vrH,
                zIndex = varsZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; varsZ = topZ },
                onClose = { onToggleWindow("VARS") }
            ) {
                VariablesPanel(
                    variables = state.variables,
                    selectedFormat = state.varDisplayFormat,
                    onSelectFormat = onSelectVarFormat,
                    showHeader = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Clamped Window: `emulator screen (80x25)`
        if (state.showScreen) {
            val scW = if (isCompactHeight) 440.dp else 520.dp
            val scH = if (isCompactHeight) 240.dp else 320.dp
            val initScX = with(density) { (regsWidth + 12.dp).toPx() }
            val initScY = with(density) { 8.dp.toPx() }
            DraggableFloatingWindow(
                title = "emulator screen (80x25)",
                initialX = initScX,
                initialY = initScY,
                width = scW,
                height = scH,
                zIndex = screenZ,
                maxContainerWidth = workspaceW,
                maxContainerHeight = workspaceH,
                onBringToFront = { topZ += 1f; screenZ = topZ },
                onClose = { onToggleWindow("SCREEN") },
                headerExtra = {
                    WinClassicButton(
                        text = state.consolePalette.label,
                        onClick = onCycleConsolePalette,
                        minHeight = 18.dp,
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            ) {
                DosConsoleScreenPanel(
                    console = state.console,
                    palette = state.consolePalette,
                    onCyclePalette = onCycleConsolePalette,
                    onSendChar = onSendConsoleChar,
                    onSendLine = onSendConsoleLine,
                    showHeader = false,
                    compactPhone = isCompactHeight,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Exact Reference Image 2 Bottom 8-Button Action Bar:
 * `screen` | `source` | `reset` | `aux` | `vars` | `debug` | `stack` | `flags`
 */
@Composable
private fun EmulatorBottomActionBar(
    state: DebuggerUiState,
    compact: Boolean,
    onToggleWindow: (String) -> Unit,
    onReload: () -> Unit,
    onSingleStep: () -> Unit,
    onStepBack: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onOpenUtilityDialog: (EditorDialog) -> Unit
) {
    var auxMenuOpen by remember { mutableStateOf(false) }
    var debugMenuOpen by remember { mutableStateOf(false) }
    val btnHeight = if (compact) 24.dp else 28.dp
    val btnPad = PaddingValues(horizontal = if (compact) 8.dp else 11.dp, vertical = 2.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Emu8086Colors.DesktopTitleBarBorder)
        )
        WinScrollableToolbarRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.DesktopToolbarBg),
            showScrollCues = true,
            horizontalSpacing = 3.dp,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = if (compact) 2.dp else 3.dp)
        ) {
            WinClassicButton(
                text = "screen",
                active = state.showScreen,
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = { onToggleWindow("SCREEN") },
                tag = "toggle_screen"
            )
            WinClassicButton(
                text = "source",
                active = state.showSource,
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = { onToggleWindow("SOURCE") },
                tag = "toggle_source"
            )
            WinClassicButton(
                text = "reset",
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = onReload,
                tag = "bottom_reset"
            )
            Box {
                WinClassicButton(
                    text = "aux",
                    active = auxMenuOpen || state.showValueViewer,
                    minHeight = btnHeight,
                    contentPadding = btnPad,
                    onClick = { auxMenuOpen = true },
                    tag = "bottom_aux"
                )
                DropdownMenu(
                    expanded = auxMenuOpen,
                    onDismissRequest = { auxMenuOpen = false },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("extended value viewer") { auxMenuOpen = false; onToggleWindow("VIEWER") }
                    EmuMenuItem("multi base convertor") { auxMenuOpen = false; onOpenUtilityDialog(EditorDialog.BASE_CONVERTER) }
                    EmuMenuItem("programmer calculator") { auxMenuOpen = false; onOpenUtilityDialog(EditorDialog.CALCULATOR) }
                    EmuMenuItem("ascii codes table") { auxMenuOpen = false; onOpenUtilityDialog(EditorDialog.ASCII_TABLE) }
                }
            }
            WinClassicButton(
                text = "vars",
                active = state.showVars,
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = { onToggleWindow("VARS") },
                tag = "toggle_vars"
            )
            Box {
                WinClassicButton(
                    text = "debug",
                    active = debugMenuOpen,
                    minHeight = btnHeight,
                    contentPadding = btnPad,
                    onClick = { debugMenuOpen = true },
                    tag = "bottom_debug"
                )
                DropdownMenu(
                    expanded = debugMenuOpen,
                    onDismissRequest = { debugMenuOpen = false },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    EmuMenuItem("single step (F8)", enabled = !state.isRunning && state.status != ExecutionStatus.HALTED && state.status != ExecutionStatus.WAITING_INPUT) {
                        debugMenuOpen = false; onSingleStep()
                    }
                    EmuMenuItem("step back (F6)", enabled = !state.isRunning && state.canStepBack) {
                        debugMenuOpen = false; onStepBack()
                    }
                    EmuMenuItem(if (state.isRunning) "stop" else "run (F5)") {
                        debugMenuOpen = false
                        if (state.isRunning) onStop() else onRun()
                    }
                    EmuMenuItem("reset / reload") { debugMenuOpen = false; onReload() }
                    EmuMenuItem("extended value viewer") { debugMenuOpen = false; onToggleWindow("VIEWER") }
                }
            }
            WinClassicButton(
                text = "stack",
                active = state.showStack,
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = { onToggleWindow("STACK") },
                tag = "toggle_stack"
            )
            WinClassicButton(
                text = "flags",
                active = state.showFlags,
                minHeight = btnHeight,
                contentPadding = btnPad,
                onClick = { onToggleWindow("FLAGS") },
                tag = "toggle_flags"
            )
        }
    }
}
