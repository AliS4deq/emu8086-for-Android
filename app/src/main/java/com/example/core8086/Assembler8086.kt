package com.example.core8086

/**
 * Full Two-Pass 16-bit Intel 8086 Assembler with full desktop emu8086 compatibility.
 * Supports:
 * - .COM (ORG 100h, #make_COM#, plain code), classic multi-segment .EXE (SEGMENT/ENDS, ASSUME),
 *   MASM/TASM (.MODEL SMALL, .STACK, .DATA, .CODE, @DATA, END), #make_BIN#, #make_BOOT#, #fasm#,
 *   #LOAD_SEGMENT=...#, #LOAD_OFFSET=...#, #CS/DS/ES/SS/IP/SP=...#, NAME "..."
 * - Built-in offline `include 'emu8086.inc'` / `include "emu8086.inc"`
 * - Case-insensitive instructions, registers, directives, labels, macros, number suffixes (h/b/o/q/d)
 * - Parentheses as memory brackets `(SI)`, `(BX+SI+4)` alongside `[...]`
 * - Size prefixes `BYTE PTR`, `WORD PTR`, `BYTE`, `WORD`, `b.`, `w.`
 * - Automatic BYTE inference for untyped memory + 8-bit immediate
 * - Exact emu8086 colon-labeled data (`START: DB ...` -> offset) vs non-colon variable (`VAR DB ...` -> memory)
 * - `EQU`, `=`, `$` current offset counter, `DUP(...)`, `PROC`/`ENDP`, `MACRO`/`ENDM` with `LOCAL`
 * - Full constant arithmetic expression evaluator (+, -, *, /, MOD, unary +/-, parentheses, char/word literals)
 */
class Assembler8086 {

    companion object {
        const val DEFAULT_COM_SEG = 0x0700
        const val DEFAULT_EXE_DATA_SEG = 0x0200
        const val DEFAULT_EXE_CODE_SEG = 0x0100
        const val DEFAULT_EXE_STACK_SEG = 0x0700

        private val REP_PREFIXES = setOf("REP", "REPE", "REPZ", "REPNE", "REPNZ")
        private val DECL_SECOND_TOKENS = setOf(
            "PROC", "ENDP", "MACRO", "EQU", "=", "DB", "DW", "SEGMENT", "ENDS"
        )
        private val INDIRECT_REG_REGEX = Regex("\\b(BX|BP|SI|DI)\\b", RegexOption.IGNORE_CASE)
    }

    private data class ExpandedLine(
        val originalLineNumber: Int, // 1-based
        val text: String
    )

    private data class MacroDef(
        val name: String,
        val params: List<String>,
        val locals: List<String>,
        val body: List<String>
    )

    private enum class SectionKind { CODE, DATA, STACK }

    private data class SymbolInfo(
        val name: String,
        val section: SectionKind,
        val segment: Int,
        val offset: Int,
        val isDataVar: Boolean,
        val isWord: Boolean,
        val isEqu: Boolean = false,
        val equValue: Int = 0
    )

    private data class ParsedDataDef(
        val name: String?,
        val hasColon: Boolean,
        val isWord: Boolean,
        val initListRaw: String
    )

    private data class HeaderDirectives(
        val isComDirective: Boolean = false,
        val isExeDirective: Boolean = false,
        val isBinDirective: Boolean = false,
        val isBootDirective: Boolean = false,
        val isFasmMode: Boolean = false,
        val loadSegment: Int? = null,
        val loadOffset: Int? = null,
        val overrideCs: Int? = null,
        val overrideIp: Int? = null,
        val overrideDs: Int? = null,
        val overrideEs: Int? = null,
        val overrideSs: Int? = null,
        val overrideSp: Int? = null
    )

    private fun parseHeaderDirectives(lines: List<ExpandedLine>): HeaderDirectives {
        var isCom = false
        var isExe = false
        var isBin = false
        var isBoot = false
        var isFasm = false
        var loadSeg: Int? = null
        var loadOff: Int? = null
        var cs: Int? = null
        var ip: Int? = null
        var ds: Int? = null
        var es: Int? = null
        var ss: Int? = null
        var sp: Int? = null

        val kvRegex = Regex("^#([A-Za-z0-9_]+)\\s*=\\s*([^#]+)#$")

        for (line in lines) {
            val t = line.text.trim()
            if (!t.startsWith("#") || !t.endsWith("#") || t.length < 3) continue
            val inner = t.substring(1, t.length - 1).trim()
            val kv = kvRegex.matchEntire(t)
            if (kv != null) {
                val key = kv.groupValues[1].uppercase()
                val rawVal = kv.groupValues[2].trim()
                val parsed = parseNumberLiteral(rawVal)
                if (parsed != null) {
                    val v16 = parsed and 0xFFFF
                    when (key) {
                        "LOAD_SEGMENT" -> loadSeg = v16
                        "LOAD_OFFSET" -> loadOff = v16
                        "CS" -> cs = v16
                        "IP" -> ip = v16
                        "DS" -> ds = v16
                        "ES" -> es = v16
                        "SS" -> ss = v16
                        "SP" -> sp = v16
                    }
                }
            } else {
                when (inner.uppercase()) {
                    "MAKE_COM" -> isCom = true
                    "MAKE_EXE" -> isExe = true
                    "MAKE_BIN" -> isBin = true
                    "MAKE_BOOT" -> isBoot = true
                    "FASM" -> isFasm = true
                }
            }
        }
        return HeaderDirectives(
            isComDirective = isCom,
            isExeDirective = isExe,
            isBinDirective = isBin,
            isBootDirective = isBoot,
            isFasmMode = isFasm,
            loadSegment = loadSeg,
            loadOffset = loadOff,
            overrideCs = cs,
            overrideIp = ip,
            overrideDs = ds,
            overrideEs = es,
            overrideSs = ss,
            overrideSp = sp
        )
    }

    fun assemble(sourceCode: String): AssemblyResult {
        val rawLines = sourceCode.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val errors = mutableListOf<AssemblerError>()

        // 1. Expand includes, macros (with LOCAL labels), and strip comments
        val expandedLines = expandMacros(rawLines, errors)
        if (errors.isNotEmpty()) return AssemblyResult.Failure(errors)

        // 2. Parse emu8086 #...# directives and detect executable format
        val header = parseHeaderDirectives(expandedLines)
        val segmentDeclRegex = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+SEGMENT(\\s+.*)?$", RegexOption.IGNORE_CASE)
        val endsDeclRegex = Regex("^(([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+)?ENDS$", RegexOption.IGNORE_CASE)
        val equDeclRegex = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)(?:\\s+EQU\\s+|\\s*=\\s*)(.+)$", RegexOption.IGNORE_CASE)

        val hasClassicSegments = expandedLines.any { line ->
            segmentDeclRegex.matches(line.text.trim())
        }
        val hasSimplifiedExe = expandedLines.any { line ->
            val u = line.text.trim().uppercase()
            u.startsWith(".MODEL") || u == ".DATA" || u == ".CODE" || u.startsWith(".STACK")
        }
        val isExeStyle = header.isExeDirective || hasSimplifiedExe || hasClassicSegments
        val isBinStyle = header.isBinDirective && !isExeStyle
        val isBootStyle = header.isBootDirective && !isExeStyle && !isBinStyle
        val isComStyle = !isExeStyle && !isBinStyle && !isBootStyle

        val codeSeg = when {
            isExeStyle -> DEFAULT_EXE_CODE_SEG
            isBinStyle -> header.loadSegment ?: header.overrideCs ?: 0x0500
            isBootStyle -> header.loadSegment ?: header.overrideCs ?: 0x0000
            else -> DEFAULT_COM_SEG
        }
        val dataSeg = when {
            isExeStyle -> DEFAULT_EXE_DATA_SEG
            else -> codeSeg
        }
        val stackSeg = when {
            isExeStyle -> DEFAULT_EXE_STACK_SEG
            else -> header.overrideSs ?: codeSeg
        }
        var stackSize = if (isExeStyle) 0x0100 else 0xFFFE
        var entryLabel: String? = null
        var firstCodeOffset: Int? = null

        val symbols = mutableMapOf<String, SymbolInfo>()
        val variables = mutableListOf<VariableDescriptor>()

        // Pre-scan SEGMENT names, constant EQU/= definitions (without $), and DB/DW declarations
        for (line in expandedLines) {
            val trimmed = line.text.trim()
            if (trimmed.isEmpty() || (trimmed.startsWith("#") && trimmed.endsWith("#"))) continue

            val segDecl = segmentDeclRegex.matchEntire(trimmed)
            if (segDecl != null) {
                val segName = segDecl.groupValues[1].uppercase()
                val segAddr = when {
                    segName.contains("STACK") -> stackSeg
                    segName.contains("CODE") || segName == "CSEG" -> codeSeg
                    else -> dataSeg
                }
                symbols[segName] = SymbolInfo(
                    name = segName,
                    section = SectionKind.DATA,
                    segment = segAddr,
                    offset = segAddr,
                    isDataVar = false,
                    isWord = false,
                    isEqu = true,
                    equValue = segAddr
                )
                continue
            }

            val equMatch = equDeclRegex.matchEntire(trimmed)
            if (equMatch != null) {
                val name = equMatch.groupValues[1].uppercase()
                val expr = equMatch.groupValues[2].trim()
                if (!containsCurrentOffsetToken(expr)) {
                    val value = evaluateExpression(expr, symbols, dataSeg, currentOffset = 0, pass = 1)
                    if (value != null) {
                        symbols[name] = SymbolInfo(
                            name = name,
                            section = SectionKind.DATA,
                            segment = dataSeg,
                            offset = value and 0xFFFF,
                            isDataVar = false,
                            isWord = false,
                            isEqu = true,
                            equValue = value
                        )
                    }
                }
                continue
            }

            val dataPre = parseDataDefinition(trimmed)
            if (dataPre != null && dataPre.name != null) {
                val vName = dataPre.name.uppercase()
                symbols.putIfAbsent(
                    vName,
                    SymbolInfo(
                        name = vName,
                        section = SectionKind.DATA,
                        segment = dataSeg,
                        offset = 0,
                        // CRITICAL emu8086 rule: colon-labeled data ("START: DB ...") evaluates to OFFSET in MOV SI, START;
                        // non-colon variable ("VAR1 DB ...") accesses MEMORY contents in MOV AL, VAR1.
                        isDataVar = !dataPre.hasColon,
                        isWord = dataPre.isWord
                    )
                )
            }
        }

        // Helper to run Pass 1 and Pass 2
        val codeOut = mutableMapOf<Int, ByteArray>()
        val addressToSourceLine = mutableMapOf<Int, Int>()

        for (pass in 1..2) {
            var currentSection = SectionKind.CODE
            var codeOffset = when {
                isExeStyle -> 0x0000
                isBinStyle -> header.loadOffset ?: 0x0000
                isBootStyle -> header.loadOffset ?: 0x7C00
                else -> 0x0100
            }
            var dataOffset = 0x0000
            var stackOffset = 0x0000
            val codeSegmentBytes = mutableMapOf<Int, MutableList<Pair<Int, Byte>>>()

            fun activeSegment(): Int = when (currentSection) {
                SectionKind.DATA -> dataSeg
                SectionKind.STACK -> stackSeg
                SectionKind.CODE -> codeSeg
            }
            fun activeOffset(): Int = when (currentSection) {
                SectionKind.DATA -> dataOffset
                SectionKind.STACK -> stackOffset
                SectionKind.CODE -> codeOffset
            }
            fun advanceOffset(delta: Int) {
                when (currentSection) {
                    SectionKind.DATA -> dataOffset = (dataOffset + delta) and 0xFFFF
                    SectionKind.STACK -> {
                        stackOffset = (stackOffset + delta) and 0xFFFF
                        if (stackOffset > stackSize) stackSize = stackOffset
                    }
                    SectionKind.CODE -> codeOffset = (codeOffset + delta) and 0xFFFF
                }
            }
            fun emitBytes(bytes: ByteArray, sourceLine: Int, isInstruction: Boolean) {
                if (pass == 2 && currentSection != SectionKind.STACK) {
                    val seg = activeSegment()
                    val startOff = activeOffset()
                    val phys = Memory1MB.physicalAddress(seg, startOff)
                    if (isInstruction) {
                        addressToSourceLine[phys] = sourceLine
                    }
                    val segList = codeSegmentBytes.getOrPut(seg) { mutableListOf() }
                    for (i in bytes.indices) {
                        segList.add(((startOff + i) and 0xFFFF) to bytes[i])
                    }
                }
                advanceOffset(bytes.size)
            }

            lineLoop@ for (expLine in expandedLines) {
                var text = expLine.text.trim()
                if (text.isEmpty()) continue
                val lineNo = expLine.originalLineNumber

                // Directives starting/ending with # (like #make_COM#, #fasm#, #CS=0500h#)
                if (text.startsWith("#") && text.endsWith("#")) continue

                val upper = text.uppercase()

                // FASM / 16-bit mode / metadata / assume directives
                if (upper == "USE16" || upper == "BITS 16") continue
                if (upper == "ASSUME" || upper.startsWith("ASSUME ") || upper.startsWith("ASSUME\t")) continue
                if (upper.startsWith("NAME ") || upper.startsWith("NAME\t")) continue
                if (upper.startsWith("TITLE ") || upper.startsWith("TITLE\t")) continue

                // Classic multi-segment declarations: "data segment" / "stack segment" / "code segment" / "ends"
                val segMatch = segmentDeclRegex.matchEntire(text)
                if (segMatch != null) {
                    val segName = segMatch.groupValues[1].uppercase()
                    currentSection = when {
                        segName.contains("STACK") -> SectionKind.STACK
                        segName.contains("CODE") || segName == "CSEG" -> SectionKind.CODE
                        else -> SectionKind.DATA
                    }
                    continue
                }
                if (endsDeclRegex.matches(text)) {
                    currentSection = SectionKind.CODE
                    continue
                }

                // Simplified Segment / Model / End directives
                if (upper.startsWith(".MODEL")) continue
                if (upper.startsWith(".STACK")) {
                    val arg = text.substring(6).trim()
                    if (arg.isNotEmpty()) {
                        val parsed = evaluateExpression(arg, symbols, dataSeg, activeOffset(), pass)
                        if (parsed != null && parsed > 0) stackSize = parsed
                    }
                    continue
                }
                if (upper == ".DATA" || upper.startsWith(".DATA ")) {
                    currentSection = SectionKind.DATA
                    continue
                }
                if (upper == ".CODE" || upper.startsWith(".CODE ")) {
                    currentSection = SectionKind.CODE
                    continue
                }
                if (upper == "END" || upper.startsWith("END ") || upper.startsWith("END\t")) {
                    val afterEnd = text.substring(3).trim()
                    if (afterEnd.isNotEmpty()) {
                        entryLabel = afterEnd.uppercase()
                    }
                    break@lineLoop
                }
                if (upper.startsWith("ORG ") || upper.startsWith("ORG\t")) {
                    val arg = text.substring(3).trim()
                    val v = evaluateExpression(arg, symbols, dataSeg, activeOffset(), pass)
                    if (v == null) {
                        if (pass == 2) errors.add(AssemblerError(lineNo, arg, "Invalid ORG expression"))
                    } else {
                        when (currentSection) {
                            SectionKind.DATA -> dataOffset = v and 0xFFFF
                            SectionKind.STACK -> stackOffset = v and 0xFFFF
                            SectionKind.CODE -> codeOffset = v and 0xFFFF
                        }
                    }
                    continue
                }

                // EQU or '=' constant definition (supports $ current location counter!)
                val equMatch = equDeclRegex.matchEntire(text)
                if (equMatch != null) {
                    val name = equMatch.groupValues[1].uppercase()
                    val expr = equMatch.groupValues[2].trim()
                    val v = evaluateExpression(expr, symbols, dataSeg, activeOffset(), pass)
                    if (v == null && pass == 2) {
                        errors.add(AssemblerError(lineNo, expr, "Cannot evaluate constant '$name'"))
                    } else if (v != null) {
                        symbols[name] = SymbolInfo(name, SectionKind.DATA, dataSeg, v and 0xFFFF, false, false, true, v)
                    }
                    continue
                }

                // PROC / ENDP
                val procMatch = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+PROC(\\s+.*)?$", RegexOption.IGNORE_CASE)
                    .matchEntire(text)
                if (procMatch != null) {
                    val procName = procMatch.groupValues[1].uppercase()
                    if (pass == 1) {
                        symbols[procName] = SymbolInfo(procName, currentSection, activeSegment(), activeOffset(), false, false)
                    }
                    continue
                }
                if (Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+ENDP$", RegexOption.IGNORE_CASE).matches(text) || upper == "ENDP") {
                    continue
                }

                // Check for data definition BEFORE stripping labels (handles both "START: DB ..." and "VAR1 DB ...")
                val directDataDef = parseDataDefinition(text)
                if (directDataDef != null) {
                    val startOff = activeOffset()
                    val seg = activeSegment()
                    val bytes = evaluateDataInitializers(
                        directDataDef.initListRaw,
                        directDataDef.isWord,
                        symbols,
                        dataSeg,
                        startOff,
                        pass,
                        lineNo,
                        errors
                    )
                    if (pass == 1 && directDataDef.name != null && currentSection != SectionKind.STACK) {
                        val upperName = directDataDef.name.uppercase()
                        symbols[upperName] = SymbolInfo(
                            name = upperName,
                            section = currentSection,
                            segment = seg,
                            offset = startOff,
                            isDataVar = !directDataDef.hasColon,
                            isWord = directDataDef.isWord
                        )
                        if (!directDataDef.name.startsWith("__L")) {
                            val elemCount = (bytes.size / if (directDataDef.isWord) 2 else 1).coerceAtLeast(1)
                            variables.add(
                                VariableDescriptor(
                                    name = directDataDef.name,
                                    segment = seg,
                                    offset = startOff,
                                    isWord = directDataDef.isWord,
                                    elementCount = elemCount,
                                    sourceLine = lineNo
                                )
                            )
                        }
                    }
                    emitBytes(bytes, lineNo, isInstruction = false)
                    continue
                }

                // Leading label(s): "label:" or "label: MOV AX, 1"
                while (true) {
                    val colonIdx = findLabelColonIndex(text)
                    if (colonIdx <= 0) break
                    val labelName = text.substring(0, colonIdx).trim().uppercase()
                    if (pass == 1) {
                        symbols[labelName] = SymbolInfo(labelName, currentSection, activeSegment(), activeOffset(), false, false)
                    }
                    text = text.substring(colonIdx + 1).trim()
                }
                if (text.isEmpty()) continue

                // Data definition after multiple labels
                val dataDef = parseDataDefinition(text)
                if (dataDef != null) {
                    val startOff = activeOffset()
                    val seg = activeSegment()
                    val bytes = evaluateDataInitializers(
                        dataDef.initListRaw,
                        dataDef.isWord,
                        symbols,
                        dataSeg,
                        startOff,
                        pass,
                        lineNo,
                        errors
                    )
                    if (pass == 1 && dataDef.name != null && currentSection != SectionKind.STACK) {
                        val upperName = dataDef.name.uppercase()
                        symbols[upperName] = SymbolInfo(
                            name = upperName,
                            section = currentSection,
                            segment = seg,
                            offset = startOff,
                            isDataVar = !dataDef.hasColon,
                            isWord = dataDef.isWord
                        )
                        if (!dataDef.name.startsWith("__L")) {
                            val elemCount = (bytes.size / if (dataDef.isWord) 2 else 1).coerceAtLeast(1)
                            variables.add(
                                VariableDescriptor(
                                    name = dataDef.name,
                                    segment = seg,
                                    offset = startOff,
                                    isWord = dataDef.isWord,
                                    elementCount = elemCount,
                                    sourceLine = lineNo
                                )
                            )
                        }
                    }
                    emitBytes(bytes, lineNo, isInstruction = false)
                    continue
                }

                // Instruction line
                if (currentSection == SectionKind.CODE && firstCodeOffset == null) {
                    firstCodeOffset = codeOffset
                }

                val parsedInst = parseInstruction(
                    text = text,
                    symbols = symbols,
                    dataSeg = dataSeg,
                    currentOffset = activeOffset(),
                    pass = pass,
                    lineNo = lineNo,
                    errors = errors,
                    isFasmMode = header.isFasmMode
                )
                if (parsedInst != null) {
                    val enc = X86Encoder.encode(
                        mnemonicRaw = parsedInst.mnemonic,
                        operands = parsedInst.operands,
                        currentOffset = activeOffset(),
                        pass = pass,
                        repPrefix = parsedInst.repPrefix
                    )
                    if (enc.error != null) {
                        if (pass == 2) {
                            errors.add(AssemblerError(lineNo, text, enc.error))
                        }
                    } else {
                        emitBytes(enc.bytes, lineNo, isInstruction = true)
                    }
                }
            }

            if (pass == 1 && errors.isNotEmpty()) {
                return AssemblyResult.Failure(errors)
            }

            if (pass == 2) {
                if (errors.isNotEmpty()) return AssemblyResult.Failure(errors)

                // Convert per-segment emitted bytes into contiguous chunks by physical address
                for ((seg, list) in codeSegmentBytes) {
                    if (list.isEmpty()) continue
                    val byPhys = list.map { (off, b) -> Memory1MB.physicalAddress(seg, off) to b }
                        .sortedBy { it.first }
                    var chunkStart = byPhys.first().first
                    val chunk = mutableListOf<Byte>()
                    var prevAddr = chunkStart - 1
                    for ((addr, b) in byPhys) {
                        if (addr == prevAddr + 1) {
                            chunk.add(b)
                        } else if (addr == prevAddr) {
                            chunk[chunk.lastIndex] = b
                        } else {
                            if (chunk.isNotEmpty()) codeOut[chunkStart] = chunk.toByteArray()
                            chunkStart = addr
                            chunk.clear()
                            chunk.add(b)
                        }
                        prevAddr = addr
                    }
                    if (chunk.isNotEmpty()) codeOut[chunkStart] = chunk.toByteArray()
                }
            }
        }

        val initialCs = header.overrideCs ?: codeSeg
        val initialIp = when {
            header.overrideIp != null -> header.overrideIp
            entryLabel != null && symbols.containsKey(entryLabel) -> symbols[entryLabel]!!.offset
            isBootStyle -> firstCodeOffset ?: 0x7C00
            isBinStyle -> firstCodeOffset ?: header.loadOffset ?: 0x0000
            isComStyle -> firstCodeOffset ?: 0x0100
            else -> firstCodeOffset ?: 0x0000
        }
        val initialDs = header.overrideDs ?: if (isExeStyle) codeSeg else dataSeg
        val initialEs = header.overrideEs ?: if (isExeStyle) codeSeg else dataSeg
        val initialSs = header.overrideSs ?: stackSeg
        val initialSp = header.overrideSp ?: if (isExeStyle) (stackSize and 0xFFFE).coerceAtLeast(0x0040) else 0xFFFE
        val totalSize = codeOut.values.sumOf { it.size }

        return AssemblyResult.Success(
            AssembledProgram(
                isComFormat = isComStyle,
                initialCs = initialCs,
                initialIp = initialIp,
                initialDs = initialDs,
                initialEs = initialEs,
                initialSs = initialSs,
                initialSp = initialSp,
                codeBytes = codeOut,
                variables = variables,
                symbols = symbols.mapValues { it.value.offset },
                addressToSourceLine = addressToSourceLine,
                totalSizeBytes = totalSize,
                sourceLines = rawLines
            )
        )
    }

    // --- Include, Macro Expansion (with LOCAL), & Comment Stripping ---

    private fun stripComment(line: String): String {
        var inSingle = false
        var inDouble = false
        for (i in line.indices) {
            val c = line[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == ';' && !inSingle && !inDouble -> return line.substring(0, i)
            }
        }
        return line
    }

    private fun expandMacros(rawLines: List<String>, errors: MutableList<AssemblerError>): List<ExpandedLine> {
        val macros = mutableMapOf<String, MacroDef>()
        val result = mutableListOf<ExpandedLine>()
        var expandCounter = 0

        val includeRegex = Regex("^INCLUDE\\s+(?:['\"]([^'\"]+)['\"]|(\\S+))$", RegexOption.IGNORE_CASE)
        val macroHeaderRegex = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+MACRO(\\s+(.*))?$", RegexOption.IGNORE_CASE)
        val localDeclRegex = Regex("^LOCAL\\s+(.+)$", RegexOption.IGNORE_CASE)

        fun collectMacrosFromLines(lines: List<String>, isLibrary: Boolean) {
            var idx = 0
            while (idx < lines.size) {
                val lineNo = if (isLibrary) 0 else idx + 1
                val clean = stripComment(lines[idx]).trim()
                if (clean.isEmpty()) {
                    idx++
                    continue
                }

                // Handle INCLUDE 'emu8086.inc' / INCLUDE "emu8086.inc"
                val incMatch = includeRegex.matchEntire(clean)
                if (incMatch != null) {
                    val incPath = (incMatch.groupValues[1].ifEmpty { incMatch.groupValues[2] }).trim()
                    if (incPath.endsWith("emu8086.inc", ignoreCase = true)) {
                        val libLines = Emu8086IncLibrary.SOURCE.split("\n")
                        collectMacrosFromLines(libLines, isLibrary = true)
                    } else if (!isLibrary) {
                        errors.add(AssemblerError(lineNo, incPath, "Unsupported include file '$incPath' (only 'emu8086.inc' is built-in)"))
                    }
                    idx++
                    continue
                }

                // Handle "name MACRO p1, p2"
                val macroMatch = macroHeaderRegex.matchEntire(clean)
                if (macroMatch != null) {
                    val mName = macroMatch.groupValues[1].uppercase()
                    val paramsRaw = macroMatch.groupValues[3].trim()
                    val params = if (paramsRaw.isEmpty()) emptyList() else paramsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    val locals = mutableListOf<String>()
                    val body = mutableListOf<String>()
                    var foundEndm = false
                    idx++
                    while (idx < lines.size) {
                        val bClean = stripComment(lines[idx]).trim()
                        if (bClean.equals("ENDM", ignoreCase = true)) {
                            foundEndm = true
                            idx++
                            break
                        }
                        if (bClean.isNotEmpty()) {
                            val locMatch = localDeclRegex.matchEntire(bClean)
                            if (locMatch != null) {
                                locals.addAll(locMatch.groupValues[1].split(",").map { it.trim() }.filter { it.isNotEmpty() })
                            } else {
                                body.add(bClean)
                            }
                        }
                        idx++
                    }
                    if (!foundEndm) {
                        if (!isLibrary) {
                            errors.add(AssemblerError(lineNo, mName, "MACRO '$mName' missing matching ENDM"))
                        }
                    } else {
                        macros[mName] = MacroDef(mName, params, locals, body)
                    }
                    continue
                }

                if (!isLibrary) {
                    emitExpandedLine(clean, lineNo, macros, result, depth = 0, nextExpandId = { ++expandCounter })
                }
                idx++
            }
        }

        collectMacrosFromLines(rawLines, isLibrary = false)
        return result
    }

    private fun emitExpandedLine(
        cleanLine: String,
        lineNo: Int,
        macros: Map<String, MacroDef>,
        out: MutableList<ExpandedLine>,
        depth: Int,
        nextExpandId: () -> Int
    ) {
        var remaining = cleanLine.trim()
        if (remaining.isEmpty()) return

        // If line begins with a label before a macro invocation ("lbl: PRINT 'Hi'"), emit label first
        val colonIdx = findLabelColonIndex(remaining)
        if (colonIdx > 0) {
            val afterColon = remaining.substring(colonIdx + 1).trim()
            if (afterColon.isNotEmpty()) {
                val firstAfter = afterColon.split(Regex("\\s+"), limit = 2)[0].uppercase()
                if (macros.containsKey(firstAfter) && !isDeclarationLine(afterColon)) {
                    out.add(ExpandedLine(lineNo, remaining.substring(0, colonIdx + 1).trim()))
                    remaining = afterColon
                }
            }
        }

        if (depth < 16 && !isDeclarationLine(remaining)) {
            val parts = remaining.split(Regex("\\s+"), limit = 2)
            val macroDef = macros[parts[0].uppercase()]
            if (macroDef != null) {
                val argsRaw = if (parts.size > 1) parts[1] else ""
                val args = if (argsRaw.isBlank()) emptyList() else splitTopLevelArgs(argsRaw)
                val expandId = nextExpandId()
                for (bLine in macroDef.body) {
                    var substituted = bLine
                    // Replace formal parameters (case-insensitive, safe replacement escaping)
                    for (pIdx in macroDef.params.indices) {
                        val p = macroDef.params[pIdx]
                        val a = args.getOrNull(pIdx) ?: ""
                        val escapedArg = Regex.escapeReplacement(a)
                        substituted = substituted.replace(
                            Regex("\\b${Regex.escape(p)}\\b", RegexOption.IGNORE_CASE),
                            escapedArg
                        )
                    }
                    // Replace LOCAL label identifiers with unique mangled symbols
                    for (loc in macroDef.locals) {
                        val mangled = "__L${expandId}_${loc}"
                        substituted = substituted.replace(
                            Regex("\\b${Regex.escape(loc)}\\b", RegexOption.IGNORE_CASE),
                            Regex.escapeReplacement(mangled)
                        )
                    }
                    emitExpandedLine(substituted, lineNo, macros, out, depth + 1, nextExpandId)
                }
                return
            }
        }

        out.add(ExpandedLine(lineNo, remaining))
    }

    private fun isDeclarationLine(line: String): Boolean {
        val tokens = line.trim().split(Regex("\\s+"), limit = 3)
        if (tokens.size < 2) return false
        val second = tokens[1].uppercase()
        return second in DECL_SECOND_TOKENS || second.startsWith("=")
    }

    private fun findLabelColonIndex(text: String): Int {
        var inSingle = false
        var inDouble = false
        for (i in text.indices) {
            val c = text[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == ':' && !inSingle && !inDouble -> {
                    val before = text.substring(0, i).trim()
                    if (before.matches(Regex("^[A-Za-z_@?.][A-Za-z0-9_@?.$]*$")) &&
                        RegKind.fromName(before) == null
                    ) {
                        return i
                    }
                    return -1
                }
            }
        }
        return -1
    }

    private fun parseDataDefinition(text: String): ParsedDataDef? {
        val mColon = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s*:\\s*(DB|DW)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .matchEntire(text)
        if (mColon != null) {
            return ParsedDataDef(
                name = mColon.groupValues[1],
                hasColon = true,
                isWord = mColon.groupValues[2].equals("DW", ignoreCase = true),
                initListRaw = mColon.groupValues[3]
            )
        }
        val mVar = Regex("^([A-Za-z_@?.][A-Za-z0-9_@?.$]*)\\s+(DB|DW)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .matchEntire(text)
        if (mVar != null) {
            return ParsedDataDef(
                name = mVar.groupValues[1],
                hasColon = false,
                isWord = mVar.groupValues[2].equals("DW", ignoreCase = true),
                initListRaw = mVar.groupValues[3]
            )
        }
        val mAnon = Regex("^(DB|DW)\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(text)
        if (mAnon != null) {
            return ParsedDataDef(
                name = null,
                hasColon = false,
                isWord = mAnon.groupValues[1].equals("DW", ignoreCase = true),
                initListRaw = mAnon.groupValues[2]
            )
        }
        return null
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var inSingle = false
        var inDouble = false
        var parenDepth = 0
        var bracketDepth = 0
        for (c in input) {
            when {
                c == '\'' && !inDouble -> { inSingle = !inSingle; cur.append(c) }
                c == '"' && !inSingle -> { inDouble = !inDouble; cur.append(c) }
                !inSingle && !inDouble && c == '(' -> { parenDepth++; cur.append(c) }
                !inSingle && !inDouble && c == ')' -> { parenDepth--; cur.append(c) }
                !inSingle && !inDouble && c == '[' -> { bracketDepth++; cur.append(c) }
                !inSingle && !inDouble && c == ']' -> { bracketDepth--; cur.append(c) }
                !inSingle && !inDouble && parenDepth == 0 && bracketDepth == 0 && c == ',' -> {
                    parts.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(c)
            }
        }
        if (cur.isNotBlank()) parts.add(cur.toString().trim())
        return parts
    }

    private fun evaluateDataInitializers(
        rawList: String,
        isWord: Boolean,
        symbols: Map<String, SymbolInfo>,
        dataSeg: Int,
        baseOffset: Int,
        pass: Int,
        lineNo: Int,
        errors: MutableList<AssemblerError>
    ): ByteArray {
        val out = mutableListOf<Byte>()
        val items = splitTopLevelArgs(rawList)
        for (item in items) {
            if (item.isEmpty()) continue
            val curOff = (baseOffset + out.size) and 0xFFFF

            // Handle N DUP(expr) including nested DUP
            val dupMatch = Regex("^(.+?)\\s+DUP\\s*\\((.*)\\)$", RegexOption.IGNORE_CASE).matchEntire(item)
            if (dupMatch != null) {
                val countExpr = dupMatch.groupValues[1].trim()
                val innerExpr = dupMatch.groupValues[2].trim()
                val count = evaluateExpression(countExpr, symbols, dataSeg, curOff, pass) ?: 0
                if (count < 0 || count > 65535) {
                    if (pass == 2) errors.add(AssemblerError(lineNo, item, "Invalid DUP count: $count"))
                    continue
                }
                val unitBytes = evaluateDataInitializers(innerExpr, isWord, symbols, dataSeg, curOff, pass, lineNo, errors)
                repeat(count) {
                    out.addAll(unitBytes.toList())
                }
                continue
            }

            // Uninitialized '?'
            if (item == "?") {
                out.add(0)
                if (isWord) out.add(0)
                continue
            }

            // Pure string literal '...' or "..." (must NOT be an expression like 'a' - 'A')
            if (isSingleQuotedStringLiteral(item)) {
                val content = item.substring(1, item.length - 1)
                if (!isWord) {
                    for (ch in content) out.add((ch.code and 0xFF).toByte())
                } else {
                    if (content.length <= 2) {
                        val v = if (content.length == 2) {
                            (content[0].code and 0xFF) or ((content[1].code and 0xFF) shl 8)
                        } else if (content.length == 1) {
                            content[0].code and 0xFF
                        } else 0
                        out.add((v and 0xFF).toByte())
                        out.add(((v ushr 8) and 0xFF).toByte())
                    } else {
                        for (ch in content) {
                            out.add((ch.code and 0xFF).toByte())
                            out.add(0)
                        }
                    }
                }
                continue
            }

            // Numeric / symbolic / arithmetic expression (including 'a' - 'A', START + 4, etc.)
            val value = evaluateExpression(item, symbols, dataSeg, curOff, pass)
            if (value == null) {
                if (pass == 2) errors.add(AssemblerError(lineNo, item, "Invalid data initializer '$item'"))
                out.add(0)
                if (isWord) out.add(0)
            } else {
                out.add((value and 0xFF).toByte())
                if (isWord) out.add(((value ushr 8) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private fun isSingleQuotedStringLiteral(s: String): Boolean {
        if (s.length < 2) return false
        val q = s[0]
        if (q != '\'' && q != '"') return false
        if (s.last() != q) return false
        // Make sure the closing quote isn't matched earlier (e.g. "'a' - 'A'")
        for (i in 1 until s.length - 1) {
            if (s[i] == q) return false
        }
        return true
    }

    // --- Instruction & Operand Parsing ---

    private data class ParsedInstruction(
        val repPrefix: String?,
        val mnemonic: String,
        val operands: List<Operand>
    )

    private fun parseInstruction(
        text: String,
        symbols: Map<String, SymbolInfo>,
        dataSeg: Int,
        currentOffset: Int,
        pass: Int,
        lineNo: Int,
        errors: MutableList<AssemblerError>,
        isFasmMode: Boolean
    ): ParsedInstruction? {
        var remaining = text.trim()
        var repPrefix: String? = null

        val firstSpace = remaining.indexOfFirst { it.isWhitespace() }
        val firstWord = if (firstSpace == -1) remaining else remaining.substring(0, firstSpace)
        if (firstWord.uppercase() in REP_PREFIXES) {
            repPrefix = firstWord.uppercase()
            remaining = if (firstSpace == -1) "" else remaining.substring(firstSpace).trim()
            if (remaining.isEmpty()) {
                if (pass == 2) errors.add(AssemblerError(lineNo, text, "Prefix $repPrefix requires a string instruction"))
                return null
            }
        }

        val mSpace = remaining.indexOfFirst { it.isWhitespace() }
        val mnemonic = if (mSpace == -1) remaining else remaining.substring(0, mSpace)
        val operandsRaw = if (mSpace == -1) "" else remaining.substring(mSpace).trim()
        val operandStrings = if (operandsRaw.isEmpty()) emptyList() else splitTopLevelArgs(operandsRaw)

        val isJumpOrCall = mnemonic.uppercase() in setOf(
            "JMP", "CALL", "LOOP", "LOOPE", "LOOPZ", "LOOPNE", "LOOPNZ", "JCXZ",
            "JO", "JNO", "JB", "JC", "JNAE", "JAE", "JNB", "JNC",
            "JE", "JZ", "JNE", "JNZ", "JBE", "JNA", "JA", "JNBE",
            "JS", "JNS", "JP", "JPE", "JNP", "JPO",
            "JL", "JNGE", "JGE", "JNL", "JLE", "JNG", "JG", "JNLE"
        )

        val operands = mutableListOf<Operand>()
        for (opStr in operandStrings) {
            val parsed = parseOperand(
                raw = opStr,
                symbols = symbols,
                dataSeg = dataSeg,
                currentOffset = currentOffset,
                pass = pass,
                preferLabelImm = isJumpOrCall,
                isLea = mnemonic.equals("LEA", true),
                isFasmMode = isFasmMode
            )
            if (parsed == null) {
                if (pass == 2) errors.add(AssemblerError(lineNo, opStr, "Invalid operand '$opStr'"))
                return null
            }
            operands.add(parsed)
        }
        return ParsedInstruction(repPrefix, mnemonic, operands)
    }

    private fun parseOperand(
        raw: String,
        symbols: Map<String, SymbolInfo>,
        dataSeg: Int,
        currentOffset: Int,
        pass: Int,
        preferLabelImm: Boolean,
        isLea: Boolean,
        isFasmMode: Boolean
    ): Operand? {
        var s = raw.trim()
        if (s.isEmpty()) return null

        // Strip SHORT / NEAR / NEAR PTR prefix on jumps
        s = s.replace(Regex("^(SHORT|NEAR\\s+PTR|NEAR)\\s+", RegexOption.IGNORE_CASE), "").trim()

        // Size override: BYTE PTR / WORD PTR / BYTE [...] / WORD [...] / b. / w.
        var sizeOverride = OperandSize.UNKNOWN
        val bytePtrRegex = Regex("^(BYTE\\s+PTR|BYTE(?=\\s+(?:CS|DS|ES|SS)\\s*:|\\s*[\\[\\(])|B\\.)\\s*", RegexOption.IGNORE_CASE)
        val wordPtrRegex = Regex("^(WORD\\s+PTR|WORD(?=\\s+(?:CS|DS|ES|SS)\\s*:|\\s*[\\[\\(])|W\\.)\\s*", RegexOption.IGNORE_CASE)
        when {
            bytePtrRegex.containsMatchIn(s) -> {
                sizeOverride = OperandSize.BYTE
                s = bytePtrRegex.replaceFirst(s, "").trim()
            }
            wordPtrRegex.containsMatchIn(s) -> {
                sizeOverride = OperandSize.WORD
                s = wordPtrRegex.replaceFirst(s, "").trim()
            }
        }

        // OFFSET symbol / expression
        val offsetMatch = Regex("^OFFSET\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(s)
        if (offsetMatch != null) {
            val symExpr = offsetMatch.groupValues[1].trim()
            val v = evaluateExpression(symExpr, symbols, dataSeg, currentOffset, pass)
            return if (v != null) Operand.Imm(v and 0xFFFF, symExpr)
            else if (pass == 1) Operand.Imm(0, symExpr)
            else null
        }

        // Direct register?
        if (sizeOverride == OperandSize.UNKNOWN) {
            RegKind.fromName(s)?.let { return Operand.Reg(it) }
        }

        // Segment override prefix: ES:[...], ES:(...), DS:var, etc.
        var segOverride: RegKind? = null
        val segMatch = Regex("^(CS|DS|ES|SS)\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(s)
        if (segMatch != null) {
            segOverride = RegKind.fromName(segMatch.groupValues[1])
            s = segMatch.groupValues[2].trim()
        }

        // Bracketed memory expression: "[BX+SI+4]", "arr[SI+1]", "[BX][SI]"
        val bracketStart = s.indexOf('[')
        if (bracketStart != -1 && s.endsWith("]")) {
            val prefixPart = s.substring(0, bracketStart).trim()
            val inside = s.substring(bracketStart + 1, s.length - 1).replace("][", "+").trim()
            val combined = if (prefixPart.isNotEmpty()) "$prefixPart+$inside" else inside
            return parseMemoryExpression(combined, segOverride, sizeOverride, symbols, dataSeg, currentOffset, pass)
        }

        // Parentheses as memory brackets (emu8086 leniency): "(SI)", "(BX+DI+04h)", "arr(SI)", "b.(100h)", "ES:(0)"
        // Carefully distinguished from constant arithmetic parentheses like "(10 + 2) * 3" or "('a' - 'A')"
        val parenMem = tryExtractParenMemory(s, segOverride, sizeOverride)
        if (parenMem != null) {
            return parseMemoryExpression(parenMem, segOverride, sizeOverride, symbols, dataSeg, currentOffset, pass)
        }

        // Check if it's a bare symbol (colon label vs non-colon variable vs FASM mode)
        val upper = s.uppercase()
        val sym = symbols[upper]
        if (sym != null && !sym.isEqu) {
            if (isFasmMode && !isLea && segOverride == null && sizeOverride == OperandSize.UNKNOWN) {
                return Operand.Imm(sym.offset, sym.name)
            }
            if (sym.isDataVar || isLea || segOverride != null || sizeOverride != OperandSize.UNKNOWN) {
                val inferred = if (sizeOverride != OperandSize.UNKNOWN) sizeOverride
                else if (sym.isDataVar) (if (sym.isWord) OperandSize.WORD else OperandSize.BYTE)
                else OperandSize.UNKNOWN
                return Operand.Mem(
                    segmentOverride = segOverride,
                    displacement = sym.offset,
                    size = inferred,
                    symbolName = sym.name
                )
            }
            // Code label OR colon-labeled data ("START: DB ...") -> offset immediate!
            return Operand.Imm(sym.offset, sym.name)
        }

        // If size override or segment override was specified without brackets (e.g. "DS:100h", "b.100h")
        if (segOverride != null || sizeOverride != OperandSize.UNKNOWN) {
            val addrVal = evaluateExpression(s, symbols, dataSeg, currentOffset, pass)
            if (addrVal != null) {
                return Operand.Mem(
                    segmentOverride = segOverride,
                    displacement = addrVal and 0xFFFF,
                    size = sizeOverride,
                    symbolName = null
                )
            } else if (pass == 1) {
                return Operand.Mem(
                    segmentOverride = segOverride,
                    displacement = 0,
                    size = sizeOverride,
                    symbolName = s
                )
            }
            return null
        }

        // Numeric / arithmetic expression immediate or forward code/colon label
        val eval = evaluateExpression(s, symbols, dataSeg, currentOffset, pass)
        if (eval != null) {
            return Operand.Imm(eval, if (preferLabelImm) s else null)
        }
        if (pass == 1 && isValidIdentifier(s)) {
            return if (isLea) {
                Operand.Mem(displacement = 0, symbolName = s)
            } else {
                Operand.Imm(0, s)
            }
        }
        return null
    }

    /**
     * Determines whether `s` is an emu8086 parenthesized memory operand like `(SI)`, `(BX+DI+04h)`,
     * `arr(SI)`, `b.(100h)`, or `ES:(0)` — as opposed to a constant arithmetic expression like `(10+2)*3`.
     */
    private fun tryExtractParenMemory(
        s: String,
        segOverride: RegKind?,
        sizeOverride: OperandSize
    ): String? {
        val openIdx = s.indexOf('(')
        if (openIdx == -1 || !s.endsWith(")")) return null

        // Verify the opening '(' at openIdx matches the final ')' at s.length - 1
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in openIdx until s.length) {
            val c = s[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble && c == '(' -> depth++
                !inSingle && !inDouble && c == ')' -> {
                    depth--
                    if (depth == 0 && i < s.length - 1) {
                        // Closed before end (e.g. "(10 + 2) * 3") -> NOT a memory bracket!
                        return null
                    }
                }
            }
        }
        if (depth != 0) return null

        val prefixPart = s.substring(0, openIdx).trim()
        val inside = s.substring(openIdx + 1, s.length - 1).trim()
        if (inside.isEmpty()) return null

        val hasIndirectReg = containsIndirectRegister(inside)
        val hasPrefixIdentifier = prefixPart.isNotEmpty() && isValidIdentifier(prefixPart)
        if (prefixPart.isNotEmpty() && !hasPrefixIdentifier) return null

        val isMemory = hasIndirectReg || hasPrefixIdentifier || segOverride != null || sizeOverride != OperandSize.UNKNOWN
        if (!isMemory) return null

        return if (prefixPart.isNotEmpty()) "$prefixPart+$inside" else inside
    }

    private fun containsIndirectRegister(expr: String): Boolean {
        // Strip quoted literals before checking for BX/BP/SI/DI tokens
        val stripped = StringBuilder()
        var inSingle = false
        var inDouble = false
        for (c in expr) {
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> stripped.append(c)
            }
        }
        return INDIRECT_REG_REGEX.containsMatchIn(stripped.toString())
    }

    private fun parseMemoryExpression(
        expr: String,
        segOverride: RegKind?,
        sizeOverride: OperandSize,
        symbols: Map<String, SymbolInfo>,
        dataSeg: Int,
        currentOffset: Int,
        pass: Int
    ): Operand.Mem? {
        // Tokenize top-level '+' and '-' outside quotes and parentheses
        val terms = mutableListOf<Pair<Int, String>>() // (+1/-1, token)
        val cur = StringBuilder()
        var sign = 1
        var parenDepth = 0
        var inSingle = false
        var inDouble = false

        for (i in expr.indices) {
            val c = expr[i]
            when {
                c == '\'' && !inDouble -> { inSingle = !inSingle; cur.append(c) }
                c == '"' && !inSingle -> { inDouble = !inDouble; cur.append(c) }
                !inSingle && !inDouble && c == '(' -> { parenDepth++; cur.append(c) }
                !inSingle && !inDouble && c == ')' -> { parenDepth--; cur.append(c) }
                !inSingle && !inDouble && parenDepth == 0 && (c == '+' || c == '-') -> {
                    val tok = cur.toString().trim()
                    if (tok.isNotEmpty()) terms.add(sign to tok)
                    cur.clear()
                    sign = if (c == '+') 1 else -1
                }
                else -> cur.append(c)
            }
        }
        val last = cur.toString().trim()
        if (last.isNotEmpty()) terms.add(sign to last)
        if (terms.isEmpty()) return null

        var baseReg: RegKind? = null
        var indexReg: RegKind? = null
        var disp = 0
        var symName: String? = null
        var inferredSize = sizeOverride

        for ((termSign, tok) in terms) {
            val reg = RegKind.fromName(tok)
            if (reg != null) {
                if (termSign < 0) return null // Cannot subtract register in 8086 EA
                when (reg) {
                    RegKind.BX, RegKind.BP -> {
                        if (baseReg != null) return null
                        baseReg = reg
                    }
                    RegKind.SI, RegKind.DI -> {
                        if (indexReg != null) return null
                        indexReg = reg
                    }
                    else -> return null
                }
            } else {
                val sym = symbols[tok.uppercase()]
                if (sym != null) {
                    if (sym.isEqu) {
                        disp += termSign * sym.equValue
                    } else {
                        disp += termSign * sym.offset
                        symName = sym.name
                        if (inferredSize == OperandSize.UNKNOWN && sym.isDataVar) {
                            inferredSize = if (sym.isWord) OperandSize.WORD else OperandSize.BYTE
                        }
                    }
                } else {
                    val v = evaluateExpression(tok, symbols, dataSeg, currentOffset, pass)
                    if (v != null) {
                        disp += termSign * v
                    } else if (pass == 1 && isValidIdentifier(tok)) {
                        symName = tok.uppercase()
                    } else {
                        return null
                    }
                }
            }
        }

        return Operand.Mem(
            segmentOverride = segOverride,
            baseReg = baseReg,
            indexReg = indexReg,
            displacement = disp,
            size = inferredSize,
            symbolName = symName
        )
    }

    // --- Full Recursive-Descent Constant Expression Evaluator ---

    private fun containsCurrentOffsetToken(expr: String): Boolean {
        var inSingle = false
        var inDouble = false
        for (i in expr.indices) {
            val c = expr[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == '$' && !inSingle && !inDouble -> {
                    val prevOk = i == 0 || !expr[i - 1].isLetterOrDigit() && expr[i - 1] != '_'
                    val nextOk = i == expr.lastIndex || !expr[i + 1].isLetterOrDigit() && expr[i + 1] != '_'
                    if (prevOk && nextOk) return true
                }
            }
        }
        return false
    }

    private fun evaluateExpression(
        raw: String,
        symbols: Map<String, SymbolInfo>,
        dataSeg: Int,
        currentOffset: Int,
        pass: Int
    ): Int? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        val parser = ExprParser(s, symbols, dataSeg, currentOffset, pass)
        val result = parser.parseAddSub() ?: return null
        parser.skipWhitespace()
        return if (parser.isAtEnd()) result else null
    }

    private inner class ExprParser(
        private val input: String,
        private val symbols: Map<String, SymbolInfo>,
        private val dataSeg: Int,
        private val currentOffset: Int,
        private val pass: Int
    ) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        fun parseAddSub(): Int? {
            var left = parseMulDiv() ?: return null
            while (true) {
                skipWhitespace()
                if (isAtEnd()) break
                val op = input[pos]
                if (op != '+' && op != '-') break
                pos++
                val right = parseMulDiv() ?: return null
                left = if (op == '+') left + right else left - right
            }
            return left
        }

        private fun parseMulDiv(): Int? {
            var left = parseUnary() ?: return null
            while (true) {
                skipWhitespace()
                if (isAtEnd()) break
                val c = input[pos]
                if (c == '*' || c == '/') {
                    pos++
                    val right = parseUnary() ?: return null
                    if (c == '/') {
                        if (right == 0) return null
                        left /= right
                    } else {
                        left *= right
                    }
                } else if (matchKeyword("MOD")) {
                    val right = parseUnary() ?: return null
                    if (right == 0) return null
                    left %= right
                } else {
                    break
                }
            }
            return left
        }

        private fun parseUnary(): Int? {
            skipWhitespace()
            if (isAtEnd()) return null
            return when (input[pos]) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; parseUnary()?.let { -it } }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Int? {
            skipWhitespace()
            if (isAtEnd()) return null
            val c = input[pos]

            // Parenthesized subexpression
            if (c == '(') {
                pos++
                val inner = parseAddSub() ?: return null
                skipWhitespace()
                if (isAtEnd() || input[pos] != ')') return null
                pos++
                return inner
            }

            // Character or 2-character word literal ('A', 'AB', "Z")
            if (c == '\'' || c == '"') {
                val quote = c
                val endIdx = input.indexOf(quote, pos + 1)
                if (endIdx == -1) return null
                val content = input.substring(pos + 1, endIdx)
                pos = endIdx + 1
                return when (content.length) {
                    1 -> content[0].code and 0xFF
                    2 -> (content[0].code and 0xFF) or ((content[1].code and 0xFF) shl 8)
                    else -> null
                }
            }

            // Current offset counter '$'
            if (c == '$') {
                pos++
                return currentOffset
            }

            // Read token (number or identifier)
            val start = pos
            while (pos < input.length) {
                val ch = input[pos]
                if (ch.isLetterOrDigit() || ch == '_' || ch == '@' || ch == '?' || ch == '.' || ch == '$') {
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) return null
            val tok = input.substring(start, pos)

            if (tok.equals("@DATA", ignoreCase = true)) return dataSeg

            // Number literal
            parseNumberLiteral(tok)?.let { return it }

            // Symbol lookup
            val sym = symbols[tok.uppercase()]
            if (sym != null) {
                return if (sym.isEqu) sym.equValue else sym.offset
            }

            // Forward reference placeholder in Pass 1 (do NOT allow bare registers as constant values)
            if (pass == 1 && isValidIdentifier(tok) && RegKind.fromName(tok) == null) {
                return 0
            }
            return null
        }

        private fun matchKeyword(kw: String): Boolean {
            if (pos + kw.length > input.length) return false
            val slice = input.substring(pos, pos + kw.length)
            if (!slice.equals(kw, ignoreCase = true)) return false
            val afterPos = pos + kw.length
            if (afterPos < input.length && (input[afterPos].isLetterOrDigit() || input[afterPos] == '_')) {
                return false
            }
            pos = afterPos
            return true
        }
    }

    private fun parseNumberLiteral(raw: String): Int? {
        val s = raw.trim().replace("_", "")
        if (s.isEmpty()) return null
        return try {
            when {
                s.startsWith("0x", ignoreCase = true) -> s.substring(2).toLong(16).toInt()
                s.endsWith("h", ignoreCase = true) && s[0].isDigit() -> s.dropLast(1).toLong(16).toInt()
                s.startsWith("0b", ignoreCase = true) && s.length > 2 && s.substring(2).all { it == '0' || it == '1' } ->
                    s.substring(2).toLong(2).toInt()
                s.endsWith("b", ignoreCase = true) && s.length > 1 && s.dropLast(1).all { it == '0' || it == '1' } ->
                    s.dropLast(1).toLong(2).toInt()
                (s.endsWith("o", ignoreCase = true) || s.endsWith("q", ignoreCase = true)) && s[0].isDigit() ->
                    s.dropLast(1).toLong(8).toInt()
                s.endsWith("d", ignoreCase = true) && s[0].isDigit() -> s.dropLast(1).toLong(10).toInt()
                s.matches(Regex("^[+-]?[0-9]+$")) -> s.toLong(10).toInt()
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun isValidIdentifier(s: String): Boolean =
        s.matches(Regex("^[A-Za-z_@?.][A-Za-z0-9_@?.$]*$"))
}
