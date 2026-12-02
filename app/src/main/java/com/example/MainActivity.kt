package com.example

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppScreen
import com.example.ui.EditorDialog
import com.example.ui.EmulatorViewModel
import com.example.ui.debugger.DebuggerScreen
import com.example.ui.dialogs.AboutEmu8086Dialog
import com.example.ui.dialogs.AsciiTableDialog
import com.example.ui.dialogs.BaseConverterDialog
import com.example.ui.dialogs.ChooseCodeTemplateDialog
import com.example.ui.dialogs.CompileResultDialog
import com.example.ui.dialogs.DiscardChangesConfirmDialog
import com.example.ui.dialogs.EditorOptionsDialog
import com.example.ui.dialogs.ExamplesDialog
import com.example.ui.dialogs.InstructionReferenceDialog
import com.example.ui.dialogs.ProgrammerCalculatorDialog
import com.example.ui.dialogs.SaveAsDialog
import com.example.ui.dialogs.SavedProgramsDialog
import com.example.ui.editor.EditorScreen
import com.example.ui.theme.Emu8086Theme

class MainActivity : ComponentActivity() {

    private val viewModel: EmulatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light classic emu8086 4.08 status bar & navigation bar with sharp dark system icons
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        applySystemBarAppearance()
        setContent {
            Emu8086Theme {
                Emu8086AppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBarAppearance()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBarAppearance()
        }
    }

    private fun applySystemBarAppearance() {
        val isPhone = resources.configuration.smallestScreenWidthDp < 600
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
            if (isPhone) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.statusBars())
            } else {
                show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    /**
     * Full Hardware / Bluetooth Keyboard Shortcut support:
     * - F5: Compile & Emulate (in Editor) or Run (in Debugger)
     * - F8: Single Step (in Debugger)
     * - F6: Step Back (in Debugger)
     * - Ctrl+S: Save current file to workspace
     * - Ctrl+N: New assembly file
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val screen = viewModel.activeScreen.value
            when (event.keyCode) {
                KeyEvent.KEYCODE_F5 -> {
                    if (screen == AppScreen.EDITOR) viewModel.compileAndEmulate()
                    else viewModel.runProgram()
                    return true
                }
                KeyEvent.KEYCODE_F8 -> {
                    if (screen == AppScreen.DEBUGGER) {
                        viewModel.singleStep()
                        return true
                    }
                }
                KeyEvent.KEYCODE_F6 -> {
                    if (screen == AppScreen.DEBUGGER) {
                        viewModel.stepBack()
                        return true
                    }
                }
                KeyEvent.KEYCODE_S -> {
                    if (event.isCtrlPressed) {
                        viewModel.saveCurrentToWorkspace()
                        return true
                    }
                }
                KeyEvent.KEYCODE_N -> {
                    if (event.isCtrlPressed) {
                        viewModel.requestNewFile()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun Emu8086AppRoot(viewModel: EmulatorViewModel) {
    val context = LocalContext.current
    val screen by viewModel.activeScreen.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val debuggerState by viewModel.debuggerState.collectAsStateWithLifecycle()
    val savedPrograms by viewModel.savedPrograms.collectAsStateWithLifecycle()

    // Zero-permission Android Storage Access Framework (SAF) launchers for .asm import/export
    val openAsmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                val displayName = resolveDisplayName(context.contentResolver, uri) ?: "imported.asm"
                if (content != null) {
                    viewModel.importExternalAsm(displayName, content)
                }
            }
        }
    }

    val exportAsmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(editorState.codeValue.text)
                }
            }
        }
    }

    when (screen) {
        AppScreen.EDITOR -> {
            EditorScreen(
                state = editorState,
                onCodeChange = viewModel::updateCode,
                onInsertQuickToken = viewModel::insertQuickToken,
                onNewFile = viewModel::requestNewFile,
                onOpenWorkspace = { viewModel.openDialog(EditorDialog.SAVED_FILES) },
                onImportAsmFile = { openAsmLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                onSaveWorkspace = {
                    if (editorState.currentProgramId == null) {
                        viewModel.openDialog(EditorDialog.SAVE_AS)
                    } else {
                        viewModel.saveCurrentToWorkspace()
                    }
                },
                onExportAsmFile = { exportAsmLauncher.launch(editorState.fileName) },
                onSelectExample = viewModel::loadExample,
                onOpenDialog = viewModel::openDialog,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onToggleFindReplace = viewModel::toggleFindReplace,
                onFindQueryChange = viewModel::updateFindQuery,
                onReplaceQueryChange = viewModel::updateReplaceQuery,
                onFindNext = viewModel::findNext,
                onReplaceAll = viewModel::replaceAll,
                onToggleInsertMode = viewModel::toggleInsertMode,
                onToggleWordWrap = viewModel::toggleWordWrap,
                onToggleBookmarkAtCursor = viewModel::toggleBookmarkAtCursor,
                onToggleBookmarkOnLine = viewModel::toggleBookmarkOnLine,
                onJumpNextBookmark = viewModel::jumpToNextBookmark,
                onClearBookmarks = viewModel::clearBookmarks,
                onCompile = viewModel::compileOnly,
                onEmulate = viewModel::compileAndEmulate,
                onJumpToLine = viewModel::jumpToLine
            )
        }
        AppScreen.DEBUGGER -> {
            DebuggerScreen(
                state = debuggerState,
                onBackToEditor = viewModel::returnToEditor,
                onReload = viewModel::reloadProgram,
                onSingleStep = viewModel::singleStep,
                onStepBack = viewModel::stepBack,
                onRun = viewModel::runProgram,
                onStop = viewModel::stopRunLoop,
                onStepDelayChange = viewModel::setStepDelay,
                onToggleWindow = viewModel::toggleWindow,
                onSetShowSource = viewModel::setShowSource,
                onOpenUtilityDialog = viewModel::openDialog,
                onExportAsmFile = { exportAsmLauncher.launch(editorState.fileName) },
                onOpenRegisterEditor = viewModel::openRegisterEditor,
                onDismissValueViewer = viewModel::dismissValueViewer,
                onSelectWatchedRegister = viewModel::selectWatchedRegister,
                onSelectValueViewerMode = viewModel::setValueViewerMode,
                onLiveRegisterValueChange = viewModel::updateWatchedRegisterLive,
                onSetFlag = viewModel::setFlag,
                onToggleFlagAnalyser = viewModel::toggleFlagAnalyser,
                onDismissFlagAnalyser = { viewModel.setShowFlagAnalyser(false) },
                onDismissFaultDialog = viewModel::dismissFaultDialog,
                onDismissTerminationDialog = viewModel::dismissTerminationDialog,
                onUpdateMemoryAddressCombined = viewModel::updateMemoryAddressCombined,
                onUpdateDisasmAddressCombined = viewModel::updateDisasmAddressCombined,
                onOpenMemoryByteEditor = viewModel::openMemoryByteEditor,
                onDismissMemoryByteEditor = viewModel::dismissMemoryByteEditor,
                onApplyMemoryByteEdit = viewModel::applyMemoryByteEdit,
                onSelectVarFormat = viewModel::setVarDisplayFormat,
                onCycleConsolePalette = viewModel::cycleConsolePalette,
                onSendConsoleChar = viewModel::sendConsoleChar,
                onSendConsoleLine = viewModel::sendConsoleLine
            )
        }
    }

    // Shared Utility & Editor Dialogs (accessible from both Editor and Debugger menus/aux)
    when (editorState.activeDialog) {
        EditorDialog.NONE -> {}
        EditorDialog.CHOOSE_TEMPLATE -> {
            ChooseCodeTemplateDialog(
                onConfirm = viewModel::confirmTemplateSelection,
                onOpenFasmExample = viewModel::openFasmCompatibilityExample,
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.CONFIRM_DISCARD_FOR_TEMPLATE -> {
            DiscardChangesConfirmDialog(
                fileName = editorState.fileName,
                onConfirmDiscard = viewModel::confirmDiscardAndApplyPending,
                onCancel = viewModel::cancelDiscardConfirmation
            )
        }
        EditorDialog.EXAMPLES -> {
            ExamplesDialog(
                onSelect = { viewModel.loadExample(it) },
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.SAVED_FILES -> {
            SavedProgramsDialog(
                programs = savedPrograms,
                onOpenProgram = { viewModel.loadSavedProgram(it) },
                onDeleteProgram = viewModel::deleteSavedProgram,
                onImportAsm = { openAsmLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                onExportAsm = { exportAsmLauncher.launch(editorState.fileName) },
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.SAVE_AS -> {
            SaveAsDialog(
                initialName = editorState.fileName,
                onSave = { viewModel.saveCurrentToWorkspace(it) },
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.BASE_CONVERTER -> {
            BaseConverterDialog(onDismiss = viewModel::dismissDialog)
        }
        EditorDialog.CALCULATOR -> {
            ProgrammerCalculatorDialog(onDismiss = viewModel::dismissDialog)
        }
        EditorDialog.ASCII_TABLE -> {
            AsciiTableDialog(onDismiss = viewModel::dismissDialog)
        }
        EditorDialog.INSTRUCTION_REF -> {
            InstructionReferenceDialog(onDismiss = viewModel::dismissDialog)
        }
        EditorDialog.COMPILE_RESULT -> {
            CompileResultDialog(
                errors = editorState.compileErrors,
                summary = editorState.compileSummary,
                onJumpToLine = viewModel::jumpToLine,
                onEmulateNow = viewModel::compileAndEmulate,
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.OPTIONS -> {
            EditorOptionsDialog(
                wordWrap = editorState.wordWrap,
                insertMode = editorState.insertMode,
                fontSizeSp = editorState.editorFontSizeSp,
                onToggleWordWrap = viewModel::toggleWordWrap,
                onToggleInsertMode = viewModel::toggleInsertMode,
                onSelectFontSize = viewModel::setEditorFontSize,
                onDismiss = viewModel::dismissDialog
            )
        }
        EditorDialog.ABOUT -> {
            AboutEmu8086Dialog(onDismiss = viewModel::dismissDialog)
        }
    }
}

private fun resolveDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx)
        }
    }
    return uri.lastPathSegment
}
