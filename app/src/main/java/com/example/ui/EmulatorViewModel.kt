package com.example.ui

import android.app.Application
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core8086.Assembler8086
import com.example.core8086.AssemblerError
import com.example.core8086.AssembledProgram
import com.example.core8086.AssemblyResult
import com.example.core8086.BuiltInExamples
import com.example.core8086.CodeExample
import com.example.core8086.CodeTemplateOption
import com.example.core8086.CodeTemplates
import com.example.core8086.ConsoleInputRequest
import com.example.core8086.CpuExecutor8086
import com.example.core8086.CpuRegisters
import com.example.core8086.CpuStateSnapshot
import com.example.core8086.DisassembledRow
import com.example.core8086.Disassembler8086
import com.example.core8086.DosConsoleSnapshot
import com.example.core8086.ExecutionStatus
import com.example.core8086.ExtendedValueConverter
import com.example.core8086.ExtendedValueMode
import com.example.core8086.Memory1MB
import com.example.core8086.VariableDescriptor
import com.example.data.AppDatabase
import com.example.data.ProgramRepository
import com.example.data.SavedProgramEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

enum class AppScreen { EDITOR, DEBUGGER }

enum class EditorDialog {
    NONE,
    CHOOSE_TEMPLATE,
    CONFIRM_DISCARD_FOR_TEMPLATE,
    EXAMPLES,
    SAVED_FILES,
    SAVE_AS,
    BASE_CONVERTER,
    CALCULATOR,
    ASCII_TABLE,
    INSTRUCTION_REF,
    COMPILE_RESULT,
    OPTIONS,
    ABOUT
}

enum class PhoneDebuggerTab(val label: String) {
    CODE("Code"),
    CPU_REGS("CPU & Regs"),
    MEMORY("Memory"),
    FLAGS_STACK("Flags & Stack"),
    CONSOLE("Console")
}

enum class VarDisplayFormat(val label: String) {
    HEX("Hex"),
    UNSIGNED("Unsigned"),
    SIGNED("Signed"),
    BINARY("Bin"),
    ASCII("ASCII")
}

enum class ConsolePalette(val label: String) {
    CLASSIC_GRAY("DOS Gray"),
    PHOSPHOR_GREEN("Green CRT"),
    AMBER_CRT("Amber CRT")
}

/**
 * Authentic IBM CP437 lookup for 0x00..0xFF matching desktop emu8086 memory column glyphs
 * (e.g., 00 -> NULL, B0 -> ░, FE -> ■, C0 -> └, F4 -> ⌠, 90 -> É).
 */
private val CP437_HIGH_CHARS = charArrayOf(
    'Ç', 'ü', 'é', 'â', 'ä', 'à', 'å', 'ç', 'ê', 'ë', 'è', 'ï', 'î', 'ì', 'Ä', 'Å',
    'É', 'æ', 'Æ', 'ô', 'ö', 'ò', 'û', 'ù', 'ÿ', 'Ö', 'Ü', '¢', '£', '¥', '₧', 'ƒ',
    'á', 'í', 'ó', 'ú', 'ñ', 'Ñ', 'ª', 'º', '¿', '⌐', '¬', '½', '¼', '¡', '«', '»',
    '░', '▒', '▓', '│', '┤', '╡', '╢', '╖', '╕', '╣', '║', '╗', '╝', '╜', '╛', '┐',
    '└', '┴', '┬', '├', '─', '┼', '╞', '╟', '╚', '╔', '╩', '╦', '╠', '═', '╬', '╧',
    '╨', '╤', '╥', '╙', '╘', '╒', '╓', '╫', '╪', '┘', '┌', '█', '▄', '▌', '▐', '▀',
    'α', 'ß', 'Γ', 'π', 'Σ', 'σ', 'µ', 'τ', 'Φ', 'Θ', 'Ω', 'δ', '∞', 'φ', 'ε', '∩',
    '≡', '±', '≥', '≤', '⌠', '⌡', '÷', '≈', '°', '∙', '·', '√', 'ⁿ', '²', '■', ' '
)

data class MemoryByteRow(
    val segment: Int,
    val offset: Int,
    val physicalAddress: Int,
    val byteValue: Int
) {
    val segOffHex: String get() = "${Disassembler8086.formatHex16(segment)}:${Disassembler8086.formatHex16(offset)}"
    val physHex5: String get() = "%05X".format(physicalAddress and 0xFFFFF)
    val hexStr: String get() = Disassembler8086.formatHex8(byteValue)
    val decStr: String get() = (byteValue and 0xFF).toString().padStart(3, ' ')
    val decZeroPadded: String get() = (byteValue and 0xFF).toString().padStart(3, '0')
    val asciiChar: Char get() = if (byteValue in 32..126) byteValue.toChar() else '.'
    val cp437Label: String
        get() {
            val b = byteValue and 0xFF
            return when {
                b == 0 -> "NULL"
                b in 32..126 -> b.toChar().toString()
                b >= 128 -> CP437_HIGH_CHARS[b - 128].toString()
                else -> "·"
            }
        }
}

data class StackWordRow(
    val segment: Int,
    val offset: Int,
    val wordValue: Int,
    val isTopOfStack: Boolean
)

data class LiveVariableItem(
    val descriptor: VariableDescriptor,
    val formattedValue: String,
    val addressLabel: String
)

data class EditorUiState(
    val currentProgramId: Long? = null,
    val fileName: String = BuiltInExamples.defaultExample.fileName,
    val codeValue: TextFieldValue = TextFieldValue(BuiltInExamples.defaultExample.code),
    val isDirty: Boolean = false,
    val insertMode: Boolean = true,
    val wordWrap: Boolean = false,
    val editorFontSizeSp: Int = 13,
    val bookmarkedLines: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showFindReplace: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val compileErrors: List<AssemblerError> = emptyList(),
    val compileSummary: String? = null,
    val statusMessage: String = "Ready — Loaded Hello World (INT 21h)",
    val activeDialog: EditorDialog = EditorDialog.NONE
) {
    val cursorLineAndCol: Pair<Int, Int>
        get() {
            val pos = codeValue.selection.start.coerceIn(0, codeValue.text.length)
            var line = 1
            var col = 1
            for (i in 0 until pos) {
                if (codeValue.text[i] == '\n') {
                    line++
                    col = 1
                } else {
                    col++
                }
            }
            return line to col
        }
}

data class DebuggerUiState(
    val programTitle: String = "",
    val regs: CpuStateSnapshot = CpuStateSnapshot(),
    val changedRegs: Set<String> = emptySet(),
    val status: ExecutionStatus = ExecutionStatus.READY,
    val errorMessage: String? = null,
    val terminationMessage: String? = null,
    val isRunning: Boolean = false,
    val stepDelayMs: Int = 0,
    val canStepBack: Boolean = false,
    val historyCount: Int = 0,
    val stepsExecuted: Long = 0L,
    val disasmSegment: Int = Assembler8086.DEFAULT_COM_SEG,
    val disasmOffset: Int = 0x0100,
    val currentInstPhysStart: Int = Memory1MB.physicalAddress(Assembler8086.DEFAULT_COM_SEG, 0x0100),
    val currentInstLength: Int = 1,
    val disassemblyRows: List<DisassembledRow> = emptyList(),
    val activeSourceLine: Int? = null,
    val sourceLines: List<String> = emptyList(),
    val memorySegment: Int = Assembler8086.DEFAULT_COM_SEG,
    val memoryOffset: Int = 0x0100,
    val memoryRows: List<MemoryByteRow> = emptyList(),
    val stackRows: List<StackWordRow> = emptyList(),
    val variables: List<LiveVariableItem> = emptyList(),
    val varDisplayFormat: VarDisplayFormat = VarDisplayFormat.HEX,
    val console: DosConsoleSnapshot = DosConsoleSnapshot.empty(),
    val consolePalette: ConsolePalette = ConsolePalette.CLASSIC_GRAY,
    val showFlags: Boolean = true,
    val showFlagAnalyser: Boolean = false,
    val showStack: Boolean = false,
    val showVars: Boolean = false,
    val showScreen: Boolean = false,
    val showMemory: Boolean = true,
    val showSource: Boolean = true,
    val selectedPhoneTab: PhoneDebuggerTab = PhoneDebuggerTab.CPU_REGS,
    val showValueViewer: Boolean = false,
    val watchedRegister: String = "AX",
    val valueViewerMode: ExtendedValueMode = ExtendedValueMode.WORD,
    val editingMemoryCell: MemoryByteRow? = null,
    val showPhoneVarsSheet: Boolean = false,
    val showFaultDialog: Boolean = false,
    val showTerminationDialog: Boolean = false
)

class EmulatorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProgramRepository(AppDatabase.getInstance(application).programDao())
    private val assembler = Assembler8086()
    private val cpu = CpuExecutor8086()

    val savedPrograms: StateFlow<List<SavedProgramEntity>> = repository.savedPrograms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeScreen = MutableStateFlow(AppScreen.EDITOR)
    val activeScreen: StateFlow<AppScreen> = _activeScreen.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _debuggerState = MutableStateFlow(DebuggerUiState())
    val debuggerState: StateFlow<DebuggerUiState> = _debuggerState.asStateFlow()

    private val undoStack = ArrayDeque<String>(100)
    private val redoStack = ArrayDeque<String>(100)
    private var lastRegSnapshot: CpuStateSnapshot? = null
    private var runJob: Job? = null
    private var pendingTemplateOption: CodeTemplateOption? = null
    private var pendingUseFasm: Boolean = false
    private var pendingExampleToLoad: CodeExample? = null

    // --- Editor Operations ---

    fun updateCode(newValue: TextFieldValue) {
        val prev = _editorState.value.codeValue
        var adjusted = newValue

        // Support Overwrite mode (OVR) when inserting a single character
        if (!_editorState.value.insertMode &&
            newValue.text.length == prev.text.length + 1 &&
            prev.selection.collapsed &&
            prev.selection.start < prev.text.length &&
            prev.text[prev.selection.start] != '\n'
        ) {
            val insPos = prev.selection.start
            val insertedChar = newValue.text[insPos]
            val replaced = prev.text.substring(0, insPos) + insertedChar + prev.text.substring(insPos + 1)
            adjusted = TextFieldValue(replaced, TextRange(insPos + 1))
        }

        if (adjusted.text != prev.text) {
            if (undoStack.size >= 80) undoStack.removeFirst()
            undoStack.addLast(prev.text)
            redoStack.clear()
        }

        _editorState.update {
            it.copy(
                codeValue = adjusted,
                isDirty = it.isDirty || (adjusted.text != prev.text),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                compileErrors = if (adjusted.text != prev.text) emptyList() else it.compileErrors
            )
        }
    }

    fun insertQuickToken(token: String) {
        val current = _editorState.value.codeValue
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(0, current.text.length)
        val insertion = when (token) {
            "TAB" -> "    "
            ",", "[", "]", ":", ";", "H" -> token
            else -> "$token "
        }
        val newText = current.text.substring(0, start) + insertion + current.text.substring(end)
        val newCursor = start + insertion.length
        updateCode(TextFieldValue(newText, TextRange(newCursor)))
    }

    fun undo() {
        val previousText = undoStack.removeLastOrNull() ?: return
        val currentText = _editorState.value.codeValue.text
        redoStack.addLast(currentText)
        _editorState.update {
            it.copy(
                codeValue = TextFieldValue(previousText, TextRange(previousText.length)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true
            )
        }
    }

    fun redo() {
        val nextText = redoStack.removeLastOrNull() ?: return
        val currentText = _editorState.value.codeValue.text
        undoStack.addLast(currentText)
        _editorState.update {
            it.copy(
                codeValue = TextFieldValue(nextText, TextRange(nextText.length)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true
            )
        }
    }

    fun toggleInsertMode() {
        _editorState.update { it.copy(insertMode = !it.insertMode) }
    }

    fun toggleFindReplace() {
        _editorState.update { it.copy(showFindReplace = !it.showFindReplace) }
    }

    fun updateFindQuery(q: String) {
        _editorState.update { it.copy(findQuery = q) }
    }

    fun updateReplaceQuery(q: String) {
        _editorState.update { it.copy(replaceQuery = q) }
    }

    fun findNext() {
        val st = _editorState.value
        val q = st.findQuery
        if (q.isEmpty()) return
        val text = st.codeValue.text
        val startFrom = (st.codeValue.selection.max).coerceIn(0, text.length)
        var idx = text.indexOf(q, startIndex = startFrom, ignoreCase = true)
        if (idx == -1) idx = text.indexOf(q, startIndex = 0, ignoreCase = true)
        if (idx != -1) {
            _editorState.update {
                it.copy(
                    codeValue = it.codeValue.copy(selection = TextRange(idx, idx + q.length)),
                    statusMessage = "Found '$q'"
                )
            }
        } else {
            _editorState.update { it.copy(statusMessage = "Not found: '$q'") }
        }
    }

    fun replaceAll() {
        val st = _editorState.value
        val q = st.findQuery
        if (q.isEmpty()) return
        val replaced = st.codeValue.text.replace(q, st.replaceQuery, ignoreCase = true)
        if (replaced != st.codeValue.text) {
            updateCode(TextFieldValue(replaced, TextRange(0)))
            _editorState.update { it.copy(statusMessage = "Replaced all occurrences of '$q'") }
        }
    }

    fun requestNewFile() {
        stopRunLoop()
        _editorState.update { it.copy(activeDialog = EditorDialog.CHOOSE_TEMPLATE) }
    }

    fun confirmTemplateSelection(option: CodeTemplateOption, useFasmSyntax: Boolean) {
        if (option == CodeTemplateOption.THE_EMULATOR) {
            _editorState.update { it.copy(activeDialog = EditorDialog.NONE) }
            launchEmptyEmulator()
            return
        }
        if (_editorState.value.isDirty) {
            pendingTemplateOption = option
            pendingUseFasm = useFasmSyntax
            pendingExampleToLoad = null
            _editorState.update { it.copy(activeDialog = EditorDialog.CONFIRM_DISCARD_FOR_TEMPLATE) }
        } else {
            applyTemplateNow(option, useFasmSyntax)
        }
    }

    fun openFasmCompatibilityExample() {
        val fasmEx = BuiltInExamples.all.firstOrNull { it.id == "fasm_compatibility" } ?: return
        if (_editorState.value.isDirty) {
            pendingExampleToLoad = fasmEx
            pendingTemplateOption = null
            _editorState.update { it.copy(activeDialog = EditorDialog.CONFIRM_DISCARD_FOR_TEMPLATE) }
        } else {
            loadExample(fasmEx)
            _activeScreen.value = AppScreen.EDITOR
        }
    }

    fun confirmDiscardAndApplyPending() {
        val ex = pendingExampleToLoad
        val opt = pendingTemplateOption
        val fasm = pendingUseFasm
        pendingExampleToLoad = null
        pendingTemplateOption = null
        pendingUseFasm = false
        when {
            ex != null -> {
                loadExample(ex)
                _activeScreen.value = AppScreen.EDITOR
            }
            opt != null -> applyTemplateNow(opt, fasm)
            else -> dismissDialog()
        }
    }

    fun cancelDiscardConfirmation() {
        pendingExampleToLoad = null
        pendingTemplateOption = null
        pendingUseFasm = false
        _editorState.update { it.copy(activeDialog = EditorDialog.CHOOSE_TEMPLATE) }
    }

    private fun applyTemplateNow(option: CodeTemplateOption, useFasmSyntax: Boolean) {
        stopRunLoop()
        undoStack.clear()
        redoStack.clear()
        val (fileName, code) = CodeTemplates.buildTemplate(option, useFasmSyntax)
        val label = when (option) {
            CodeTemplateOption.COM_TEMPLATE -> "COM template"
            CodeTemplateOption.EXE_TEMPLATE -> "EXE template"
            CodeTemplateOption.BIN_TEMPLATE -> "BIN template"
            CodeTemplateOption.BOOT_TEMPLATE -> "BOOT template"
            CodeTemplateOption.EMPTY_WORKSPACE -> "empty workspace"
            CodeTemplateOption.THE_EMULATOR -> "emulator"
        }
        val fasmSuffix = if (useFasmSyntax) " (#fasm#)" else ""
        _editorState.value = EditorUiState(
            currentProgramId = null,
            fileName = fileName,
            codeValue = TextFieldValue(code, TextRange(code.length)),
            isDirty = false,
            statusMessage = "Loaded $label$fasmSuffix",
            activeDialog = EditorDialog.NONE
        )
        _activeScreen.value = AppScreen.EDITOR
    }

    private fun launchEmptyEmulator() {
        stopRunLoop()
        cpu.loadDefaultEmptyState()
        lastRegSnapshot = null
        _debuggerState.update {
            it.copy(
                programTitle = "8086 Emulator (Default RAM)",
                memorySegment = Assembler8086.DEFAULT_COM_SEG,
                memoryOffset = 0x0100,
                showFlags = true,
                showFlagAnalyser = false,
                showScreen = false,
                showVars = false,
                showFaultDialog = false,
                showTerminationDialog = false,
                selectedPhoneTab = PhoneDebuggerTab.CPU_REGS
            )
        }
        refreshDebuggerSnapshot(detectRegChanges = false)
        _activeScreen.value = AppScreen.DEBUGGER
    }

    fun loadExample(example: CodeExample) {
        stopRunLoop()
        undoStack.clear()
        redoStack.clear()
        _editorState.value = EditorUiState(
            currentProgramId = null,
            fileName = example.fileName,
            codeValue = TextFieldValue(example.code),
            statusMessage = "Loaded example: ${example.title}"
        )
    }

    fun loadSavedProgram(entity: SavedProgramEntity) {
        stopRunLoop()
        undoStack.clear()
        redoStack.clear()
        _editorState.value = EditorUiState(
            currentProgramId = entity.id,
            fileName = entity.title,
            codeValue = TextFieldValue(entity.code),
            statusMessage = "Opened ${entity.title} from workspace"
        )
    }

    fun importExternalAsm(name: String, content: String) {
        stopRunLoop()
        undoStack.clear()
        redoStack.clear()
        _editorState.value = EditorUiState(
            currentProgramId = null,
            fileName = name.ifBlank { "imported.asm" },
            codeValue = TextFieldValue(content),
            isDirty = true,
            statusMessage = "Imported $name"
        )
    }

    fun saveCurrentToWorkspace(customName: String? = null) {
        val st = _editorState.value
        val targetName = (customName ?: st.fileName).trim().ifEmpty { "untitled.asm" }
            .let { if (it.endsWith(".asm", ignoreCase = true)) it else "$it.asm" }
        viewModelScope.launch {
            val savedId = repository.saveProgram(st.currentProgramId, targetName, st.codeValue.text)
            _editorState.update {
                it.copy(
                    currentProgramId = savedId,
                    fileName = targetName,
                    isDirty = false,
                    activeDialog = EditorDialog.NONE,
                    statusMessage = "Saved '$targetName' to local workspace"
                )
            }
        }
    }

    fun deleteSavedProgram(id: Long) {
        viewModelScope.launch {
            repository.deleteProgram(id)
            _editorState.update {
                if (it.currentProgramId == id) it.copy(currentProgramId = null, isDirty = true)
                else it
            }
        }
    }

    fun openDialog(dialog: EditorDialog) {
        _editorState.update { it.copy(activeDialog = dialog) }
    }

    fun dismissDialog() {
        _editorState.update { it.copy(activeDialog = EditorDialog.NONE) }
    }

    fun jumpToLine(lineNumber: Int) {
        val text = _editorState.value.codeValue.text
        var currentLine = 1
        var offset = 0
        for (i in text.indices) {
            if (currentLine == lineNumber) {
                offset = i
                break
            }
            if (text[i] == '\n') currentLine++
        }
        _editorState.update {
            it.copy(
                codeValue = it.codeValue.copy(selection = TextRange(offset)),
                activeDialog = EditorDialog.NONE
            )
        }
    }

    fun toggleBookmarkOnLine(lineNumber: Int) {
        _editorState.update { st ->
            val updated = if (lineNumber in st.bookmarkedLines) {
                st.bookmarkedLines - lineNumber
            } else {
                st.bookmarkedLines + lineNumber
            }
            st.copy(
                bookmarkedLines = updated,
                statusMessage = if (lineNumber in updated) "Bookmark added on line $lineNumber" else "Bookmark removed from line $lineNumber"
            )
        }
    }

    fun toggleBookmarkAtCursor() {
        val (line, _) = _editorState.value.cursorLineAndCol
        toggleBookmarkOnLine(line)
    }

    fun jumpToNextBookmark() {
        val st = _editorState.value
        val sorted = st.bookmarkedLines.sorted()
        if (sorted.isEmpty()) {
            _editorState.update { it.copy(statusMessage = "No bookmarks set — tap left margin or use Bookmarks menu") }
            return
        }
        val (curLine, _) = st.cursorLineAndCol
        val target = sorted.firstOrNull { it > curLine } ?: sorted.first()
        jumpToLine(target)
        _editorState.update { it.copy(statusMessage = "Jumped to bookmark on line $target") }
    }

    fun clearBookmarks() {
        _editorState.update { it.copy(bookmarkedLines = emptySet(), statusMessage = "All bookmarks cleared") }
    }

    fun toggleWordWrap() {
        _editorState.update { it.copy(wordWrap = !it.wordWrap) }
    }

    fun setEditorFontSize(sizeSp: Int) {
        _editorState.update { it.copy(editorFontSizeSp = sizeSp.coerceIn(10, 18)) }
    }

    // --- Assemble & Launch Emulator ---

    fun compileOnly() {
        when (val result = assembler.assemble(_editorState.value.codeValue.text)) {
            is AssemblyResult.Failure -> {
                _editorState.update {
                    it.copy(
                        compileErrors = result.errors,
                        compileSummary = null,
                        activeDialog = EditorDialog.COMPILE_RESULT,
                        statusMessage = "Assembly failed with ${result.errors.size} error(s)"
                    )
                }
            }
            is AssemblyResult.Success -> {
                val p = result.program
                val fmt = if (p.isComFormat) ".COM" else ".EXE"
                val summary = "Assembly succeeded ($fmt format)\n" +
                    "Code Segment: ${Disassembler8086.formatHex16(p.initialCs)}h  " +
                    "Entry IP: ${Disassembler8086.formatHex16(p.initialIp)}h\n" +
                    "Machine Code & Data Size: ${p.totalSizeBytes} bytes\n" +
                    "Variables Defined: ${p.variables.size}  |  Symbols: ${p.symbols.size}"
                _editorState.update {
                    it.copy(
                        compileErrors = emptyList(),
                        compileSummary = summary,
                        activeDialog = EditorDialog.COMPILE_RESULT,
                        statusMessage = "Compiled cleanly (${p.totalSizeBytes} bytes)"
                    )
                }
            }
        }
    }

    fun compileAndEmulate() {
        stopRunLoop()
        when (val result = assembler.assemble(_editorState.value.codeValue.text)) {
            is AssemblyResult.Failure -> {
                _editorState.update {
                    it.copy(
                        compileErrors = result.errors,
                        compileSummary = null,
                        activeDialog = EditorDialog.COMPILE_RESULT,
                        statusMessage = "Cannot emulate: ${result.errors.size} assembly error(s)"
                    )
                }
            }
            is AssemblyResult.Success -> {
                val prog = result.program
                cpu.loadProgram(prog)
                lastRegSnapshot = null
                val srcText = _editorState.value.codeValue.text
                val hasConsoleInterrupt = srcText.contains("INT 21", ignoreCase = true) ||
                    srcText.contains("INT 10", ignoreCase = true) ||
                    srcText.contains("INT 16", ignoreCase = true) ||
                    srcText.contains("B800", ignoreCase = true) ||
                    srcText.contains("emu8086.inc", ignoreCase = true)
                _editorState.update {
                    it.copy(
                        compileErrors = emptyList(),
                        statusMessage = "Emulating ${_editorState.value.fileName}"
                    )
                }
                _debuggerState.update {
                    it.copy(
                        programTitle = _editorState.value.fileName,
                        memorySegment = prog.initialCs,
                        memoryOffset = prog.initialIp,
                        disasmSegment = prog.initialCs,
                        disasmOffset = prog.initialIp,
                        showScreen = hasConsoleInterrupt,
                        showVars = false,
                        showFaultDialog = false,
                        showTerminationDialog = false,
                        selectedPhoneTab = PhoneDebuggerTab.CPU_REGS
                    )
                }
                refreshDebuggerSnapshot(detectRegChanges = false)
                _activeScreen.value = AppScreen.DEBUGGER
            }
        }
    }

    fun returnToEditor() {
        stopRunLoop()
        _activeScreen.value = AppScreen.EDITOR
    }

    // --- Debugger Controls ---

    fun reloadProgram() {
        stopRunLoop()
        cpu.reload()
        lastRegSnapshot = null
        val prog = cpu.loadedProgram
        _debuggerState.update {
            it.copy(
                memorySegment = prog?.initialCs ?: it.memorySegment,
                memoryOffset = prog?.initialIp ?: it.memoryOffset,
                disasmSegment = prog?.initialCs ?: it.disasmSegment,
                disasmOffset = prog?.initialIp ?: it.disasmOffset,
                showFaultDialog = false,
                showTerminationDialog = false
            )
        }
        refreshDebuggerSnapshot(detectRegChanges = false)
    }

    fun singleStep() {
        if (_debuggerState.value.isRunning) return
        val wasHalted = cpu.halted
        val prevRegs = cpu.regs.snapshot()
        val prevConsoleLines = cpu.console.getOutputTrimmed()
        // Single Step intentionally skips INT 15h AH=86h microsecond waits for instant debugging
        cpu.step()
        lastRegSnapshot = prevRegs
        val consoleChanged = cpu.console.getOutputTrimmed() != prevConsoleLines || cpu.isWaitingForInput
        val justTerminated = !wasHalted && cpu.halted && cpu.terminationMessage != null
        refreshDebuggerSnapshot(
            detectRegChanges = true,
            autoRevealConsole = consoleChanged,
            revealFaultIfError = cpu.errorMessage != null,
            revealTerminationIfHalted = justTerminated
        )
    }

    fun stepBack() {
        if (_debuggerState.value.isRunning) return
        val prevRegs = cpu.regs.snapshot()
        if (cpu.stepBack()) {
            lastRegSnapshot = prevRegs
            _debuggerState.update { it.copy(showFaultDialog = false, showTerminationDialog = false) }
            refreshDebuggerSnapshot(detectRegChanges = true)
        }
    }

    fun runProgram() {
        if (_debuggerState.value.isRunning) return
        if (cpu.halted || cpu.errorMessage != null) {
            cpu.reload()
            lastRegSnapshot = null
        }
        val wasHaltedAtStart = cpu.halted
        _debuggerState.update { it.copy(isRunning = true, showTerminationDialog = false) }

        runJob = viewModelScope.launch {
            var safetySteps = 0
            val maxBatchRun = 200_000
            while (isActive && !cpu.halted && cpu.errorMessage == null && !cpu.isWaitingForInput && safetySteps < maxBatchRun) {
                val delayMs = _debuggerState.value.stepDelayMs
                val prevRegs = cpu.regs.snapshot()
                val prevConsole = cpu.console.getOutputTrimmed()

                if (delayMs <= 0) {
                    var chunk = 0
                    var biosWaitMicros = 0L
                    while (chunk < 64 && !cpu.halted && cpu.errorMessage == null && !cpu.isWaitingForInput && safetySteps < maxBatchRun) {
                        cpu.step()
                        chunk++
                        safetySteps++
                        if (cpu.lastRequestedDelayMicros > 0L) {
                            biosWaitMicros = cpu.lastRequestedDelayMicros
                            break
                        }
                    }
                    lastRegSnapshot = prevRegs
                    val consoleChanged = cpu.console.getOutputTrimmed() != prevConsole || cpu.isWaitingForInput
                    refreshDebuggerSnapshot(detectRegChanges = true, autoRevealConsole = consoleChanged)
                    if (biosWaitMicros > 0L) {
                        // INT 15h AH=86h wait capped at 2 seconds during Run, interruptible via Stop
                        delay((biosWaitMicros / 1000L).coerceIn(1L, 2000L))
                    } else {
                        yield()
                    }
                } else {
                    cpu.step()
                    safetySteps++
                    val biosWaitMicros = cpu.lastRequestedDelayMicros
                    lastRegSnapshot = prevRegs
                    val consoleChanged = cpu.console.getOutputTrimmed() != prevConsole || cpu.isWaitingForInput
                    refreshDebuggerSnapshot(detectRegChanges = true, autoRevealConsole = consoleChanged)
                    if (biosWaitMicros > 0L) {
                        delay((biosWaitMicros / 1000L).coerceIn(1L, 2000L))
                    } else {
                        delay(delayMs.toLong())
                    }
                }
            }
            val justTerminated = !wasHaltedAtStart && cpu.halted && cpu.terminationMessage != null
            _debuggerState.update { it.copy(isRunning = false) }
            refreshDebuggerSnapshot(
                detectRegChanges = true,
                autoRevealConsole = cpu.isWaitingForInput,
                revealFaultIfError = cpu.errorMessage != null,
                revealTerminationIfHalted = justTerminated
            )
        }
    }

    fun stopRunLoop() {
        runJob?.cancel()
        runJob = null
        _debuggerState.update { it.copy(isRunning = false) }
    }

    fun setStepDelay(ms: Int) {
        _debuggerState.update { it.copy(stepDelayMs = ms.coerceIn(0, 2000)) }
    }

    // --- Live CPU / Flags / Memory Mutation ---

    fun openRegisterEditor(regName: String) {
        val wordReg = ExtendedValueConverter.mapToWordRegister(regName)
        _debuggerState.update {
            it.copy(
                showValueViewer = true,
                watchedRegister = wordReg,
                valueViewerMode = ExtendedValueMode.WORD
            )
        }
    }

    fun dismissValueViewer() {
        _debuggerState.update { it.copy(showValueViewer = false) }
    }

    fun selectWatchedRegister(regName: String) {
        val upper = regName.uppercase()
        _debuggerState.update { st ->
            val validList = if (st.valueViewerMode == ExtendedValueMode.WORD) {
                ExtendedValueConverter.WORD_REGISTERS
            } else {
                ExtendedValueConverter.BYTE_REGISTERS
            }
            if (upper in validList) st.copy(watchedRegister = upper) else st
        }
    }

    fun setValueViewerMode(mode: ExtendedValueMode) {
        _debuggerState.update { st ->
            val mappedReg = if (mode == ExtendedValueMode.WORD) {
                ExtendedValueConverter.mapToWordRegister(st.watchedRegister)
            } else {
                ExtendedValueConverter.mapToByteRegister(st.watchedRegister)
            }
            st.copy(
                valueViewerMode = mode,
                watchedRegister = mappedReg
            )
        }
    }

    fun updateWatchedRegisterLive(regName: String, newValue: Int) {
        if (_debuggerState.value.isRunning) {
            stopRunLoop()
        }
        val prev = cpu.regs.snapshot()
        cpu.regs.setRegisterByName(regName, newValue)
        lastRegSnapshot = prev
        refreshDebuggerSnapshot(detectRegChanges = true)
    }

    fun toggleFlag(flagName: String) {
        stopRunLoop()
        val prev = cpu.regs.snapshot()
        cpu.regs.toggleFlagByName(flagName)
        lastRegSnapshot = prev
        refreshDebuggerSnapshot(detectRegChanges = true)
    }

    fun setFlag(flagName: String, value: Boolean) {
        stopRunLoop()
        val prev = cpu.regs.snapshot()
        cpu.regs.setFlagByName(flagName, value)
        lastRegSnapshot = prev
        refreshDebuggerSnapshot(detectRegChanges = true)
    }

    fun toggleFlagAnalyser() {
        _debuggerState.update { it.copy(showFlagAnalyser = !it.showFlagAnalyser) }
    }

    fun setShowFlagAnalyser(show: Boolean) {
        _debuggerState.update { it.copy(showFlagAnalyser = show) }
    }

    fun dismissFaultDialog() {
        _debuggerState.update { it.copy(showFaultDialog = false) }
    }

    fun dismissTerminationDialog() {
        _debuggerState.update { it.copy(showTerminationDialog = false) }
    }

    fun updateMemoryViewAddress(segRaw: String, offRaw: String): Boolean {
        val seg = CpuRegisters.parseNumericInput(segRaw, preferHex = true) ?: return false
        val off = CpuRegisters.parseNumericInput(offRaw, preferHex = true) ?: return false
        _debuggerState.update {
            it.copy(memorySegment = seg and 0xFFFF, memoryOffset = off and 0xFFFF)
        }
        refreshDebuggerSnapshot(detectRegChanges = false)
        return true
    }

    fun updateMemoryAddressCombined(segOffRaw: String): Boolean {
        val parts = segOffRaw.trim().split(":")
        if (parts.size != 2) return false
        return updateMemoryViewAddress(parts[0], parts[1])
    }

    fun updateDisasmAddressCombined(segOffRaw: String): Boolean {
        val parts = segOffRaw.trim().split(":")
        if (parts.size != 2) return false
        val seg = CpuRegisters.parseNumericInput(parts[0], preferHex = true) ?: return false
        val off = CpuRegisters.parseNumericInput(parts[1], preferHex = true) ?: return false
        _debuggerState.update {
            it.copy(disasmSegment = seg and 0xFFFF, disasmOffset = off and 0xFFFF)
        }
        refreshDebuggerSnapshot(detectRegChanges = false)
        return true
    }

    fun setShowSource(show: Boolean) {
        _debuggerState.update { it.copy(showSource = show) }
    }

    fun openMemoryByteEditor(row: MemoryByteRow) {
        stopRunLoop()
        _debuggerState.update { it.copy(editingMemoryCell = row) }
    }

    fun dismissMemoryByteEditor() {
        _debuggerState.update { it.copy(editingMemoryCell = null) }
    }

    fun applyMemoryByteEdit(row: MemoryByteRow, rawValue: String): String? {
        val parsed = CpuRegisters.parseNumericInput(rawValue, preferHex = true)
            ?: return "Enter a valid byte value (Hex, Dec, or Bin)."
        cpu.memory.writeByte(row.segment, row.offset, parsed and 0xFF)
        _debuggerState.update { it.copy(editingMemoryCell = null) }
        refreshDebuggerSnapshot(detectRegChanges = false)
        return null
    }

    fun setVarDisplayFormat(format: VarDisplayFormat) {
        _debuggerState.update { it.copy(varDisplayFormat = format) }
        refreshDebuggerSnapshot(detectRegChanges = false)
    }

    fun cycleConsolePalette() {
        val next = when (_debuggerState.value.consolePalette) {
            ConsolePalette.CLASSIC_GRAY -> ConsolePalette.PHOSPHOR_GREEN
            ConsolePalette.PHOSPHOR_GREEN -> ConsolePalette.AMBER_CRT
            ConsolePalette.AMBER_CRT -> ConsolePalette.CLASSIC_GRAY
        }
        _debuggerState.update { it.copy(consolePalette = next) }
    }

    // --- Interactive DOS Console Input ---

    fun sendConsoleChar(ch: Char) {
        val wasWaiting = cpu.isWaitingForInput
        if (!wasWaiting) return
        val prev = cpu.regs.snapshot()
        cpu.submitConsoleChar(ch)
        lastRegSnapshot = prev
        refreshDebuggerSnapshot(detectRegChanges = true)
    }

    fun sendConsoleLine(line: String, autoContinue: Boolean = true) {
        if (!cpu.isWaitingForInput) return
        val prev = cpu.regs.snapshot()
        cpu.submitConsoleText(line, sendEnter = true)
        lastRegSnapshot = prev
        refreshDebuggerSnapshot(detectRegChanges = true)
        if (autoContinue && !cpu.isWaitingForInput && !cpu.halted) {
            runProgram()
        }
    }

    // --- Window Toggles & Tabs ---

    fun toggleWindow(which: String) {
        _debuggerState.update {
            when (which) {
                "FLAGS" -> it.copy(showFlags = !it.showFlags)
                "VIEWER" -> it.copy(showValueViewer = !it.showValueViewer)
                "STACK" -> it.copy(showStack = !it.showStack)
                "VARS" -> it.copy(showVars = !it.showVars)
                "SCREEN" -> it.copy(showScreen = !it.showScreen)
                "MEMORY" -> it.copy(showMemory = !it.showMemory)
                "SOURCE" -> it.copy(showSource = !it.showSource)
                else -> it
            }
        }
    }

    fun selectPhoneTab(tab: PhoneDebuggerTab) {
        _debuggerState.update { it.copy(selectedPhoneTab = tab) }
    }

    fun setShowPhoneVarsSheet(show: Boolean) {
        _debuggerState.update { it.copy(showPhoneVarsSheet = show) }
    }

    // --- Snapshot Builder ---

    private fun refreshDebuggerSnapshot(
        detectRegChanges: Boolean,
        autoRevealConsole: Boolean = false,
        revealFaultIfError: Boolean = false,
        revealTerminationIfHalted: Boolean = false
    ) {
        val prog = cpu.loadedProgram
        val curRegs = cpu.regs.snapshot()
        val changed = if (detectRegChanges) curRegs.changedRegistersFrom(lastRegSnapshot) else emptySet()

        val addrMap = prog?.addressToSourceLine ?: emptyMap()
        val curPhys = Memory1MB.physicalAddress(curRegs.cs, curRegs.ip)
        val activeLine = addrMap[curPhys]

        // Build Disassembly list starting cleanly from program start (or around CS:IP / manual disasm address)
        val curState = _debuggerState.value
        val disasmSeg = if (curState.disasmSegment == curRegs.cs) curRegs.cs else curState.disasmSegment
        val disasmStartIp = if (disasmSeg == curRegs.cs && prog != null && curRegs.cs == prog.initialCs) {
            if (curRegs.ip >= prog.initialIp && (curRegs.ip - prog.initialIp) < 120) prog.initialIp
            else curRegs.ip
        } else if (disasmSeg == curRegs.cs) {
            curRegs.ip
        } else {
            curState.disasmOffset
        }
        val disasmRows = Disassembler8086.disassembleWindow(
            memory = cpu.memory,
            cs = disasmSeg,
            startIp = disasmStartIp,
            rowCount = 56,
            addressToSourceLine = addrMap
        ).let { rows ->
            if (disasmSeg == curRegs.cs && rows.none { it.offset == curRegs.ip && it.segment == curRegs.cs }) {
                Disassembler8086.disassembleWindow(cpu.memory, curRegs.cs, curRegs.ip, 48, addrMap)
            } else {
                rows
            }
        }

        // Exact current executing instruction length so Memory column highlights ALL bytes in #0000FF
        val activeDisasm = disasmRows.firstOrNull { it.segment == curRegs.cs && it.offset == curRegs.ip }
            ?: Disassembler8086.disassembleAt(cpu.memory, curRegs.cs, curRegs.ip, addrMap)
        val curInstLen = activeDisasm.length.coerceAtLeast(1)

        // Live Memory byte list (128 bytes starting at selected Seg:Off)
        val memSeg = curState.memorySegment
        val memOff = curState.memoryOffset
        val memRows = List(128) { i ->
            val off = (memOff + i) and 0xFFFF
            MemoryByteRow(
                segment = memSeg,
                offset = off,
                physicalAddress = Memory1MB.physicalAddress(memSeg, off),
                byteValue = cpu.memory.readByte(memSeg, off)
            )
        }

        // Stack inspector centered around SS:SP (4 words above SP, SP itself, 11 words below)
        val stackRows = (-4..11).map { idx ->
            val off = (curRegs.sp + idx * 2) and 0xFFFF
            StackWordRow(
                segment = curRegs.ss,
                offset = off,
                wordValue = cpu.memory.readWord(curRegs.ss, off),
                isTopOfStack = idx == 0
            )
        }

        // Live variables formatted according to selected radix
        val fmt = curState.varDisplayFormat
        val varItems = (prog?.variables ?: emptyList()).map { desc ->
            LiveVariableItem(
                descriptor = desc,
                formattedValue = formatVariableLive(desc, fmt),
                addressLabel = "${Disassembler8086.formatHex16(desc.segment)}:${Disassembler8086.formatHex16(desc.offset)}"
            )
        }

        _debuggerState.update { st ->
            st.copy(
                regs = curRegs,
                changedRegs = changed,
                status = if (st.isRunning) ExecutionStatus.RUNNING else cpu.status,
                errorMessage = cpu.errorMessage,
                terminationMessage = cpu.terminationMessage,
                showFaultDialog = if (revealFaultIfError && cpu.errorMessage != null) true else if (cpu.errorMessage == null) false else st.showFaultDialog,
                showTerminationDialog = if (revealTerminationIfHalted && cpu.terminationMessage != null) true else if (cpu.terminationMessage == null) false else st.showTerminationDialog,
                canStepBack = cpu.canStepBack,
                historyCount = cpu.historyCount,
                stepsExecuted = cpu.stepsExecuted,
                currentInstPhysStart = curPhys,
                currentInstLength = curInstLen,
                disassemblyRows = disasmRows,
                activeSourceLine = activeLine,
                sourceLines = prog?.sourceLines ?: emptyList(),
                memoryRows = memRows,
                stackRows = stackRows,
                variables = varItems,
                console = cpu.console.snapshot(),
                showScreen = if (autoRevealConsole) true else st.showScreen,
                selectedPhoneTab = if (autoRevealConsole && cpu.isWaitingForInput) PhoneDebuggerTab.CONSOLE else st.selectedPhoneTab
            )
        }
    }

    private fun formatVariableLive(desc: VariableDescriptor, fmt: VarDisplayFormat): String {
        val count = desc.elementCount.coerceAtMost(24)
        if (fmt == VarDisplayFormat.ASCII) {
            val sb = StringBuilder("\"")
            val byteCount = (if (desc.isWord) count * 2 else count).coerceAtMost(32)
            for (i in 0 until byteCount) {
                val b = cpu.memory.readByte(desc.segment, (desc.offset + i) and 0xFFFF)
                sb.append(if (b in 32..126) b.toChar() else '.')
            }
            sb.append('"')
            return sb.toString()
        }

        val parts = (0 until count).map { i ->
            val off = (desc.offset + i * (if (desc.isWord) 2 else 1)) and 0xFFFF
            val raw = if (desc.isWord) cpu.memory.readWord(desc.segment, off) else cpu.memory.readByte(desc.segment, off)
            when (fmt) {
                VarDisplayFormat.HEX -> if (desc.isWord) "${Disassembler8086.formatHex16(raw)}h" else "${Disassembler8086.formatHex8(raw)}h"
                VarDisplayFormat.UNSIGNED -> raw.toString()
                VarDisplayFormat.SIGNED -> if (desc.isWord) raw.toShort().toString() else raw.toByte().toString()
                VarDisplayFormat.BINARY -> {
                    val width = if (desc.isWord) 16 else 8
                    raw.toString(2).padStart(width, '0') + "b"
                }
                VarDisplayFormat.ASCII -> ""
            }
        }
        val suffix = if (desc.elementCount > count) ", ..." else ""
        return parts.joinToString(", ") + suffix
    }
}
