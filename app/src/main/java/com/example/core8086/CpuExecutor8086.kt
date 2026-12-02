package com.example.core8086

import java.util.Calendar

enum class ExecutionStatus {
    READY,
    RUNNING,
    WAITING_INPUT,
    HALTED,
    ERROR
}

data class ExecutionDelta(
    val previousRegs: CpuStateSnapshot,
    val memoryDeltas: List<MemoryByteDelta>,
    val previousConsole: DosConsoleSnapshot,
    val previousHalted: Boolean,
    val previousError: String?,
    val previousTerminationMessage: String? = null
)

/**
 * Full 16-bit Intel 8086 CPU Execution Engine.
 * Fetches, decodes, and executes authentic x86 machine code directly from 1MB RAM,
 * computes exact hardware flags, handles DOS/BIOS interrupts, and supports >= 1,000 steps of Step-Back.
 */
class CpuExecutor8086 {
    companion object {
        const val MAX_HISTORY_STEPS = 2000
    }

    val memory = Memory1MB()
    val regs = CpuRegisters()
    val console = DosConsole(memory)

    private val ioPorts = IntArray(65536)
    private val history = ArrayDeque<ExecutionDelta>(MAX_HISTORY_STEPS + 1)

    var loadedProgram: AssembledProgram? = null
        private set
    var halted: Boolean = false
        private set
    var errorMessage: String? = null
        private set
    var terminationMessage: String? = null
        private set
    var lastRequestedDelayMicros: Long = 0L
        private set
    var stepsExecuted: Long = 0
        private set

    val canStepBack: Boolean get() = history.isNotEmpty()
    val historyCount: Int get() = history.size
    val isWaitingForInput: Boolean get() = console.inputRequest !is ConsoleInputRequest.None

    val status: ExecutionStatus
        get() = when {
            errorMessage != null -> ExecutionStatus.ERROR
            halted -> ExecutionStatus.HALTED
            isWaitingForInput -> ExecutionStatus.WAITING_INPUT
            else -> ExecutionStatus.READY
        }

    fun loadProgram(program: AssembledProgram) {
        loadedProgram = program
        reload()
    }

    fun loadDefaultEmptyState() {
        val emptyProgram = AssembledProgram(
            isComFormat = true,
            initialCs = Assembler8086.DEFAULT_COM_SEG,
            initialIp = 0x0100,
            initialDs = Assembler8086.DEFAULT_COM_SEG,
            initialEs = Assembler8086.DEFAULT_COM_SEG,
            initialSs = Assembler8086.DEFAULT_COM_SEG,
            initialSp = 0xFFFE,
            codeBytes = emptyMap(),
            variables = emptyList(),
            symbols = emptyMap(),
            addressToSourceLine = emptyMap(),
            totalSizeBytes = 0,
            sourceLines = emptyList()
        )
        loadProgram(emptyProgram)
    }

    fun reload() {
        val prog = loadedProgram ?: return
        memory.clear()
        console.clear()
        history.clear()
        ioPorts.fill(0)
        halted = false
        errorMessage = null
        terminationMessage = null
        lastRequestedDelayMicros = 0L
        stepsExecuted = 0

        // Authentic DOS .COM PSP setup: write INT 20h (CD 20) at CS:0000h so top-level RET terminates cleanly
        if (prog.isComFormat) {
            memory.writeByte(prog.initialCs, 0x0000, 0xCD)
            memory.writeByte(prog.initialCs, 0x0001, 0x20)
            memory.writeWord(prog.initialSs, prog.initialSp, 0x0000)
        }

        for ((physStart, bytes) in prog.codeBytes) {
            for (i in bytes.indices) {
                memory.writeBytePhysical(physStart + i, bytes[i].toInt() and 0xFF)
            }
        }

        regs.reset(
            cs = prog.initialCs,
            ip = prog.initialIp,
            ds = prog.initialDs,
            es = prog.initialEs,
            ss = prog.initialSs,
            sp = prog.initialSp
        )
    }

    fun stepBack(): Boolean {
        val delta = history.removeLastOrNull() ?: return false
        regs.restore(delta.previousRegs)
        memory.applyRollbackDeltas(delta.memoryDeltas)
        console.restoreMetadata(delta.previousConsole)
        halted = delta.previousHalted
        errorMessage = delta.previousError
        terminationMessage = delta.previousTerminationMessage
        lastRequestedDelayMicros = 0L
        if (stepsExecuted > 0) stepsExecuted--
        return true
    }

    /**
     * Enqueues a keypress into the DOS/BIOS keyboard type-ahead buffer (used by INT 16h AH=01h,
     * INT 21h AH=06h/0Bh/0Ch), or immediately satisfies a pending blocking input interrupt.
     */
    fun enqueueConsoleKey(ch: Char) {
        if (isWaitingForInput) {
            submitConsoleChar(ch)
        } else {
            val code = if (ch == '\n') 0x0D else (ch.code and 0xFF)
            console.enqueueKey(code, scanCodeFor(ch))
        }
    }

    /**
     * Submits a single interactive key character to fulfill pending INT 21h (01h/07h/08h/0Ah) or INT 16h (00h).
     */
    fun submitConsoleChar(ch: Char): Boolean {
        val req = console.inputRequest
        if (req is ConsoleInputRequest.None) return false

        val beforeRegs = regs.snapshot()
        val beforeConsole = console.snapshot()
        val beforeHalted = halted
        val beforeErr = errorMessage
        val beforeTerm = terminationMessage
        memory.beginStepRecording()

        when (req) {
            is ConsoleInputRequest.DosReadCharEcho -> {
                val code = if (ch == '\n') 0x0D else (ch.code and 0xFF)
                regs.al = code
                if (code == 0x0D) {
                    console.writeChar('\r')
                    console.writeChar('\n')
                } else {
                    console.writeChar(code.toChar())
                }
                console.inputRequest = ConsoleInputRequest.None
            }
            is ConsoleInputRequest.DosReadCharNoEcho -> {
                val code = if (ch == '\n') 0x0D else (ch.code and 0xFF)
                regs.al = code
                console.inputRequest = ConsoleInputRequest.None
            }
            is ConsoleInputRequest.BiosWaitKey -> {
                val code = if (ch == '\n') 0x0D else (ch.code and 0xFF)
                regs.al = code
                regs.ah = scanCodeFor(ch)
                console.inputRequest = ConsoleInputRequest.None
            }
            is ConsoleInputRequest.DosBufferedInput -> {
                if (ch == '\r' || ch == '\n') {
                    // Commit buffered input to DS:DX
                    val text = req.currentBuffer
                    memory.writeByte(req.bufferSeg, (req.bufferOff + 1) and 0xFFFF, text.length)
                    for (i in text.indices) {
                        memory.writeByte(req.bufferSeg, (req.bufferOff + 2 + i) and 0xFFFF, text[i].code)
                    }
                    memory.writeByte(req.bufferSeg, (req.bufferOff + 2 + text.length) and 0xFFFF, 0x0D)
                    console.writeChar('\r')
                    console.writeChar('\n')
                    console.inputRequest = ConsoleInputRequest.None
                } else if (ch == '\b' || ch.code == 0x7F) {
                    if (req.currentBuffer.isNotEmpty()) {
                        console.writeChar('\b')
                        console.inputRequest = req.copy(currentBuffer = req.currentBuffer.dropLast(1))
                    }
                } else if (ch.code in 32..126) {
                    val maxUsable = (req.maxChars - 1).coerceAtLeast(0)
                    if (req.currentBuffer.length < maxUsable) {
                        console.writeChar(ch)
                        console.inputRequest = req.copy(currentBuffer = req.currentBuffer + ch)
                    }
                }
            }
            ConsoleInputRequest.None -> {}
        }

        val deltas = memory.finishStepRecording()
        pushDelta(ExecutionDelta(beforeRegs, deltas, beforeConsole, beforeHalted, beforeErr, beforeTerm))
        return true
    }

    fun submitConsoleText(text: String, sendEnter: Boolean = true) {
        for (c in text) {
            if (!isWaitingForInput) break
            submitConsoleChar(c)
        }
        if (sendEnter && isWaitingForInput) {
            submitConsoleChar('\r')
        }
    }

    private fun scanCodeFor(ch: Char): Int = when (ch) {
        '\r', '\n' -> 0x1C
        '\b' -> 0x0E
        ' ' -> 0x39
        else -> (ch.uppercaseChar().code and 0x7F)
    }

    private fun pushDelta(delta: ExecutionDelta) {
        if (history.size >= MAX_HISTORY_STEPS) {
            history.removeFirst()
        }
        history.addLast(delta)
    }

    // --- Core Fetch / Decode / Execute ---

    fun step(): ExecutionStatus {
        lastRequestedDelayMicros = 0L
        if (halted || errorMessage != null || isWaitingForInput) {
            return status
        }

        val beforeRegs = regs.snapshot()
        val beforeConsole = console.snapshot()
        val beforeHalted = halted
        val beforeErr = errorMessage
        val beforeTerm = terminationMessage
        memory.beginStepRecording()

        try {
            executeOneInstruction()
            stepsExecuted++
        } catch (e: Exception) {
            errorMessage = e.message ?: "CPU execution fault at ${Disassembler8086.formatHex16(regs.cs)}:${Disassembler8086.formatHex16(regs.ip)}"
            halted = true
        }

        val deltas = memory.finishStepRecording()
        pushDelta(ExecutionDelta(beforeRegs, deltas, beforeConsole, beforeHalted, beforeErr, beforeTerm))
        return status
    }

    private fun fetch8(): Int {
        val b = memory.readByte(regs.cs, regs.ip)
        regs.ip = (regs.ip + 1) and 0xFFFF
        return b
    }

    private fun fetch16(): Int {
        val lo = fetch8()
        val hi = fetch8()
        return lo or (hi shl 8)
    }

    private fun push16(value: Int) {
        regs.sp = (regs.sp - 2) and 0xFFFF
        memory.writeWord(regs.ss, regs.sp, value and 0xFFFF)
    }

    private fun pop16(): Int {
        val v = memory.readWord(regs.ss, regs.sp)
        regs.sp = (regs.sp + 2) and 0xFFFF
        return v
    }

    private data class EffectiveAddress(
        val isReg: Boolean,
        val regCode: Int = 0,
        val segment: Int = 0,
        val offset: Int = 0
    )

    private fun decodeModRm(modrm: Int, segOverride: RegKind?): EffectiveAddress {
        val mod = (modrm ushr 6) and 3
        val rm = modrm and 7
        if (mod == 3) {
            return EffectiveAddress(isReg = true, regCode = rm)
        }
        if (mod == 0 && rm == 6) {
            val disp16 = fetch16()
            val seg = resolveSegment(segOverride, defaultSs = false)
            return EffectiveAddress(isReg = false, segment = seg, offset = disp16)
        }

        val usesBp = (rm == 2 || rm == 3 || rm == 6)
        val base = when (rm) {
            0 -> regs.bx + regs.si
            1 -> regs.bx + regs.di
            2 -> regs.bp + regs.si
            3 -> regs.bp + regs.di
            4 -> regs.si
            5 -> regs.di
            6 -> regs.bp
            7 -> regs.bx
            else -> 0
        }
        val disp = when (mod) {
            0 -> 0
            1 -> fetch8().toByte().toInt()
            else -> fetch16().toShort().toInt()
        }
        val seg = resolveSegment(segOverride, defaultSs = usesBp)
        return EffectiveAddress(isReg = false, segment = seg, offset = (base + disp) and 0xFFFF)
    }

    private fun resolveSegment(override: RegKind?, defaultSs: Boolean): Int {
        return when (override) {
            RegKind.ES -> regs.es
            RegKind.CS -> regs.cs
            RegKind.SS -> regs.ss
            RegKind.DS -> regs.ds
            else -> if (defaultSs) regs.ss else regs.ds
        }
    }

    private fun readReg(code: Int, isWord: Boolean): Int =
        if (isWord) readReg16(code) else readReg8(code)

    private fun writeReg(code: Int, isWord: Boolean, value: Int) {
        if (isWord) writeReg16(code, value) else writeReg8(code, value)
    }

    private fun readReg8(code: Int): Int = when (code and 7) {
        0 -> regs.al; 1 -> regs.cl; 2 -> regs.dl; 3 -> regs.bl
        4 -> regs.ah; 5 -> regs.ch; 6 -> regs.dh; 7 -> regs.bh
        else -> 0
    }

    private fun writeReg8(code: Int, v: Int) {
        when (code and 7) {
            0 -> regs.al = v; 1 -> regs.cl = v; 2 -> regs.dl = v; 3 -> regs.bl = v
            4 -> regs.ah = v; 5 -> regs.ch = v; 6 -> regs.dh = v; 7 -> regs.bh = v
        }
    }

    private fun readReg16(code: Int): Int = when (code and 7) {
        0 -> regs.ax; 1 -> regs.cx; 2 -> regs.dx; 3 -> regs.bx
        4 -> regs.sp; 5 -> regs.bp; 6 -> regs.si; 7 -> regs.di
        else -> 0
    }

    private fun writeReg16(code: Int, v: Int) {
        when (code and 7) {
            0 -> regs.ax = v; 1 -> regs.cx = v; 2 -> regs.dx = v; 3 -> regs.bx = v
            4 -> regs.sp = v; 5 -> regs.bp = v; 6 -> regs.si = v; 7 -> regs.di = v
        }
    }

    private fun readSeg(code: Int): Int = when (code and 3) {
        0 -> regs.es; 1 -> regs.cs; 2 -> regs.ss; 3 -> regs.ds; else -> regs.ds
    }

    private fun writeSeg(code: Int, v: Int) {
        when (code and 3) {
            0 -> regs.es = v; 1 -> regs.cs = v; 2 -> regs.ss = v; 3 -> regs.ds = v
        }
    }

    private fun readEa(ea: EffectiveAddress, isWord: Boolean): Int {
        return if (ea.isReg) readReg(ea.regCode, isWord)
        else if (isWord) memory.readWord(ea.segment, ea.offset)
        else memory.readByte(ea.segment, ea.offset)
    }

    private fun writeEa(ea: EffectiveAddress, isWord: Boolean, value: Int) {
        if (ea.isReg) writeReg(ea.regCode, isWord, value)
        else if (isWord) memory.writeWord(ea.segment, ea.offset, value)
        else memory.writeByte(ea.segment, ea.offset, value)
    }

    // --- Hardware-Accurate ALU Flag Helpers ---

    private fun aluAdd(a: Int, b: Int, carryIn: Int, isWord: Boolean): Int {
        val mask = if (isWord) 0xFFFF else 0xFF
        val signBit = if (isWord) 0x8000 else 0x80
        val ua = a and mask
        val ub = b and mask
        val sum = ua + ub + carryIn
        val res = sum and mask
        regs.cf = sum > mask
        regs.af = ((ua xor ub xor res) and 0x10) != 0
        regs.of = (((ua xor res) and (ub xor res)) and signBit) != 0
        regs.updateSZP(res, isWord)
        return res
    }

    private fun aluSub(a: Int, b: Int, borrowIn: Int, isWord: Boolean): Int {
        val mask = if (isWord) 0xFFFF else 0xFF
        val signBit = if (isWord) 0x8000 else 0x80
        val ua = a and mask
        val ub = b and mask
        val diff = ua - ub - borrowIn
        val res = diff and mask
        regs.cf = diff < 0
        regs.af = ((ua xor ub xor res) and 0x10) != 0
        regs.of = (((ua xor ub) and (ua xor res)) and signBit) != 0
        regs.updateSZP(res, isWord)
        return res
    }

    private fun aluLogic(res: Int, isWord: Boolean): Int {
        val mask = if (isWord) 0xFFFF else 0xFF
        val masked = res and mask
        regs.cf = false
        regs.of = false
        regs.af = false
        regs.updateSZP(masked, isWord)
        return masked
    }

    private fun execAluOp(opIdx: Int, a: Int, b: Int, isWord: Boolean): Int? {
        return when (opIdx) {
            0 -> aluAdd(a, b, 0, isWord)                                 // ADD
            1 -> aluLogic(a or b, isWord)                                // OR
            2 -> aluAdd(a, b, if (regs.cf) 1 else 0, isWord)             // ADC
            3 -> aluSub(a, b, if (regs.cf) 1 else 0, isWord)             // SBB
            4 -> aluLogic(a and b, isWord)                               // AND
            5 -> aluSub(a, b, 0, isWord)                                 // SUB
            6 -> aluLogic(a xor b, isWord)                               // XOR
            7 -> { aluSub(a, b, 0, isWord); null }                       // CMP (flags only)
            else -> a
        }
    }

    private fun execShiftRotate(ext: Int, value: Int, rawCount: Int, isWord: Boolean): Int {
        // Authentic 8086 uses the full 8-bit count (0..255), NOT masked to 0x1F (which began on 80186/286)
        val raw = rawCount and 0xFF
        if (raw == 0) return value
        val bits = if (isWord) 16 else 8
        val mask = if (isWord) 0xFFFF else 0xFF
        val signBit = if (isWord) 0x8000 else 0x80
        var v = value and mask

        when (ext) {
            0 -> { // ROL
                val eff = if (raw % bits == 0) bits else raw % bits
                repeat(eff) {
                    val msb = (v and signBit) != 0
                    v = ((v shl 1) or (if (msb) 1 else 0)) and mask
                    regs.cf = msb
                }
                if (raw == 1) regs.of = ((v and signBit) != 0) xor regs.cf
            }
            1 -> { // ROR
                val eff = if (raw % bits == 0) bits else raw % bits
                repeat(eff) {
                    val lsb = (v and 1) != 0
                    v = ((v ushr 1) or (if (lsb) signBit else 0)) and mask
                    regs.cf = lsb
                }
                if (raw == 1) {
                    val b1 = (v and signBit) != 0
                    val b2 = (v and (signBit ushr 1)) != 0
                    regs.of = b1 xor b2
                }
            }
            2 -> { // RCL
                val eff = raw % (bits + 1)
                repeat(eff) {
                    val oldCf = if (regs.cf) 1 else 0
                    val msb = (v and signBit) != 0
                    v = ((v shl 1) or oldCf) and mask
                    regs.cf = msb
                }
                if (raw == 1) regs.of = ((v and signBit) != 0) xor regs.cf
            }
            3 -> { // RCR
                val eff = raw % (bits + 1)
                repeat(eff) {
                    val oldCf = if (regs.cf) signBit else 0
                    val lsb = (v and 1) != 0
                    v = ((v ushr 1) or oldCf) and mask
                    regs.cf = lsb
                }
                if (raw == 1) {
                    val b1 = (v and signBit) != 0
                    val b2 = (v and (signBit ushr 1)) != 0
                    regs.of = b1 xor b2
                }
            }
            4, 6 -> { // SHL / SAL
                val eff = raw.coerceAtMost(bits + 1)
                var lastCarry = false
                repeat(eff) {
                    lastCarry = (v and signBit) != 0
                    v = (v shl 1) and mask
                }
                regs.cf = lastCarry
                if (raw == 1) regs.of = ((v and signBit) != 0) xor regs.cf
                regs.updateSZP(v, isWord)
            }
            5 -> { // SHR
                val origMsb = (v and signBit) != 0
                val eff = raw.coerceAtMost(bits + 1)
                var lastCarry = false
                repeat(eff) {
                    lastCarry = (v and 1) != 0
                    v = (v ushr 1) and mask
                }
                regs.cf = lastCarry
                if (raw == 1) regs.of = origMsb
                regs.updateSZP(v, isWord)
            }
            7 -> { // SAR
                val sign = v and signBit
                val eff = raw.coerceAtMost(bits + 1)
                var lastCarry = false
                repeat(eff) {
                    lastCarry = (v and 1) != 0
                    v = ((v ushr 1) or sign) and mask
                }
                regs.cf = lastCarry
                if (raw == 1) regs.of = false
                regs.updateSZP(v, isWord)
            }
        }
        return v and mask
    }

    private fun evalCondition(cc: Int): Boolean = when (cc and 0xF) {
        0x0 -> regs.of                                  // JO
        0x1 -> !regs.of                                 // JNO
        0x2 -> regs.cf                                  // JB/JC/JNAE
        0x3 -> !regs.cf                                 // JAE/JNB/JNC
        0x4 -> regs.zf                                  // JE/JZ
        0x5 -> !regs.zf                                 // JNE/JNZ
        0x6 -> regs.cf || regs.zf                       // JBE/JNA
        0x7 -> !regs.cf && !regs.zf                     // JA/JNBE
        0x8 -> regs.sf                                  // JS
        0x9 -> !regs.sf                                 // JNS
        0xA -> regs.pf                                  // JP/JPE
        0xB -> !regs.pf                                 // JNP/JPO
        0xC -> regs.sf != regs.of                       // JL/JNGE
        0xD -> regs.sf == regs.of                       // JGE/JNL
        0xE -> regs.zf || (regs.sf != regs.of)          // JLE/JNG
        0xF -> !regs.zf && (regs.sf == regs.of)         // JG/JNLE
        else -> false
    }

    private fun executeOneInstruction() {
        var segOverride: RegKind? = null
        var repMode = 0 // 0=none, 1=REP/REPE(F3), 2=REPNE(F2)
        var op = fetch8()

        var prefixGuard = 0
        while (prefixGuard < 4) {
            when (op) {
                0x26 -> { segOverride = RegKind.ES; op = fetch8(); prefixGuard++ }
                0x2E -> { segOverride = RegKind.CS; op = fetch8(); prefixGuard++ }
                0x36 -> { segOverride = RegKind.SS; op = fetch8(); prefixGuard++ }
                0x3E -> { segOverride = RegKind.DS; op = fetch8(); prefixGuard++ }
                0xF2 -> { repMode = 2; op = fetch8(); prefixGuard++ }
                0xF3 -> { repMode = 1; op = fetch8(); prefixGuard++ }
                else -> break
            }
        }

        when (op) {
            // ALU family 0x00..0x3F
            in 0x00..0x3F -> {
                val aluIdx = (op ushr 3) and 7
                when (val sub = op and 7) {
                    0, 1 -> {
                        val isW = sub == 1
                        val modrm = fetch8()
                        val reg = (modrm ushr 3) and 7
                        val ea = decodeModRm(modrm, segOverride)
                        val res = execAluOp(aluIdx, readEa(ea, isW), readReg(reg, isW), isW)
                        if (res != null) writeEa(ea, isW, res)
                    }
                    2, 3 -> {
                        val isW = sub == 3
                        val modrm = fetch8()
                        val reg = (modrm ushr 3) and 7
                        val ea = decodeModRm(modrm, segOverride)
                        val res = execAluOp(aluIdx, readReg(reg, isW), readEa(ea, isW), isW)
                        if (res != null) writeReg(reg, isW, res)
                    }
                    4 -> {
                        val imm = fetch8()
                        val res = execAluOp(aluIdx, regs.al, imm, false)
                        if (res != null) regs.al = res
                    }
                    5 -> {
                        val imm = fetch16()
                        val res = execAluOp(aluIdx, regs.ax, imm, true)
                        if (res != null) regs.ax = res
                    }
                    6 -> when (op) {
                        0x06 -> push16(regs.es)
                        0x0E -> push16(regs.cs)
                        0x16 -> push16(regs.ss)
                        0x1E -> push16(regs.ds)
                    }
                    7 -> when (op) {
                        0x07 -> regs.es = pop16()
                        0x17 -> regs.ss = pop16()
                        0x1F -> regs.ds = pop16()
                        0x27 -> execDaa()
                        0x2F -> execDas()
                        0x37 -> execAaa()
                        0x3F -> execAas()
                    }
                }
            }

            // INC r16 (preserve CF)
            in 0x40..0x47 -> {
                val r = op - 0x40
                val savedCf = regs.cf
                val res = aluAdd(readReg16(r), 1, 0, true)
                regs.cf = savedCf
                writeReg16(r, res)
            }
            // DEC r16 (preserve CF)
            in 0x48..0x4F -> {
                val r = op - 0x48
                val savedCf = regs.cf
                val res = aluSub(readReg16(r), 1, 0, true)
                regs.cf = savedCf
                writeReg16(r, res)
            }
            // PUSH r16
            in 0x50..0x57 -> push16(readReg16(op - 0x50))
            // POP r16
            in 0x58..0x5F -> writeReg16(op - 0x58, pop16())
            // PUSHA / POPA (80186+ supported by emu8086)
            0x60 -> {
                val origSp = regs.sp
                push16(regs.ax)
                push16(regs.cx)
                push16(regs.dx)
                push16(regs.bx)
                push16(origSp)
                push16(regs.bp)
                push16(regs.si)
                push16(regs.di)
            }
            0x61 -> {
                regs.di = pop16()
                regs.si = pop16()
                regs.bp = pop16()
                pop16() // discard saved SP
                regs.bx = pop16()
                regs.dx = pop16()
                regs.cx = pop16()
                regs.ax = pop16()
            }
            // PUSH imm16 / PUSH imm8 (sign-extended)
            0x68 -> push16(fetch16())
            0x6A -> push16(fetch8().toByte().toInt() and 0xFFFF)

            // Conditional jumps 0x70..0x7F
            in 0x70..0x7F -> {
                val rel = fetch8().toByte().toInt()
                if (evalCondition(op - 0x70)) {
                    regs.ip = (regs.ip + rel) and 0xFFFF
                }
            }

            // ALU r/m, imm (0x82 is an authentic 8086 alias for 0x80)
            0x80, 0x81, 0x82, 0x83 -> {
                val isW = op == 0x81 || op == 0x83
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                val imm = when (op) {
                    0x80, 0x82 -> fetch8()
                    0x81 -> fetch16()
                    else -> fetch8().toByte().toInt() and 0xFFFF
                }
                val res = execAluOp(ext, readEa(ea, isW), imm, isW)
                if (res != null) writeEa(ea, isW, res)
            }

            // TEST r/m, r
            0x84, 0x85 -> {
                val isW = op == 0x85
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                aluLogic(readEa(ea, isW) and readReg(reg, isW), isW)
            }

            // XCHG r/m, r
            0x86, 0x87 -> {
                val isW = op == 0x87
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                val vEa = readEa(ea, isW)
                val vReg = readReg(reg, isW)
                writeEa(ea, isW, vReg)
                writeReg(reg, isW, vEa)
            }

            // MOV r/m, r
            0x88, 0x89 -> {
                val isW = op == 0x89
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                writeEa(ea, isW, readReg(reg, isW))
            }

            // MOV r, r/m
            0x8A, 0x8B -> {
                val isW = op == 0x8B
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                writeReg(reg, isW, readEa(ea, isW))
            }

            // MOV r/m16, Sreg
            0x8C -> {
                val modrm = fetch8()
                val sreg = (modrm ushr 3) and 3
                val ea = decodeModRm(modrm, segOverride)
                writeEa(ea, true, readSeg(sreg))
            }

            // LEA r16, m
            0x8D -> {
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                writeReg16(reg, ea.offset)
            }

            // MOV Sreg, r/m16
            0x8E -> {
                val modrm = fetch8()
                val sreg = (modrm ushr 3) and 3
                val ea = decodeModRm(modrm, segOverride)
                writeSeg(sreg, readEa(ea, true))
            }

            // POP r/m16
            0x8F -> {
                val modrm = fetch8()
                val ea = decodeModRm(modrm, segOverride)
                writeEa(ea, true, pop16())
            }

            // NOP
            0x90 -> {}

            // XCHG AX, r16
            in 0x91..0x97 -> {
                val r = op - 0x90
                val tmp = regs.ax
                regs.ax = readReg16(r)
                writeReg16(r, tmp)
            }

            // CBW / CWD
            0x98 -> regs.ax = regs.al.toByte().toInt() and 0xFFFF
            0x99 -> regs.dx = if ((regs.ax and 0x8000) != 0) 0xFFFF else 0x0000

            // WAIT / FWAIT
            0x9B -> {}

            // PUSHF / POPF / SAHF / LAHF
            0x9C -> push16(regs.flags)
            0x9D -> regs.flags = pop16()
            0x9E -> regs.flags = (regs.flags and 0xFF00) or (regs.ah and 0xD5) or 0x02
            0x9F -> regs.ah = regs.flags and 0xFF

            // MOV AL/AX <-> moffs
            0xA0 -> regs.al = memory.readByte(resolveSegment(segOverride, false), fetch16())
            0xA1 -> regs.ax = memory.readWord(resolveSegment(segOverride, false), fetch16())
            0xA2 -> memory.writeByte(resolveSegment(segOverride, false), fetch16(), regs.al)
            0xA3 -> memory.writeWord(resolveSegment(segOverride, false), fetch16(), regs.ax)

            // String operations with optional REP / REPE / REPNE
            0xA4, 0xA5, 0xA6, 0xA7, 0xAA, 0xAB, 0xAC, 0xAD, 0xAE, 0xAF -> {
                execStringOp(op, repMode, segOverride)
            }

            // MOV r8, imm8 / MOV r16, imm16
            in 0xB0..0xB7 -> writeReg8(op - 0xB0, fetch8())
            in 0xB8..0xBF -> writeReg16(op - 0xB8, fetch16())

            // Shift/Rotate by imm8 (C0/C1)
            0xC0, 0xC1 -> {
                val isW = op == 0xC1
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                val cnt = fetch8()
                writeEa(ea, isW, execShiftRotate(ext, readEa(ea, isW), cnt, isW))
            }

            // RET imm16 / RET
            0xC2 -> {
                val popBytes = fetch16()
                regs.ip = pop16()
                regs.sp = (regs.sp + popBytes) and 0xFFFF
            }
            0xC3 -> regs.ip = pop16()

            // LES / LDS
            0xC4, 0xC5 -> {
                val modrm = fetch8()
                val reg = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                val off = memory.readWord(ea.segment, ea.offset)
                val seg = memory.readWord(ea.segment, (ea.offset + 2) and 0xFFFF)
                writeReg16(reg, off)
                if (op == 0xC4) regs.es = seg else regs.ds = seg
            }

            // MOV r/m, imm
            0xC6, 0xC7 -> {
                val isW = op == 0xC7
                val modrm = fetch8()
                val ea = decodeModRm(modrm, segOverride)
                val imm = if (isW) fetch16() else fetch8()
                writeEa(ea, isW, imm)
            }

            // INT 3 / INT imm8 / INTO
            0xCC -> handleInterrupt(3)
            0xCD -> handleInterrupt(fetch8())
            0xCE -> if (regs.of) handleInterrupt(4)

            // IRET
            0xCF -> {
                regs.ip = pop16()
                regs.cs = pop16()
                regs.flags = pop16()
            }

            // Shift/Rotate by 1 or CL
            0xD0, 0xD1, 0xD2, 0xD3 -> {
                val isW = (op and 1) != 0
                val cnt = if ((op and 2) != 0) regs.cl else 1
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                writeEa(ea, isW, execShiftRotate(ext, readEa(ea, isW), cnt, isW))
            }

            // AAM / AAD (with imm8 base, default 0Ah)
            0xD4 -> {
                val base = fetch8()
                if (base == 0) throw ArithmeticException("AAM division by zero (INT 0)")
                val tempAl = regs.al
                regs.ah = tempAl / base
                regs.al = tempAl % base
                regs.updateSZP(regs.al, false)
            }
            0xD5 -> {
                val base = fetch8()
                val res = (regs.al + regs.ah * base) and 0xFF
                regs.al = res
                regs.ah = 0
                regs.updateSZP(regs.al, false)
            }

            // XLAT
            0xD7 -> {
                val seg = resolveSegment(segOverride, false)
                regs.al = memory.readByte(seg, (regs.bx + regs.al) and 0xFFFF)
            }

            // LOOPNE, LOOPE, LOOP, JCXZ
            0xE0 -> {
                val rel = fetch8().toByte().toInt()
                regs.cx = (regs.cx - 1) and 0xFFFF
                if (regs.cx != 0 && !regs.zf) regs.ip = (regs.ip + rel) and 0xFFFF
            }
            0xE1 -> {
                val rel = fetch8().toByte().toInt()
                regs.cx = (regs.cx - 1) and 0xFFFF
                if (regs.cx != 0 && regs.zf) regs.ip = (regs.ip + rel) and 0xFFFF
            }
            0xE2 -> {
                val rel = fetch8().toByte().toInt()
                regs.cx = (regs.cx - 1) and 0xFFFF
                if (regs.cx != 0) regs.ip = (regs.ip + rel) and 0xFFFF
            }
            0xE3 -> {
                val rel = fetch8().toByte().toInt()
                if (regs.cx == 0) regs.ip = (regs.ip + rel) and 0xFFFF
            }

            // IN / OUT
            0xE4 -> regs.al = ioPorts[fetch8()] and 0xFF
            0xE5 -> {
                val p = fetch8()
                regs.ax = (ioPorts[p] and 0xFF) or ((ioPorts[(p + 1) and 0xFFFF] and 0xFF) shl 8)
            }
            0xE6 -> ioPorts[fetch8()] = regs.al
            0xE7 -> {
                val p = fetch8()
                ioPorts[p] = regs.al
                ioPorts[(p + 1) and 0xFFFF] = regs.ah
            }
            0xEC -> regs.al = ioPorts[regs.dx] and 0xFF
            0xED -> regs.ax = (ioPorts[regs.dx] and 0xFF) or ((ioPorts[(regs.dx + 1) and 0xFFFF] and 0xFF) shl 8)
            0xEE -> ioPorts[regs.dx] = regs.al
            0xEF -> {
                ioPorts[regs.dx] = regs.al
                ioPorts[(regs.dx + 1) and 0xFFFF] = regs.ah
            }

            // CALL rel16 / JMP rel16 / JMP rel8
            0xE8 -> {
                val rel = fetch16().toShort().toInt()
                push16(regs.ip)
                regs.ip = (regs.ip + rel) and 0xFFFF
            }
            0xE9 -> {
                val rel = fetch16().toShort().toInt()
                regs.ip = (regs.ip + rel) and 0xFFFF
            }
            0xEB -> {
                val rel = fetch8().toByte().toInt()
                regs.ip = (regs.ip + rel) and 0xFFFF
            }

            // HLT & Flags
            0xF4 -> halted = true
            0xF5 -> regs.cf = !regs.cf
            0xF8 -> regs.cf = false
            0xF9 -> regs.cf = true
            0xFA -> regs.intf = false
            0xFB -> regs.intf = true
            0xFC -> regs.df = false
            0xFD -> regs.df = true

            // Unary F6/F7: TEST, NOT, NEG, MUL, IMUL, DIV, IDIV
            0xF6, 0xF7 -> {
                val isW = op == 0xF7
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                val v = readEa(ea, isW)
                when (ext) {
                    0, 1 -> {
                        val imm = if (isW) fetch16() else fetch8()
                        aluLogic(v and imm, isW)
                    }
                    2 -> writeEa(ea, isW, v.inv()) // NOT (flags unaffected)
                    3 -> { // NEG
                        val res = aluSub(0, v, 0, isW)
                        regs.cf = v != 0
                        writeEa(ea, isW, res)
                    }
                    4 -> { // MUL
                        if (!isW) {
                            val prod = (regs.al and 0xFF) * (v and 0xFF)
                            regs.ax = prod
                            val ov = regs.ah != 0
                            regs.cf = ov; regs.of = ov
                        } else {
                            val prod = (regs.ax and 0xFFFF).toLong() * (v and 0xFFFF).toLong()
                            regs.ax = (prod and 0xFFFF).toInt()
                            regs.dx = ((prod ushr 16) and 0xFFFF).toInt()
                            val ov = regs.dx != 0
                            regs.cf = ov; regs.of = ov
                        }
                    }
                    5 -> { // IMUL
                        if (!isW) {
                            val prod = regs.al.toByte().toInt() * v.toByte().toInt()
                            regs.ax = prod and 0xFFFF
                            val ov = prod < -128 || prod > 127
                            regs.cf = ov; regs.of = ov
                        } else {
                            val prod = regs.ax.toShort().toLong() * v.toShort().toLong()
                            regs.ax = (prod and 0xFFFF).toInt()
                            regs.dx = ((prod ushr 16) and 0xFFFF).toInt()
                            val ov = prod < -32768L || prod > 32767L
                            regs.cf = ov; regs.of = ov
                        }
                    }
                    6 -> { // DIV
                        if (v == 0) throw ArithmeticException("Division by zero (INT 0)")
                        if (!isW) {
                            val dividend = regs.ax and 0xFFFF
                            val q = dividend / (v and 0xFF)
                            val r = dividend % (v and 0xFF)
                            if (q > 0xFF) throw ArithmeticException("8-bit DIV quotient overflow")
                            regs.al = q; regs.ah = r
                        } else {
                            val dividend = ((regs.dx and 0xFFFF).toLong() shl 16) or (regs.ax and 0xFFFF).toLong()
                            val divisor = (v and 0xFFFF).toLong()
                            val q = dividend / divisor
                            val r = dividend % divisor
                            if (q > 0xFFFFL) throw ArithmeticException("16-bit DIV quotient overflow")
                            regs.ax = q.toInt(); regs.dx = r.toInt()
                        }
                    }
                    7 -> { // IDIV
                        if (v == 0) throw ArithmeticException("Signed division by zero (INT 0)")
                        if (!isW) {
                            val dividend = regs.ax.toShort().toInt()
                            val divisor = v.toByte().toInt()
                            val q = dividend / divisor
                            val r = dividend % divisor
                            if (q < -128 || q > 127) throw ArithmeticException("8-bit IDIV quotient overflow")
                            regs.al = q and 0xFF; regs.ah = r and 0xFF
                        } else {
                            // Use 64-bit Long to avoid JVM Int.MIN_VALUE / -1 overflow trap
                            val dividend = (regs.dx.toShort().toLong() shl 16) or (regs.ax and 0xFFFF).toLong()
                            val divisor = v.toShort().toLong()
                            val q = dividend / divisor
                            val r = dividend % divisor
                            if (q < -32768L || q > 32767L) throw ArithmeticException("16-bit IDIV quotient overflow")
                            regs.ax = (q and 0xFFFFL).toInt()
                            regs.dx = (r and 0xFFFFL).toInt()
                        }
                    }
                }
            }

            // FE/FF: INC, DEC, CALL r/m16, JMP r/m16, PUSH r/m16
            0xFE, 0xFF -> {
                val isW = op == 0xFF
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val ea = decodeModRm(modrm, segOverride)
                when (ext) {
                    0 -> {
                        val savedCf = regs.cf
                        val res = aluAdd(readEa(ea, isW), 1, 0, isW)
                        regs.cf = savedCf
                        writeEa(ea, isW, res)
                    }
                    1 -> {
                        val savedCf = regs.cf
                        val res = aluSub(readEa(ea, isW), 1, 0, isW)
                        regs.cf = savedCf
                        writeEa(ea, isW, res)
                    }
                    2 -> { // CALL r/m16
                        val target = readEa(ea, true)
                        push16(regs.ip)
                        regs.ip = target
                    }
                    4 -> { // JMP r/m16
                        regs.ip = readEa(ea, true)
                    }
                    6 -> { // PUSH r/m16
                        push16(readEa(ea, true))
                    }
                }
            }

            else -> {
                throw IllegalStateException("Unsupported opcode 0x${Disassembler8086.formatHex8(op)} at ${Disassembler8086.formatHex16(regs.cs)}:${Disassembler8086.formatHex16((regs.ip - 1) and 0xFFFF)}")
            }
        }
    }

    // --- BCD Adjust Instructions ---

    private fun execDaa() {
        val oldAl = regs.al
        val oldCf = regs.cf
        regs.cf = false
        if ((regs.al and 0x0F) > 9 || regs.af) {
            val tmp = regs.al + 6
            regs.al = tmp
            regs.cf = oldCf || (tmp > 0xFF)
            regs.af = true
        } else {
            regs.af = false
        }
        if (oldAl > 0x99 || oldCf) {
            regs.al = regs.al + 0x60
            regs.cf = true
        }
        regs.updateSZP(regs.al, false)
    }

    private fun execDas() {
        val oldAl = regs.al
        val oldCf = regs.cf
        regs.cf = false
        if ((regs.al and 0x0F) > 9 || regs.af) {
            val tmp = regs.al - 6
            regs.al = tmp
            regs.cf = oldCf || (tmp < 0)
            regs.af = true
        } else {
            regs.af = false
        }
        if (oldAl > 0x99 || oldCf) {
            regs.al = regs.al - 0x60
            regs.cf = true
        }
        regs.updateSZP(regs.al, false)
    }

    private fun execAaa() {
        if ((regs.al and 0x0F) > 9 || regs.af) {
            regs.al = regs.al + 6
            regs.ah = regs.ah + 1
            regs.af = true
            regs.cf = true
        } else {
            regs.af = false
            regs.cf = false
        }
        regs.al = regs.al and 0x0F
    }

    private fun execAas() {
        if ((regs.al and 0x0F) > 9 || regs.af) {
            regs.al = regs.al - 6
            regs.ah = regs.ah - 1
            regs.af = true
            regs.cf = true
        } else {
            regs.af = false
            regs.cf = false
        }
        regs.al = regs.al and 0x0F
    }

    // --- String Operations ---

    private fun execStringOp(op: Int, repMode: Int, segOverride: RegKind?) {
        val isWord = (op and 1) != 0
        val step = if (isWord) 2 else 1
        val delta = if (regs.df) -step else step
        val srcSeg = resolveSegment(segOverride, false)
        val isCmpOrScas = op == 0xA6 || op == 0xA7 || op == 0xAE || op == 0xAF

        fun doOnce() {
            when (op) {
                0xA4 -> { // MOVSB
                    memory.writeByte(regs.es, regs.di, memory.readByte(srcSeg, regs.si))
                    regs.si = (regs.si + delta) and 0xFFFF
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xA5 -> { // MOVSW
                    memory.writeWord(regs.es, regs.di, memory.readWord(srcSeg, regs.si))
                    regs.si = (regs.si + delta) and 0xFFFF
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xA6 -> { // CMPSB
                    aluSub(memory.readByte(srcSeg, regs.si), memory.readByte(regs.es, regs.di), 0, false)
                    regs.si = (regs.si + delta) and 0xFFFF
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xA7 -> { // CMPSW
                    aluSub(memory.readWord(srcSeg, regs.si), memory.readWord(regs.es, regs.di), 0, true)
                    regs.si = (regs.si + delta) and 0xFFFF
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xAA -> { // STOSB
                    memory.writeByte(regs.es, regs.di, regs.al)
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xAB -> { // STOSW
                    memory.writeWord(regs.es, regs.di, regs.ax)
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xAC -> { // LODSB
                    regs.al = memory.readByte(srcSeg, regs.si)
                    regs.si = (regs.si + delta) and 0xFFFF
                }
                0xAD -> { // LODSW
                    regs.ax = memory.readWord(srcSeg, regs.si)
                    regs.si = (regs.si + delta) and 0xFFFF
                }
                0xAE -> { // SCASB
                    aluSub(regs.al, memory.readByte(regs.es, regs.di), 0, false)
                    regs.di = (regs.di + delta) and 0xFFFF
                }
                0xAF -> { // SCASW
                    aluSub(regs.ax, memory.readWord(regs.es, regs.di), 0, true)
                    regs.di = (regs.di + delta) and 0xFFFF
                }
            }
        }

        if (repMode == 0) {
            doOnce()
        } else {
            var guard = 0
            while (regs.cx != 0 && guard < 65536) {
                doOnce()
                regs.cx = (regs.cx - 1) and 0xFFFF
                guard++
                if (isCmpOrScas) {
                    if (repMode == 1 && !regs.zf) break // REPE / REPZ stops when ZF=0
                    if (repMode == 2 && regs.zf) break  // REPNE / REPNZ stops when ZF=1
                }
            }
        }
    }

    // --- DOS & BIOS Interrupt Services ---

    private fun handleInterrupt(vector: Int) {
        when (vector and 0xFF) {
            0x20 -> {
                // DOS Program Terminate (.COM exit / top-level RET via CS:0000)
                halted = true
                terminationMessage = "Program returned control to OS"
            }
            0x21 -> handleDosInt21(regs.ah)
            0x10 -> handleBiosVideoInt10()
            0x15 -> {
                if (regs.ah == 0x86) {
                    // BIOS Wait (CX:DX microseconds)
                    lastRequestedDelayMicros =
                        ((regs.cx.toLong() and 0xFFFFL) shl 16) or (regs.dx.toLong() and 0xFFFFL)
                    regs.cf = false
                    regs.ah = 0x00
                }
            }
            0x16 -> {
                when (regs.ah) {
                    0x00 -> {
                        // Blocking read key (uses type-ahead queue first if available)
                        val queued = console.pollQueuedKey()
                        if (queued != null) {
                            regs.al = queued.ascii
                            regs.ah = queued.scanCode
                        } else {
                            console.inputRequest = ConsoleInputRequest.BiosWaitKey
                        }
                    }
                    0x01 -> {
                        // Non-blocking peek key status: ZF=1 if empty, ZF=0 + AX=key if ready
                        val peeked = console.peekQueuedKey()
                        if (peeked != null) {
                            regs.al = peeked.ascii
                            regs.ah = peeked.scanCode
                            regs.zf = false
                        } else {
                            regs.zf = true
                        }
                    }
                }
            }
            0x1A -> {
                if (regs.ah == 0x00) {
                    // BIOS Get System Clock Counter (~18.2065 ticks/sec since midnight)
                    val cal = Calendar.getInstance()
                    val millisSinceMidnight =
                        cal.get(Calendar.HOUR_OF_DAY) * 3_600_000L +
                            cal.get(Calendar.MINUTE) * 60_000L +
                            cal.get(Calendar.SECOND) * 1_000L +
                            cal.get(Calendar.MILLISECOND)
                    val ticks = (millisSinceMidnight * 18.2064819336 / 1000.0).toLong()
                    regs.cx = ((ticks ushr 16) and 0xFFFFL).toInt()
                    regs.dx = (ticks and 0xFFFFL).toInt()
                    regs.al = 0x00
                }
            }
        }
    }

    private fun handleDosInt21(func: Int) {
        when (func and 0xFF) {
            0x01 -> {
                // Read char with echo
                val queued = console.pollQueuedKey()
                if (queued != null) {
                    regs.al = queued.ascii
                    if (queued.ascii == 0x0D) {
                        console.writeChar('\r')
                        console.writeChar('\n')
                    } else {
                        console.writeChar(queued.ascii.toChar())
                    }
                } else {
                    console.inputRequest = ConsoleInputRequest.DosReadCharEcho
                }
            }
            0x02 -> {
                // Write char in DL
                console.writeChar((regs.dl and 0xFF).toChar())
                regs.al = regs.dl
            }
            0x06 -> {
                // Direct Console I/O: DL=FFh -> non-blocking read (ZF=1 if none), else output DL
                if (regs.dl == 0xFF) {
                    val queued = console.pollQueuedKey()
                    if (queued != null) {
                        regs.al = queued.ascii
                        regs.zf = false
                    } else {
                        regs.al = 0x00
                        regs.zf = true
                    }
                } else {
                    console.writeChar((regs.dl and 0xFF).toChar())
                    regs.al = regs.dl
                }
            }
            0x07, 0x08 -> {
                // Read char without echo
                val queued = console.pollQueuedKey()
                if (queued != null) {
                    regs.al = queued.ascii
                } else {
                    console.inputRequest = ConsoleInputRequest.DosReadCharNoEcho
                }
            }
            0x09 -> {
                // Print $-terminated string at DS:DX
                val str = memory.readDollarTerminatedString(regs.ds, regs.dx)
                console.writeString(str)
                regs.al = '$'.code
            }
            0x0A -> {
                // Buffered string input at DS:DX
                val maxChars = memory.readByte(regs.ds, regs.dx).coerceIn(1, 255)
                console.inputRequest = ConsoleInputRequest.DosBufferedInput(
                    bufferSeg = regs.ds,
                    bufferOff = regs.dx,
                    maxChars = maxChars
                )
            }
            0x0B -> {
                // Check standard input status: AL=FFh if char available, 00h otherwise
                regs.al = if (console.hasQueuedKey()) 0xFF else 0x00
            }
            0x0C -> {
                // Flush keyboard buffer and optionally invoke input function in AL
                console.flushKeys()
                val sub = regs.al and 0xFF
                if (sub == 0x01 || sub == 0x06 || sub == 0x07 || sub == 0x08 || sub == 0x0A) {
                    handleDosInt21(sub)
                }
            }
            0x2A -> {
                // Get System Date: CX=year, DH=month(1..12), DL=day(1..31), AL=day of week(0=Sun..6=Sat)
                val cal = Calendar.getInstance()
                regs.cx = cal.get(Calendar.YEAR)
                regs.dh = cal.get(Calendar.MONTH) + 1
                regs.dl = cal.get(Calendar.DAY_OF_MONTH)
                regs.al = cal.get(Calendar.DAY_OF_WEEK) - 1
            }
            0x2C -> {
                // Get System Time: CH=hour(0..23), CL=min(0..59), DH=sec(0..59), DL=1/100 sec(0..99)
                val cal = Calendar.getInstance()
                regs.ch = cal.get(Calendar.HOUR_OF_DAY)
                regs.cl = cal.get(Calendar.MINUTE)
                regs.dh = cal.get(Calendar.SECOND)
                regs.dl = cal.get(Calendar.MILLISECOND) / 10
            }
            0x4C -> {
                // Terminate program with return code AL
                halted = true
                terminationMessage = "Program returned control to OS (exit code ${Disassembler8086.formatHex8(regs.al)}h)"
            }
        }
    }

    private fun handleBiosVideoInt10() {
        when (regs.ah) {
            0x00 -> {
                // Set Video Mode -> clear screen to classic attribute 07h and home cursor
                console.clear(DosConsole.DEFAULT_ATTR)
            }
            0x01 -> {
                // Set Cursor Shape & Visibility (CH bit 5 hides cursor: CURSOROFF / CURSORON)
                console.setCursorShape(regs.ch, regs.cl)
            }
            0x02 -> {
                // Set Cursor Position (DH=row, DL=col)
                console.setCursor(regs.dh, regs.dl)
            }
            0x03 -> {
                // Get Cursor Position & Shape
                regs.dh = console.cursorRow
                regs.dl = console.cursorCol
                regs.ch = console.cursorStartScanLine
                regs.cl = console.cursorEndScanLine
            }
            0x06 -> {
                // Scroll Up / Clear Window (AL=lines, 0=clear; BH=attr; CH/CL=top-left; DH/DL=bottom-right)
                val lines = regs.al
                val attr = if (regs.bh == 0) DosConsole.DEFAULT_ATTR else regs.bh
                val bottom = if (regs.dh == 0 && regs.dl == 0) DosConsole.ROWS - 1 else regs.dh
                val right = if (regs.dh == 0 && regs.dl == 0) DosConsole.COLS - 1 else regs.dl
                console.scrollUp(lines, regs.ch, regs.cl, bottom, right, fillAttr = attr)
            }
            0x07 -> {
                // Scroll Down / Clear Window (AL=lines, 0=clear; BH=attr; CH/CL=top-left; DH/DL=bottom-right)
                val lines = regs.al
                val attr = if (regs.bh == 0) DosConsole.DEFAULT_ATTR else regs.bh
                val bottom = if (regs.dh == 0 && regs.dl == 0) DosConsole.ROWS - 1 else regs.dh
                val right = if (regs.dh == 0 && regs.dl == 0) DosConsole.COLS - 1 else regs.dl
                console.scrollDown(lines, regs.ch, regs.cl, bottom, right, fillAttr = attr)
            }
            0x08 -> {
                // Read Character & Attribute at Cursor -> AL=char, AH=attr
                regs.al = console.readCellChar(console.cursorRow, console.cursorCol)
                regs.ah = console.readCellAttr(console.cursorRow, console.cursorCol)
            }
            0x09 -> {
                // Write Character AL and Attribute BL at Cursor, CX times (cursor unchanged)
                console.writeCharRepeated(regs.al, regs.cx, attr = regs.bl)
            }
            0x0A -> {
                // Write Character AL at Cursor, CX times preserving attribute (cursor unchanged)
                console.writeCharRepeated(regs.al, regs.cx, attr = null)
            }
            0x0E -> {
                // Teletype Output (AL=char)
                console.writeChar((regs.al and 0xFF).toChar())
            }
            0x13 -> {
                // Write String at ES:BP, CX=length, DH=row, DL=col, BL=attr, AL=write mode bits 0..1
                val savedRow = console.cursorRow
                val savedCol = console.cursorCol
                val mode = regs.al
                val updateCursor = (mode and 0x01) != 0
                val charAttrPairs = (mode and 0x02) != 0
                val count = regs.cx
                var off = regs.bp

                console.setCursor(regs.dh, regs.dl)
                for (i in 0 until count) {
                    val chByte = memory.readByte(regs.es, off)
                    off = (off + 1) and 0xFFFF
                    val attrByte = if (charAttrPairs) {
                        val a = memory.readByte(regs.es, off)
                        off = (off + 1) and 0xFFFF
                        a
                    } else {
                        regs.bl
                    }
                    console.writeChar(chByte.toChar(), attr = attrByte)
                }
                if (!updateCursor) {
                    console.setCursor(savedRow, savedCol)
                }
            }
        }
    }
}
