package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Transform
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core8086.BuiltInExamples
import com.example.core8086.CodeExample
import com.example.ui.EditorDialog
import com.example.ui.EditorUiState
import com.example.ui.dialogs.RetroCpuChipBadge
import com.example.ui.theme.Emu8086Colors
import com.example.ui.theme.EmuMonoFontFamily
import com.example.ui.theme.EmuUiFontFamily
import com.example.ui.theme.WinClassicButton
import com.example.ui.theme.WinClassicHorizontalScrollbar
import com.example.ui.theme.WinClassicVerticalScrollbar
import com.example.ui.theme.WinDesktopTitleBar
import com.example.ui.theme.WinLightStatusBarBackdrop
import com.example.ui.theme.WinScrollableToolbarRow
import com.example.ui.theme.WinToolbarIconButton
import com.example.ui.theme.WinVerticalDivider
import com.example.ui.theme.winBevelRaised
import com.example.ui.theme.winBevelSunken
import com.example.ui.theme.winThinBorder

private val QUICK_KEYS = listOf(
    "TAB", "MOV", "ADD", "SUB", "CMP", "JMP", "INT 21h",
    "AX", "BX", "CX", "DX", ",", "[", "]", ":", ";", "H"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onCodeChange: (TextFieldValue) -> Unit,
    onInsertQuickToken: (String) -> Unit,
    onNewFile: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onImportAsmFile: () -> Unit,
    onSaveWorkspace: () -> Unit,
    onExportAsmFile: () -> Unit,
    onSelectExample: (CodeExample) -> Unit,
    onOpenDialog: (EditorDialog) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onFindNext: () -> Unit,
    onReplaceAll: () -> Unit,
    onToggleInsertMode: () -> Unit,
    onToggleWordWrap: () -> Unit,
    onToggleBookmarkAtCursor: () -> Unit,
    onToggleBookmarkOnLine: (Int) -> Unit,
    onJumpNextBookmark: () -> Unit,
    onClearBookmarks: () -> Unit,
    onCompile: () -> Unit,
    onEmulate: () -> Unit,
    onJumpToLine: (Int) -> Unit
) {
    // STRICT physical phone detection: NEVER use container height because opening the keyboard
    // on a tablet shrinks available height and must NEVER collapse tablet chrome.
    val isPhone = LocalConfiguration.current.smallestScreenWidthDp < 600
    val density = LocalDensity.current
    val isKeyboardVisible = WindowInsets.isImeVisible || WindowInsets.ime.getBottom(density) > 0
    val collapseChromeForPhoneIme = isPhone && isKeyboardVisible
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Emu8086Colors.DesktopToolbarBg)
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
    ) {
        val isCompactHeight = isPhone || maxHeight < 520.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // 0. Always apply status bar safe padding when status bar is visible (tablets / transient peek)
            WinLightStatusBarBackdrop()

            // 1-3. Classic Title Bar, 8-Item Menu Bar & Icon Toolbar:
            //      Auto-collapse ONLY on small phones while soft keyboard is open.
            //      On tablets (!isPhone), ALWAYS stay 100% visible even when keyboard is open.
            if (!collapseChromeForPhoneIme) {
                WinDesktopTitleBar(
                    title = "emu8086 - assembler and microprocessor emulator 4.08",
                    leadingBadge = { RetroCpuChipBadge() },
                    compact = isCompactHeight,
                    trailingContent = {
                        Text(
                            text = "[${state.fileName}${if (state.isDirty) " *" else ""}]",
                            fontFamily = EmuUiFontFamily,
                            fontSize = if (isCompactHeight) 10.sp else 11.sp,
                            color = Emu8086Colors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )

                EditorMenuBar(
                    state = state,
                    compact = isCompactHeight,
                    onNewFile = onNewFile,
                    onOpenWorkspace = onOpenWorkspace,
                    onImportAsmFile = onImportAsmFile,
                    onSaveWorkspace = onSaveWorkspace,
                    onExportAsmFile = onExportAsmFile,
                    onOpenDialog = onOpenDialog,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onToggleFindReplace = onToggleFindReplace,
                    onToggleWordWrap = onToggleWordWrap,
                    onToggleBookmarkAtCursor = onToggleBookmarkAtCursor,
                    onJumpNextBookmark = onJumpNextBookmark,
                    onClearBookmarks = onClearBookmarks,
                    onCompile = onCompile,
                    onEmulate = onEmulate
                )

                EditorToolbar(
                    compact = isCompactHeight,
                    onNewFile = onNewFile,
                    onOpenWorkspace = onOpenWorkspace,
                    onSelectExample = onSelectExample,
                    onOpenExamplesDialog = { onOpenDialog(EditorDialog.EXAMPLES) },
                    onSaveWorkspace = onSaveWorkspace,
                    onSaveAs = { onOpenDialog(EditorDialog.SAVE_AS) },
                    onExportAsmFile = onExportAsmFile,
                    onCompile = onCompile,
                    onEmulate = onEmulate,
                    onCalculator = { onOpenDialog(EditorDialog.CALCULATOR) },
                    onConverter = { onOpenDialog(EditorDialog.BASE_CONVERTER) },
                    onOptions = { onOpenDialog(EditorDialog.OPTIONS) },
                    onHelp = { onOpenDialog(EditorDialog.INSTRUCTION_REF) },
                    onAbout = { onOpenDialog(EditorDialog.ABOUT) }
                )
            }

            // 4. Optional Find & Replace Strip
            if (state.showFindReplace && !collapseChromeForPhoneIme) {
                FindReplaceStrip(
                    findQuery = state.findQuery,
                    replaceQuery = state.replaceQuery,
                    onFindChange = onFindQueryChange,
                    onReplaceChange = onReplaceQueryChange,
                    onFindNext = onFindNext,
                    onReplaceAll = onReplaceAll,
                    onClose = onToggleFindReplace
                )
            }

            // 5. Inline Compile Error Strip (clickable to jump straight to error line)
            if (state.compileErrors.isNotEmpty() && !collapseChromeForPhoneIme) {
                val firstErr = state.compileErrors.first()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Emu8086Colors.SurfaceWhite)
                        .winThinBorder(Emu8086Colors.ErrorRed)
                        .clickable { onJumpToLine(firstErr.lineNumber) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Line ${firstErr.lineNumber}: ${firstErr.message} (${state.compileErrors.size} error${if (state.compileErrors.size > 1) "s" else ""}) — Tap to jump",
                        color = Emu8086Colors.ErrorRed,
                        fontFamily = EmuMonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    WinClassicButton(
                        text = "Details",
                        onClick = { onOpenDialog(EditorDialog.COMPILE_RESULT) },
                        minHeight = 22.dp,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }

            // 6. Main Classic White Code Canvas with Gray Left Strip, 2-Digit Line Numbers & Cursor Auto-Scroll
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Emu8086Colors.SurfaceWhite)
                    .winBevelSunken()
            ) {
                CodeEditorWithClassicGutter(
                    codeValue = state.codeValue,
                    errorLines = state.compileErrors.map { it.lineNumber }.toSet(),
                    bookmarkedLines = state.bookmarkedLines,
                    wordWrapEnabled = state.wordWrap,
                    fontSizeSp = if (isCompactHeight) (state.editorFontSizeSp - 1).coerceAtLeast(11) else state.editorFontSizeSp,
                    isKeyboardVisible = isKeyboardVisible,
                    hideBottomHorizontalScrollbar = collapseChromeForPhoneIme,
                    onToggleBookmarkOnLine = onToggleBookmarkOnLine,
                    onCodeChange = onCodeChange
                )
            }

            // 7. Compact Assembly Quick-Keys Bar: visible directly above soft keyboard with TAB, UNDO,
            //    quick assembly tokens, and pinned right-edge Hide Keyboard (▼) + Emulate (▶) buttons.
            if (isKeyboardVisible) {
                AssemblyQuickKeysBar(
                    canUndo = state.canUndo,
                    compact = isPhone,
                    onInsertToken = onInsertQuickToken,
                    onUndo = onUndo,
                    onHideKeyboard = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    onEmulate = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        onEmulate()
                    }
                )
            }

            // 8. Classic Recessed Desktop Status Bar: line: X | col: Y | INS/OVR | message
            //    Hidden only on small phones while typing to maximize visible code lines.
            if (!collapseChromeForPhoneIme) {
                EditorStatusBar(
                    state = state,
                    compact = isCompactHeight,
                    onToggleInsertMode = onToggleInsertMode
                )
            }
        }
    }
}

@Composable
private fun EditorMenuBar(
    state: EditorUiState,
    compact: Boolean,
    onNewFile: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onImportAsmFile: () -> Unit,
    onSaveWorkspace: () -> Unit,
    onExportAsmFile: () -> Unit,
    onOpenDialog: (EditorDialog) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onToggleWordWrap: () -> Unit,
    onToggleBookmarkAtCursor: () -> Unit,
    onJumpNextBookmark: () -> Unit,
    onClearBookmarks: () -> Unit,
    onCompile: () -> Unit,
    onEmulate: () -> Unit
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
                MenuBarLabel("file", active = openMenu == "FILE", compact = compact, tag = "menu_file") { openMenu = "FILE" }
                DropdownMenu(
                    expanded = openMenu == "FILE",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("new... (Ctrl+N)") { openMenu = null; onNewFile() }
                    MenuItemRow("open workspace file...") { openMenu = null; onOpenWorkspace() }
                    MenuItemRow("open external .asm...") { openMenu = null; onImportAsmFile() }
                    MenuItemRow("save (Ctrl+S)") { openMenu = null; onSaveWorkspace() }
                    MenuItemRow("save as...") { openMenu = null; onOpenDialog(EditorDialog.SAVE_AS) }
                    MenuItemRow("export .asm...") { openMenu = null; onExportAsmFile() }
                    MenuItemRow("examples...") { openMenu = null; onOpenDialog(EditorDialog.EXAMPLES) }
                }
            }

            // edit
            Box {
                MenuBarLabel("edit", active = openMenu == "EDIT", compact = compact, tag = "menu_edit") { openMenu = "EDIT" }
                DropdownMenu(
                    expanded = openMenu == "EDIT",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("undo", enabled = state.canUndo) { openMenu = null; onUndo() }
                    MenuItemRow("redo", enabled = state.canRedo) { openMenu = null; onRedo() }
                    MenuItemRow("find / replace...") { openMenu = null; onToggleFindReplace() }
                    MenuItemRow(if (state.wordWrap) "✓ word wrap" else "word wrap") { openMenu = null; onToggleWordWrap() }
                }
            }

            // bookmarks
            Box {
                MenuBarLabel("bookmarks", active = openMenu == "BOOKMARKS", compact = compact, tag = "menu_bookmarks") { openMenu = "BOOKMARKS" }
                DropdownMenu(
                    expanded = openMenu == "BOOKMARKS",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("toggle bookmark on current line") { openMenu = null; onToggleBookmarkAtCursor() }
                    MenuItemRow("jump to next bookmark (${state.bookmarkedLines.size})", enabled = state.bookmarkedLines.isNotEmpty()) {
                        openMenu = null; onJumpNextBookmark()
                    }
                    MenuItemRow("clear all bookmarks", enabled = state.bookmarkedLines.isNotEmpty()) {
                        openMenu = null; onClearBookmarks()
                    }
                }
            }

            // assembler
            Box {
                MenuBarLabel("assembler", active = openMenu == "ASSEMBLER", compact = compact, tag = "menu_assembler") { openMenu = "ASSEMBLER" }
                DropdownMenu(
                    expanded = openMenu == "ASSEMBLER",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("compile") { openMenu = null; onCompile() }
                    MenuItemRow("compile and load in emulator (F5)") { openMenu = null; onEmulate() }
                }
            }

            // emulator
            Box {
                MenuBarLabel("emulator", active = openMenu == "EMULATOR", compact = compact, tag = "menu_emulator") { openMenu = "EMULATOR" }
                DropdownMenu(
                    expanded = openMenu == "EMULATOR",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("emulate current code (F5)") { openMenu = null; onEmulate() }
                    MenuItemRow("editor options...") { openMenu = null; onOpenDialog(EditorDialog.OPTIONS) }
                }
            }

            // math
            Box {
                MenuBarLabel("math", active = openMenu == "MATH", compact = compact, tag = "menu_math") { openMenu = "MATH" }
                DropdownMenu(
                    expanded = openMenu == "MATH",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("multi base convertor") { openMenu = null; onOpenDialog(EditorDialog.BASE_CONVERTER) }
                    MenuItemRow("programmer calculator") { openMenu = null; onOpenDialog(EditorDialog.CALCULATOR) }
                }
            }

            // ascii codes (direct action matching desktop emu8086)
            MenuBarLabel("ascii codes", active = false, compact = compact, tag = "menu_ascii") {
                openMenu = null
                onOpenDialog(EditorDialog.ASCII_TABLE)
            }

            // help
            Box {
                MenuBarLabel("help", active = openMenu == "HELP", compact = compact, tag = "menu_help") { openMenu = "HELP" }
                DropdownMenu(
                    expanded = openMenu == "HELP",
                    onDismissRequest = { openMenu = null },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("8086 instruction set & interrupts") { openMenu = null; onOpenDialog(EditorDialog.INSTRUCTION_REF) }
                    MenuItemRow("code examples") { openMenu = null; onOpenDialog(EditorDialog.EXAMPLES) }
                    MenuItemRow("about emu8086...") { openMenu = null; onOpenDialog(EditorDialog.ABOUT) }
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
private fun MenuBarLabel(
    label: String,
    active: Boolean,
    compact: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .testTag(tag)
            .background(if (active) Emu8086Colors.ActiveDisasmBlue else Emu8086Colors.DesktopMenuBg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp)
    ) {
        Text(
            text = label,
            color = if (active) Emu8086Colors.ActiveDisasmText else Emu8086Colors.TextPrimary,
            fontFamily = EmuUiFontFamily,
            fontSize = if (compact) 11.sp else 12.sp
        )
    }
}

@Composable
private fun MenuItemRow(text: String, enabled: Boolean = true, onClick: () -> Unit) {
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

@Composable
private fun EditorToolbar(
    compact: Boolean,
    onNewFile: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onSelectExample: (CodeExample) -> Unit,
    onOpenExamplesDialog: () -> Unit,
    onSaveWorkspace: () -> Unit,
    onSaveAs: () -> Unit,
    onExportAsmFile: () -> Unit,
    onCompile: () -> Unit,
    onEmulate: () -> Unit,
    onCalculator: () -> Unit,
    onConverter: () -> Unit,
    onOptions: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit
) {
    var examplesMenuOpen by remember { mutableStateOf(false) }
    var saveMenuOpen by remember { mutableStateOf(false) }
    val dividerHeight = if (compact) 28.dp else 34.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        WinScrollableToolbarRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Emu8086Colors.DesktopToolbarBg),
            showScrollCues = true,
            horizontalSpacing = 1.dp,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = if (compact) 1.dp else 2.dp)
        ) {
            WinToolbarIconButton(
                label = "new",
                icon = Icons.Filled.Description,
                iconTint = Emu8086Colors.TextPrimary,
                compact = compact,
                onClick = onNewFile,
                tag = "toolbar_new"
            )
            WinToolbarIconButton(
                label = "open",
                icon = Icons.Filled.FolderOpen,
                iconTint = Emu8086Colors.WarningAmber,
                compact = compact,
                onClick = onOpenWorkspace,
                tag = "toolbar_open"
            )
            Box {
                WinToolbarIconButton(
                    label = "examples",
                    icon = Icons.Filled.Star,
                    iconTint = Emu8086Colors.WarningAmber,
                    hasDropdown = true,
                    compact = compact,
                    onClick = { examplesMenuOpen = true },
                    tag = "toolbar_examples"
                )
                DropdownMenu(
                    expanded = examplesMenuOpen,
                    onDismissRequest = { examplesMenuOpen = false },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    BuiltInExamples.all.forEach { ex ->
                        MenuItemRow("${ex.title} (${ex.fileName})") {
                            examplesMenuOpen = false
                            onSelectExample(ex)
                        }
                    }
                    MenuItemRow("browse all examples...") {
                        examplesMenuOpen = false
                        onOpenExamplesDialog()
                    }
                }
            }
            Box {
                WinToolbarIconButton(
                    label = "save",
                    icon = Icons.Filled.Save,
                    iconTint = Emu8086Colors.TextPrimary,
                    hasDropdown = true,
                    compact = compact,
                    onClick = { saveMenuOpen = true },
                    tag = "toolbar_save"
                )
                DropdownMenu(
                    expanded = saveMenuOpen,
                    onDismissRequest = { saveMenuOpen = false },
                    modifier = Modifier.background(Emu8086Colors.DesktopMenuBg)
                ) {
                    MenuItemRow("save to workspace") { saveMenuOpen = false; onSaveWorkspace() }
                    MenuItemRow("save as...") { saveMenuOpen = false; onSaveAs() }
                    MenuItemRow("export .asm file...") { saveMenuOpen = false; onExportAsmFile() }
                }
            }

            WinVerticalDivider(height = dividerHeight)

            WinToolbarIconButton(
                label = "compile",
                icon = Icons.Filled.Build,
                iconTint = Emu8086Colors.TitleBarStart,
                compact = compact,
                onClick = onCompile,
                tag = "toolbar_compile"
            )
            WinToolbarIconButton(
                label = "emulate",
                icon = Icons.Filled.PlayArrow,
                iconTint = Emu8086Colors.SuccessGreen,
                compact = compact,
                onClick = onEmulate,
                tag = "toolbar_emulate"
            )

            WinVerticalDivider(height = dividerHeight)

            WinToolbarIconButton(
                label = "calculator",
                icon = Icons.Filled.Calculate,
                iconTint = Emu8086Colors.TitleBarStart,
                compact = compact,
                onClick = onCalculator,
                tag = "toolbar_calculator"
            )
            WinToolbarIconButton(
                label = "convertor",
                icon = Icons.Filled.Transform,
                iconTint = Emu8086Colors.SyntaxString,
                compact = compact,
                onClick = onConverter,
                tag = "toolbar_converter"
            )

            WinVerticalDivider(height = dividerHeight)

            WinToolbarIconButton(
                label = "options",
                icon = Icons.Filled.Settings,
                iconTint = Emu8086Colors.TextSecondary,
                compact = compact,
                onClick = onOptions,
                tag = "toolbar_options"
            )
            WinToolbarIconButton(
                label = "help",
                icon = Icons.Filled.HelpOutline,
                iconTint = Emu8086Colors.WarningAmber,
                compact = compact,
                onClick = onHelp,
                tag = "toolbar_help"
            )
            WinToolbarIconButton(
                label = "about",
                icon = Icons.Filled.Info,
                iconTint = Emu8086Colors.ChipGreen,
                compact = compact,
                onClick = onAbout,
                tag = "toolbar_about"
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Emu8086Colors.BevelShadow)
        )
    }
}

@Composable
private fun FindReplaceStrip(
    findQuery: String,
    replaceQuery: String,
    onFindChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onFindNext: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Emu8086Colors.DesktopMenuBg)
            .winThinBorder()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = Emu8086Colors.TextSecondary,
            modifier = Modifier.size(15.dp)
        )
        BasicTextField(
            value = findQuery,
            onValueChange = onFindChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary),
            modifier = Modifier
                .weight(1f)
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(horizontal = 6.dp, vertical = 3.dp),
            decorationBox = { inner ->
                if (findQuery.isEmpty()) Text("Find...", color = Emu8086Colors.BevelShadow, fontSize = 11.sp)
                inner()
            }
        )
        BasicTextField(
            value = replaceQuery,
            onValueChange = onReplaceChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = EmuMonoFontFamily, fontSize = 12.sp, color = Emu8086Colors.TextPrimary),
            modifier = Modifier
                .weight(1f)
                .background(Emu8086Colors.SurfaceWhite)
                .winBevelSunken()
                .padding(horizontal = 6.dp, vertical = 3.dp),
            decorationBox = { inner ->
                if (replaceQuery.isEmpty()) Text("Replace...", color = Emu8086Colors.BevelShadow, fontSize = 11.sp)
                inner()
            }
        )
        WinClassicButton(text = "Find", onClick = onFindNext, minHeight = 26.dp)
        WinClassicButton(text = "All", onClick = onReplaceAll, minHeight = 26.dp)
        WinClassicButton(
            text = "",
            icon = Icons.Filled.Close,
            iconTint = Emu8086Colors.TextPrimary,
            onClick = onClose,
            minHeight = 26.dp,
            contentPadding = PaddingValues(4.dp)
        )
    }
}

/**
 * Exact Reference Image 1 Editor Canvas with Layout-Accurate Cursor Auto-Scroll:
 * - Far-left narrow gray margin strip (#9E9E9E) showing bookmark dots on click
 * - 2-digit zero-padded gray line numbers (`01`, `02`, ..., `16`) strictly synced to vScroll
 * - Bold monospace syntax-highlighted BasicTextField
 * - Automatically scrolls smoothly to keep the active cursor line clearly visible with
 *   at least 1 line of vertical margin whenever the keyboard opens, viewport resizes, or cursor moves.
 */
@Composable
private fun CodeEditorWithClassicGutter(
    codeValue: TextFieldValue,
    errorLines: Set<Int>,
    bookmarkedLines: Set<Int>,
    wordWrapEnabled: Boolean,
    fontSizeSp: Int,
    isKeyboardVisible: Boolean,
    hideBottomHorizontalScrollbar: Boolean,
    onToggleBookmarkOnLine: (Int) -> Unit,
    onCodeChange: (TextFieldValue) -> Unit
) {
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val density = LocalDensity.current
    val lines = remember(codeValue.text) { codeValue.text.split("\n") }
    val lineCount = lines.size.coerceAtLeast(16)
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var codeViewportWidthPx by remember { mutableIntStateOf(0) }
    val lineHeightSp = (fontSizeSp + 5).sp
    val verticalPadPx = with(density) { 4.dp.toPx() }

    // Auto-scroll vertically & horizontally whenever cursor moves, text changes, keyboard opens, or viewport resizes
    LaunchedEffect(
        codeValue.selection,
        codeValue.text,
        textLayoutResult,
        viewportHeightPx,
        codeViewportWidthPx,
        isKeyboardVisible
    ) {
        val layout = textLayoutResult ?: return@LaunchedEffect
        if (viewportHeightPx <= 0 || layout.layoutInput.text.length != codeValue.text.length) {
            return@LaunchedEffect
        }
        val cursorOffset = codeValue.selection.end.coerceIn(0, codeValue.text.length)
        val cursorRect = layout.getCursorRect(cursorOffset)
        val cursorTop = cursorRect.top + verticalPadPx
        val cursorBottom = cursorRect.bottom + verticalPadPx
        val singleLineHeight = (cursorRect.bottom - cursorRect.top).coerceAtLeast(1f)
        // Maintain at least 1 line of vertical breathing room above/below whenever viewport fits >= 3 lines
        val verticalMargin = if (viewportHeightPx >= singleLineHeight * 3f) {
            singleLineHeight
        } else {
            (singleLineHeight * 0.35f)
        }

        val visibleTop = vScroll.value.toFloat()
        val visibleBottom = visibleTop + viewportHeightPx.toFloat()

        val targetY = when {
            cursorBottom + verticalMargin > visibleBottom ->
                (cursorBottom + verticalMargin - viewportHeightPx).toInt().coerceIn(0, vScroll.maxValue)
            cursorTop - verticalMargin < visibleTop ->
                (cursorTop - verticalMargin).toInt().coerceIn(0, vScroll.maxValue)
            else -> null
        }
        if (targetY != null && targetY != vScroll.value) {
            vScroll.animateScrollTo(targetY)
        }

        if (!wordWrapEnabled && codeViewportWidthPx > 0) {
            val hMargin = with(density) { 28.dp.toPx() }
            val visibleLeft = hScroll.value.toFloat()
            val visibleRight = visibleLeft + codeViewportWidthPx.toFloat()
            val targetX = when {
                cursorRect.right + hMargin > visibleRight ->
                    (cursorRect.right + hMargin - codeViewportWidthPx).toInt().coerceIn(0, hScroll.maxValue)
                cursorRect.left - hMargin < visibleLeft ->
                    (cursorRect.left - hMargin).toInt().coerceIn(0, hScroll.maxValue)
                else -> null
            }
            if (targetX != null && targetX != hScroll.value) {
                hScroll.animateScrollTo(targetX)
            }
        }
    }

    val lineHeightsDp = remember(codeValue.text, textLayoutResult, wordWrapEnabled) {
        if (!wordWrapEnabled) {
            null
        } else {
            val layout = textLayoutResult
            if (layout == null || layout.layoutInput.text.length != codeValue.text.length) {
                null
            } else {
                var offset = 0
                val textLen = codeValue.text.length
                lines.map { lineText ->
                    val startOffset = offset.coerceAtMost(textLen)
                    val endOffset = (offset + lineText.length).coerceAtMost(textLen)
                    offset += lineText.length + 1
                    val startVisual = layout.getLineForOffset(startOffset)
                    val endVisual = layout.getLineForOffset(endOffset)
                    val pxHeight = (layout.getLineBottom(endVisual) - layout.getLineTop(startVisual)).coerceAtLeast(1f)
                    with(density) { pxHeight.toDp() }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Scrollable Editor Body (Margin Strip + 2-digit Gutter + Code Canvas share one vScroll)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { viewportHeightPx = it.height }
                    .verticalScroll(vScroll)
            ) {
                // Far-left classic gray margin strip (#9E9E9E) with clickable bookmark dots
                Column(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .background(Emu8086Colors.EditorMarginStrip)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (lineNo in 1..lineCount) {
                        val rowHeight = lineHeightsDp?.getOrNull(lineNo - 1)
                        val isBookmarked = lineNo in bookmarkedLines
                        Box(
                            modifier = (if (rowHeight != null) Modifier.height(rowHeight) else Modifier.height(with(density) { lineHeightSp.toDp() }))
                                .fillMaxWidth()
                                .clickable { onToggleBookmarkOnLine(lineNo) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBookmarked) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Emu8086Colors.BookmarkBlue)
                                )
                            }
                        }
                    }
                }

                // 2-digit zero-padded gray line numbers (`01`, `02`, ...)
                Column(
                    modifier = Modifier
                        .width(26.dp)
                        .fillMaxHeight()
                        .background(Emu8086Colors.SurfaceWhite)
                        .padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    for (lineNo in 1..lineCount) {
                        val isErr = lineNo in errorLines
                        val rowHeight = lineHeightsDp?.getOrNull(lineNo - 1)
                        Box(
                            modifier = if (rowHeight != null) Modifier.height(rowHeight) else Modifier,
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Text(
                                text = lineNo.toString().padStart(2, '0'),
                                fontFamily = EmuMonoFontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp,
                                fontWeight = if (isErr) FontWeight.Bold else FontWeight.Normal,
                                color = if (isErr) Emu8086Colors.ErrorRed else Emu8086Colors.EditorLineNumberGray
                            )
                        }
                    }
                }

                // Editable bold syntax-highlighted assembly buffer
                val editorBoxModifier = if (wordWrapEnabled) {
                    Modifier
                        .weight(1f)
                        .onSizeChanged { codeViewportWidthPx = it.width }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                } else {
                    Modifier
                        .weight(1f)
                        .onSizeChanged { codeViewportWidthPx = it.width }
                        .horizontalScroll(hScroll)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                }
                Box(modifier = editorBoxModifier) {
                    BasicTextField(
                        value = codeValue,
                        onValueChange = onCodeChange,
                        onTextLayout = { textLayoutResult = it },
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        textStyle = TextStyle(
                            fontFamily = EmuMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = fontSizeSp.sp,
                            lineHeight = lineHeightSp,
                            color = Emu8086Colors.SyntaxDefault
                        ),
                        cursorBrush = SolidColor(Emu8086Colors.TextPrimary),
                        visualTransformation = AsmSyntaxHighlighter.visualTransformation,
                        modifier = Modifier
                            .testTag("code_editor_input")
                            .fillMaxWidth()
                            .padding(
                                end = if (wordWrapEnabled) 4.dp else 48.dp,
                                bottom = if (hideBottomHorizontalScrollbar) 32.dp else 64.dp
                            )
                    )
                }
            }

            // Classic right-edge vertical scrollbar with live thumb & ▲/▼ arrows
            WinClassicVerticalScrollbar(
                fraction = if (vScroll.maxValue > 0) vScroll.value.toFloat() / vScroll.maxValue.toFloat() else 0f,
                modifier = Modifier.fillMaxHeight()
            )
        }

        // Classic bottom horizontal scrollbar (hidden only during compact phone IME typing)
        if (!hideBottomHorizontalScrollbar) {
            WinClassicHorizontalScrollbar(
                fraction = if (hScroll.maxValue > 0) hScroll.value.toFloat() / hScroll.maxValue.toFloat() else 0f,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Compact Assembly Quick-Keys Bar pinned directly above the soft keyboard:
 * - Left horizontally scrollable strip: TAB, UNDO, MOV, ADD, SUB, CMP, JMP, INT 21h, AX..DX, symbols
 * - Right pinned utility cluster: ▼ (Hide Keyboard) + green ▶ (Emulate)
 */
@Composable
private fun AssemblyQuickKeysBar(
    canUndo: Boolean,
    compact: Boolean,
    onInsertToken: (String) -> Unit,
    onUndo: () -> Unit,
    onHideKeyboard: () -> Unit,
    onEmulate: () -> Unit
) {
    val scroll = rememberScrollState()
    val barHeight = if (compact) 30.dp else 34.dp
    val btnHeight = if (compact) 24.dp else 28.dp
    val btnPad = PaddingValues(horizontal = if (compact) 6.dp else 8.dp, vertical = 1.dp)

    Row(
        modifier = Modifier
            .testTag("assembly_quick_keys_bar")
            .fillMaxWidth()
            .height(barHeight)
            .background(Emu8086Colors.ButtonPressed)
            .winBevelRaised()
            .padding(horizontal = 3.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Scrollable quick tokens + TAB & UNDO
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WinClassicButton(
                text = "TAB",
                onClick = { onInsertToken("TAB") },
                minHeight = btnHeight,
                contentPadding = btnPad,
                tag = "quick_key_tab"
            )
            WinClassicButton(
                text = "UNDO",
                enabled = canUndo,
                onClick = onUndo,
                minHeight = btnHeight,
                contentPadding = btnPad,
                tag = "quick_key_undo"
            )
            for (key in QUICK_KEYS.filter { it != "TAB" }) {
                WinClassicButton(
                    text = key,
                    onClick = { onInsertToken(key) },
                    minHeight = btnHeight,
                    contentPadding = btnPad,
                    tag = "quick_key_${key.lowercase().replace(" ", "_")}"
                )
            }
        }

        WinVerticalDivider(height = if (compact) 20.dp else 24.dp)

        // Pinned right-edge Hide Keyboard (▼) button
        WinClassicButton(
            text = "",
            icon = Icons.Filled.KeyboardArrowDown,
            iconTint = Emu8086Colors.TextPrimary,
            iconContentDescription = "Hide keyboard",
            onClick = onHideKeyboard,
            minHeight = btnHeight,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 1.dp),
            tag = "quick_key_hide_keyboard"
        )

        // Pinned right-edge green Emulate (▶) button
        WinClassicButton(
            text = "",
            icon = Icons.Filled.PlayArrow,
            iconTint = Emu8086Colors.SuccessGreen,
            iconContentDescription = "Emulate",
            onClick = onEmulate,
            minHeight = btnHeight,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 1.dp),
            tag = "quick_key_emulate"
        )
    }
}

@Composable
private fun EditorStatusBar(
    state: EditorUiState,
    compact: Boolean,
    onToggleInsertMode: () -> Unit
) {
    val (line, col) = state.cursorLineAndCol
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Emu8086Colors.DesktopToolbarBg)
            .padding(horizontal = 3.dp, vertical = if (compact) 1.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .width(74.dp)
                .winBevelSunken()
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = "line: $line",
                fontFamily = EmuUiFontFamily,
                fontSize = 11.sp,
                color = Emu8086Colors.TextPrimary,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .width(64.dp)
                .winBevelSunken()
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = "col: $col",
                fontFamily = EmuUiFontFamily,
                fontSize = 11.sp,
                color = Emu8086Colors.TextPrimary,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .testTag("insert_mode_toggle")
                .winBevelSunken()
                .clickable(onClick = onToggleInsertMode)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        ) {
            Text(
                text = if (state.insertMode) "INS" else "OVR",
                fontFamily = EmuMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (state.insertMode) Emu8086Colors.TitleBarStart else Emu8086Colors.ErrorRed
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .winBevelSunken()
                .padding(horizontal = 6.dp, vertical = 1.dp)
        ) {
            Text(
                text = state.statusMessage,
                fontFamily = EmuUiFontFamily,
                fontSize = 11.sp,
                color = Emu8086Colors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
