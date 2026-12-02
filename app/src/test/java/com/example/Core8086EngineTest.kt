package com.example

import com.example.core8086.Assembler8086
import com.example.core8086.AssemblyResult
import com.example.core8086.BuiltInExamples
import com.example.core8086.CpuExecutor8086
import com.example.core8086.ExecutionStatus
import com.example.core8086.Memory1MB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.example.core8086.CodeTemplateOption
import com.example.core8086.CodeTemplates
import com.example.core8086.CpuStateSnapshot
import com.example.core8086.LexicalFlagAnalyser
import org.junit.Assert.assertNotNull

class Core8086EngineTest {

    private val assembler = Assembler8086()

    private fun runToHalt(code: String, maxSteps: Int = 20_000): CpuExecutor8086 {
        val res = assembler.assemble(code)
        assertTrue("Expected clean assembly, got: $res", res is AssemblyResult.Success)
        val cpu = CpuExecutor8086()
        cpu.loadProgram((res as AssemblyResult.Success).program)
        var steps = 0
        while (!cpu.halted && cpu.errorMessage == null && !cpu.isWaitingForInput && steps < maxSteps) {
            cpu.step()
            steps++
        }
        assertEquals("Unexpected CPU error: ${cpu.errorMessage}", null, cpu.errorMessage)
        return cpu
    }

    @Test
    fun memory20BitWrapAndLittleEndian() {
        val mem = Memory1MB()
        assertEquals(0x0000F, Memory1MB.physicalAddress(0xFFFF, 0x001F))
        mem.writeWord(0x0100, 0x0200, 0x1234)
        assertEquals(0x34, mem.readByte(0x0100, 0x0200))
        assertEquals(0x12, mem.readByte(0x0100, 0x0201))
        assertEquals(0x1234, mem.readWord(0x0100, 0x0200))
    }

    @Test
    fun helloWorldExamplePrintsExpectedOutput() {
        val example = BuiltInExamples.all.first { it.id == "hello_world" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        val out = cpu.console.getOutputTrimmed()
        assertTrue("Output was: $out", out.contains("Hello, World! Welcome to emu8086!"))
        assertTrue("Output was: $out", out.contains("16-bit Intel 8086 Microprocessor Emulator."))
    }

    @Test
    fun arithmeticAndFlagsDemoComputesExactResults() {
        val example = BuiltInExamples.all.first { it.id == "arithmetic_flags" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        assertEquals(0x000C, cpu.regs.ax)
        assertEquals(0xFFFB, cpu.regs.bx)
        assertTrue(cpu.regs.zf)
        assertFalse(cpu.regs.cf)
    }

    @Test
    fun loopArraySumExeModelComputes105() {
        val example = BuiltInExamples.all.first { it.id == "loop_array_sum" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        assertEquals(105, cpu.regs.bx)
        val totalVar = cpu.loadedProgram!!.variables.first { it.name.equals("total", ignoreCase = true) }
        assertEquals(105, cpu.memory.readWord(totalVar.segment, totalVar.offset))
        assertTrue(cpu.console.getOutputTrimmed().contains("Array Sum Computed!"))
    }

    @Test
    fun bubbleSortSortsArrayInMemory() {
        val example = BuiltInExamples.all.first { it.id == "bubble_sort" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        val arrVar = cpu.loadedProgram!!.variables.first { it.name.equals("arr", ignoreCase = true) }
        val sorted = (0 until 8).map { i -> cpu.memory.readByte(arrVar.segment, arrVar.offset + i) }
        assertEquals(listOf(5, 11, 17, 28, 42, 50, 64, 93), sorted)
    }

    @Test
    fun stackDemoSubroutineAndPushPopWork() {
        val example = BuiltInExamples.all.first { it.id == "stack_demo" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        assertEquals(0x6666, cpu.regs.ax)
        assertEquals(0x3333, cpu.regs.dx)
        assertEquals(0x2222, cpu.regs.bx)
        assertEquals(0x1111, cpu.regs.cx)
    }

    @Test
    fun stringReverseReversesStringAccurately() {
        val example = BuiltInExamples.all.first { it.id == "string_reverse" }
        val cpu = runToHalt(example.code)
        assertTrue(cpu.halted)
        val out = cpu.console.getOutputTrimmed()
        assertTrue("Output was:\n$out", out.contains("Original: INTEL 8086 ASSEMBLY"))
        assertTrue("Output was:\n$out", out.contains("Reversed: YLBMESSA 6808 LETNI"))
    }

    @Test
    fun interactiveDosBufferedInputWorks() {
        val example = BuiltInExamples.all.first { it.id == "dos_input" }
        val cpu = runToHalt(example.code)
        assertEquals(ExecutionStatus.WAITING_INPUT, cpu.status)
        cpu.submitConsoleText("Ada", sendEnter = true)
        assertFalse(cpu.isWaitingForInput)
        var guard = 0
        while (!cpu.halted && guard < 1000) {
            cpu.step()
            guard++
        }
        assertTrue(cpu.halted)
        val out = cpu.console.getOutputTrimmed()
        assertTrue("Output was:\n$out", out.contains("Hello, Ada!"))
    }

    @Test
    fun stepBackRestoresRegistersMemoryAndConsole() {
        val code = """
            ORG 100h
            JMP start
            val1 DW 0000h
            start:
                MOV AX, 1234h
                MOV val1, AX
                MOV DL, 'X'
                MOV AH, 02h
                INT 21h
                ADD AX, 0006h
                HLT
            END
        """.trimIndent()
        val res = assembler.assemble(code) as AssemblyResult.Success
        val cpu = CpuExecutor8086()
        cpu.loadProgram(res.program)
        val initialSnap = cpu.regs.snapshot()
        val valDesc = res.program.variables.first()

        var stepCount = 0
        while (!cpu.halted && stepCount < 50) {
            cpu.step()
            stepCount++
        }
        assertEquals(0x025E, cpu.regs.ax) // INT 21h AH=02h sets AL=DL ('X'=58h), +6 -> 025Eh
        assertEquals(0x1234, cpu.memory.readWord(valDesc.segment, valDesc.offset))
        assertEquals("X", cpu.console.getOutputTrimmed())

        // Step all the way back to initial state
        while (cpu.canStepBack) {
            assertTrue(cpu.stepBack())
        }
        assertEquals(initialSnap, cpu.regs.snapshot())
        assertEquals(0x0000, cpu.memory.readWord(valDesc.segment, valDesc.offset))
        assertEquals("", cpu.console.getOutputTrimmed())
        assertFalse(cpu.halted)
    }

    @Test
    fun repMovsbAndMacroExpansionWork() {
        val code = """
            ORG 100h
            COPY_BYTES MACRO cnt
                MOV CX, cnt
                CLD
                REP MOVSB
            ENDM
            JMP start
            s1 DB 'ABCDE'
            s2 DB 5 DUP(0)
            start:
                LEA SI, s1
                LEA DI, s2
                COPY_BYTES 5
                HLT
            END
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)
        val s2 = cpu.loadedProgram!!.variables.first { it.name.equals("s2", ignoreCase = true) }
        val copied = (0 until 5).map { cpu.memory.readByte(s2.segment, s2.offset + it).toChar() }.joinToString("")
        assertEquals("ABCDE", copied)
    }

    // --- Comprehensive 8086 Accuracy Audit Tests ---

    @Test
    fun incDecPreserveCfAndUpdateOtherFlags() {
        val code = """
            ORG 100h
            STC
            MOV AL, 7Fh
            INC AL          ; 80h -> OF=1, SF=1, AF=1, ZF=0, PF=0, CF STILL 1
            HLT
        """.trimIndent()
        val cpu1 = runToHalt(code)
        assertEquals(0x80, cpu1.regs.al)
        assertTrue("CF must be preserved as 1 by INC", cpu1.regs.cf)
        assertTrue("OF must be 1 for 7Fh+1", cpu1.regs.of)
        assertTrue("SF must be 1 for 80h", cpu1.regs.sf)
        assertTrue("AF must be 1 for 7Fh+1", cpu1.regs.af)
        assertFalse("ZF must be 0", cpu1.regs.zf)
        assertFalse("PF must be 0 for 80h (1 bit set)", cpu1.regs.pf)

        val code2 = """
            ORG 100h
            CLC
            MOV AX, 0000h
            DEC AX          ; FFFFh -> CF STILL 0, SF=1, AF=1, OF=0, PF=1
            HLT
        """.trimIndent()
        val cpu2 = runToHalt(code2)
        assertEquals(0xFFFF, cpu2.regs.ax)
        assertFalse("CF must remain 0 after DEC", cpu2.regs.cf)
        assertTrue(cpu2.regs.sf)
        assertTrue(cpu2.regs.af)
        assertFalse(cpu2.regs.of)
        assertTrue("PF of low byte FFh (8 ones) must be even (1)", cpu2.regs.pf)
    }

    @Test
    fun parityFlagComputedStrictlyOnLowByteFor16BitOps() {
        // 0103h has 3 total set bits, but low byte 03h has 2 set bits -> PF MUST be 1 (even)
        val cpuEven = runToHalt("""
            ORG 100h
            MOV AX, 0100h
            ADD AX, 0003h
            HLT
        """.trimIndent())
        assertEquals(0x0103, cpuEven.regs.ax)
        assertTrue("PF must only inspect low 8 bits (03h = 2 ones = even)", cpuEven.regs.pf)

        // 0101h has 2 total set bits, but low byte 01h has 1 set bit -> PF MUST be 0 (odd)
        val cpuOdd = runToHalt("""
            ORG 100h
            MOV AX, 0100h
            ADD AX, 0001h
            HLT
        """.trimIndent())
        assertEquals(0x0101, cpuOdd.regs.ax)
        assertFalse("PF must only inspect low 8 bits (01h = 1 one = odd)", cpuOdd.regs.pf)
    }

    @Test
    fun auxiliaryCarryAndNegOverflowAccuracy() {
        // 0Fh + 01h -> 10h => AF=1
        val cpuAfAdd = runToHalt("""
            ORG 100h
            MOV AL, 0Fh
            ADD AL, 01h
            HLT
        """.trimIndent())
        assertTrue(cpuAfAdd.regs.af)

        // 10h - 01h -> 0Fh => AF=1
        val cpuAfSub = runToHalt("""
            ORG 100h
            MOV AL, 10h
            SUB AL, 01h
            HLT
        """.trimIndent())
        assertTrue(cpuAfSub.regs.af)

        // NEG 80h -> 80h, OF=1, CF=1
        val cpuNeg80 = runToHalt("""
            ORG 100h
            MOV AL, 80h
            NEG AL
            HLT
        """.trimIndent())
        assertEquals(0x80, cpuNeg80.regs.al)
        assertTrue(cpuNeg80.regs.of)
        assertTrue(cpuNeg80.regs.cf)

        // NEG 0 -> 0, CF=0, OF=0, ZF=1
        val cpuNeg0 = runToHalt("""
            ORG 100h
            MOV AX, 0000h
            NEG AX
            HLT
        """.trimIndent())
        assertEquals(0, cpuNeg0.regs.ax)
        assertFalse(cpuNeg0.regs.cf)
        assertFalse(cpuNeg0.regs.of)
        assertTrue(cpuNeg0.regs.zf)
    }

    @Test
    fun bitwiseLogicAndFlagPreservingInstructions() {
        val cpu = runToHalt("""
            ORG 100h
            STC
            MOV AL, 0FFh
            AND AL, 0Fh     ; Clears CF=0, OF=0, PF=1 (4 ones)
            NOT AL          ; Preserves all flags! AL = F0h
            MOV BX, AX      ; Preserves all flags!
            XCHG AX, BX     ; Preserves all flags!
            PUSH AX         ; Preserves all flags!
            POP CX          ; Preserves all flags!
            HLT
        """.trimIndent())
        assertEquals(0xF0, cpu.regs.al)
        assertFalse(cpu.regs.cf)
        assertFalse(cpu.regs.of)
        assertTrue(cpu.regs.pf)
        assertFalse(cpu.regs.zf)
    }

    @Test
    fun shiftAndRotate8086UnmaskedCountAndOverflowFlags() {
        // Real 8086 does NOT mask CL by 0x1F: SHL AX, CL with CL=32 must shift all bits out to 0!
        val cpuShl32 = runToHalt("""
            ORG 100h
            MOV AX, 1234h
            MOV CL, 32
            SHL AX, CL
            HLT
        """.trimIndent())
        assertEquals(0x0000, cpuShl32.regs.ax)
        assertTrue(cpuShl32.regs.zf)
        assertFalse(cpuShl32.regs.cf)

        // SHL AL, 1 on 40h -> 80h: CF=0, MSB=1 => OF = MSB xor CF = 1
        val cpuShl1 = runToHalt("""
            ORG 100h
            MOV AL, 40h
            SHL AL, 1
            HLT
        """.trimIndent())
        assertEquals(0x80, cpuShl1.regs.al)
        assertFalse(cpuShl1.regs.cf)
        assertTrue(cpuShl1.regs.of)

        // SAR AL, 1 on 81h (-127) -> C0h (-64): CF=1, OF=0
        val cpuSar1 = runToHalt("""
            ORG 100h
            MOV AL, 81h
            SAR AL, 1
            HLT
        """.trimIndent())
        assertEquals(0xC0, cpuSar1.regs.al)
        assertTrue(cpuSar1.regs.cf)
        assertFalse(cpuSar1.regs.of)
    }

    @Test
    fun mulImulDivIdivCbwCwdAndFaultRecovery() {
        // MUL, IMUL, CBW, CWD, DIV, IDIV
        val cpu = runToHalt("""
            ORG 100h
            MOV AL, -5
            CBW             ; AX = FFFBh (-5)
            CWD             ; DX = FFFFh
            MOV BX, 2
            IDIV BX         ; -5 / 2 => AX = -2 (FFFEh), DX = -1 (FFFFh)
            MOV SI, AX
            MOV DI, DX
            MOV AL, 200
            MOV BL, 2
            MUL BL          ; AX = 400 (0190h), AH != 0 => CF=1, OF=1
            HLT
        """.trimIndent())
        assertEquals(0xFFFE, cpu.regs.si)
        assertEquals(0xFFFF, cpu.regs.di)
        assertEquals(400, cpu.regs.ax)
        assertTrue(cpu.regs.cf)
        assertTrue(cpu.regs.of)

        // DIV by zero must halt cleanly with errorMessage and allow Step Back recovery
        val divZeroRes = assembler.assemble("""
            ORG 100h
            MOV AX, 100
            MOV BL, 0
            DIV BL
            HLT
        """.trimIndent()) as AssemblyResult.Success
        val faultCpu = CpuExecutor8086()
        faultCpu.loadProgram(divZeroRes.program)
        var guard = 0
        while (!faultCpu.halted && guard < 20) {
            faultCpu.step()
            guard++
        }
        assertTrue(faultCpu.halted)
        assertEquals(ExecutionStatus.ERROR, faultCpu.status)
        assertNotNull(faultCpu.errorMessage)
        assertTrue(faultCpu.stepBack())
        assertEquals(null, faultCpu.errorMessage)
        assertFalse(faultCpu.halted)
    }

    @Test
    fun signedVsUnsignedCmpJumpsAndLexicalFlagAnalyserExactOutput() {
        // Compare 0xFF (-1 signed, 255 unsigned) vs 0x01 (+1):
        // Unsigned: 255 > 1 => CF=0, ZF=0 -> above & not below
        // Signed: -1 < +1 => SF=1, OF=0 -> SF<>OF -> less & not greater
        val cpu = runToHalt("""
            ORG 100h
            MOV AL, 0FFh
            CMP AL, 01h
            MOV BL, 0
            JA is_above
            JMP check_signed
        is_above:
            OR BL, 1
        check_signed:
            MOV AL, 0FFh
            CMP AL, 01h
            JL is_less
            JMP done
        is_less:
            OR BL, 2
        done:
            MOV AL, 0FFh
            CMP AL, 01h
            HLT
        """.trimIndent())
        assertEquals(3, cpu.regs.bl)

        val text = LexicalFlagAnalyser.formatFullText(cpu.regs.snapshot())
        assertTrue("Analyser output:\n$text", text.contains("=== unsigned ==="))
        assertTrue("Analyser output:\n$text", text.contains("not below        (CF=0)"))
        assertTrue("Analyser output:\n$text", text.contains("    above        (CF=0 and ZF=0)"))
        assertTrue("Analyser output:\n$text", text.contains("=== signed ==="))
        assertTrue("Analyser output:\n$text", text.contains("less             (SF<>OF)"))
        assertTrue("Analyser output:\n$text", text.contains("not greater      (SF<>OF or ZF=1)"))
        assertTrue("Analyser output:\n$text", text.contains("not equal        (ZF=0)"))
        assertTrue("Analyser output:\n$text", text.contains("negative         (SF=1)"))
        assertTrue("Analyser output:\n$text", text.contains("no overflow      (OF=0)"))
        assertTrue("Analyser output:\n$text", text.contains("hw-int enabled   (IF=1)"))
        assertTrue("Analyser output:\n$text", text.contains("forward dir      (DF=0)"))

        // Verify exact formatting when CF=1, ZF=1, SF=0, OF=0, PF=1, AF=1, IF=0, DF=1
        val customSnap = CpuStateSnapshot(flags = 0x0400 or 0x0040 or 0x0010 or 0x0004 or 0x0001)
        val text2 = LexicalFlagAnalyser.formatFullText(customSnap)
        assertTrue(text2.contains("below            (CF=1)"))
        assertTrue(text2.contains("not above        (CF=1 or ZF=1)"))
        assertTrue(text2.contains("not less         (SF=OF)"))
        assertTrue(text2.contains("not greater      (SF<>OF or ZF=1)"))
        assertTrue(text2.contains("equal            (ZF=1)"))
        assertTrue(text2.contains("positive         (SF=0)"))
        assertTrue(text2.contains("parity even      (PF=1)"))
        assertTrue(text2.contains("aux carry        (AF=1)"))
        assertTrue(text2.contains("hw-int disabled  (IF=0)"))
        assertTrue(text2.contains("backward dir     (DF=1)"))
    }

    @Test
    fun signedByteArrayUntypedMemoryOpsAndSegmentOverrides() {
        val code = """
            ORG 100h
            JMP start
            nums DB 100, 1, -50, -5
            start:
                LEA SI, nums
                ADD BYTE PTR [SI], 5     ; 105
                ADD [SI+1], 5            ; 6 (untyped defaults to BYTE)
                ADD [SI+2], 5            ; -45 (D3h)
                MOV BP, SP
                SUB BP, 2
                MOV WORD PTR [BP], 5A5Ah ; Default SS segment for BP!
                MOV AX, SS:[BP]
                HLT
            END
        """.trimIndent()
        val cpu = runToHalt(code)
        val numsVar = cpu.loadedProgram!!.variables.first { it.name.equals("nums", ignoreCase = true) }
        assertEquals(105, cpu.memory.readByte(numsVar.segment, numsVar.offset))
        assertEquals(6, cpu.memory.readByte(numsVar.segment, numsVar.offset + 1))
        assertEquals((-45) and 0xFF, cpu.memory.readByte(numsVar.segment, numsVar.offset + 2))
        assertEquals((-5) and 0xFF, cpu.memory.readByte(numsVar.segment, numsVar.offset + 3))
        assertEquals(0x5A5A, cpu.regs.ax)
    }

    @Test
    fun allFourCodeTemplatesAndFasmExampleAssembleAndRunCleanly() {
        // 1. COM template ends with RET -> must terminate cleanly via PSP INT 20h!
        val (_, comCode) = CodeTemplates.buildTemplate(CodeTemplateOption.COM_TEMPLATE, false)
        val comCpu = runToHalt(comCode)
        assertTrue("COM template ending in RET must halt cleanly", comCpu.halted)

        // 2. EXE multi-segment template (data/stack/code segment) -> prints "press any key...", waits for key, exits via 4Ch
        val (_, exeCode) = CodeTemplates.buildTemplate(CodeTemplateOption.EXE_TEMPLATE, false)
        val exeCpu = runToHalt(exeCode)
        assertEquals(ExecutionStatus.WAITING_INPUT, exeCpu.status)
        assertTrue(exeCpu.console.getOutputTrimmed().contains("press any key..."))
        exeCpu.submitConsoleChar('A')
        var guard = 0
        while (!exeCpu.halted && guard < 100) {
            exeCpu.step()
            guard++
        }
        assertTrue("EXE template must halt cleanly after keypress", exeCpu.halted)

        // 3. BIN template (#make_bin#, #LOAD_SEGMENT=0500h#, #CS=0500h#, #IP=0000h#)
        val (_, binCode) = CodeTemplates.buildTemplate(CodeTemplateOption.BIN_TEMPLATE, false)
        val binRes = assembler.assemble(binCode) as AssemblyResult.Success
        assertEquals(0x0500, binRes.program.initialCs)
        assertEquals(0x0000, binRes.program.initialIp)
        assertEquals(0x0500, binRes.program.initialDs)
        val binCpu = runToHalt(binCode)
        assertTrue(binCpu.halted)

        // 4. BOOT template (#make_boot#, org 7c00h)
        val (_, bootCode) = CodeTemplates.buildTemplate(CodeTemplateOption.BOOT_TEMPLATE, false)
        val bootRes = assembler.assemble(bootCode) as AssemblyResult.Success
        assertEquals(0x0000, bootRes.program.initialCs)
        assertEquals(0x7C00, bootRes.program.initialIp)
        val bootCpu = runToHalt(bootCode)
        assertTrue(bootCpu.halted)

        // 5. FASM compatibility example (#fasm#, use16, colon DB/DW, byte [si], bare symbol offset, ret)
        val fasmEx = BuiltInExamples.all.first { it.id == "fasm_compatibility" }
        val fasmCpu = runToHalt(fasmEx.code)
        assertTrue(fasmCpu.halted)
        val sumVar = fasmCpu.loadedProgram!!.variables.first { it.name.equals("sum", ignoreCase = true) }
        assertEquals(35, fasmCpu.memory.readWord(sumVar.segment, sumVar.offset))
        assertTrue(fasmCpu.console.getOutputTrimmed().contains("FASM / Intel syntax works cleanly!"))
    }

    // --- 100% Desktop emu8086 Compatibility Verification Suite ---

    @Test
    fun compat1_colonLabeledDataParenthesesBracketsByteInferenceAndCom0700State() {
        val code = """
            name "array_add_demo"
            ORG 100h
            JMP MAIN
            START: DB 100, 1, -50, 8, -20, 45, 72, -100, 120, 10
            COUNT = 10
            MAIN:
                MOV SI, START       ; Colon-labeled data loads OFFSET address into SI!
                MOV CX, COUNT
            L1:
                ADD (SI), 5         ; Parentheses as memory brackets + untyped BYTE inference!
                INC SI
                LOOP L1
                RET                 ; Cleanly exits via PSP INT 20h at 0700:0000
        """.trimIndent()
        val res = assembler.assemble(code)
        assertTrue("Expected clean assembly, got: $res", res is AssemblyResult.Success)
        val prog = (res as AssemblyResult.Success).program

        // Verify authentic desktop emu8086 .COM initial state: 0700:0100, SP=FFFEh
        assertEquals(0x0700, prog.initialCs)
        assertEquals(0x0700, prog.initialDs)
        assertEquals(0x0700, prog.initialEs)
        assertEquals(0x0700, prog.initialSs)
        assertEquals(0x0100, prog.initialIp)
        assertEquals(0xFFFE, prog.initialSp)

        val cpu = runToHalt(code)
        assertTrue("Top-level RET must halt via CS:0000 INT 20h", cpu.halted)
        assertEquals("Program returned control to OS", cpu.terminationMessage)

        val startOff = prog.symbols["START"]!!
        val expected = listOf(105, 6, -45, 13, -15, 50, 77, -95, 125, 15).map { it and 0xFF }
        val actual = (0 until 10).map { i -> cpu.memory.readByte(0x0700, startOff + i) }
        assertEquals(expected, actual)
    }

    @Test
    fun compat2_emu8086IncMacrosAndProceduresWorkIdentically() {
        val code = """
            include 'emu8086.inc'
            ORG 100h
            PRINTN 'Testing emu8086.inc'
            MOV AX, -42
            CALL PRINT_NUM
            PUTC ' '
            MOV AX, 12345
            CALL PRINT_NUM_UNS
            PUTC 13
            PUTC 10
            LEA SI, my_str
            CALL PRINT_STRING
            CALL PTHIS
            DB ' [PTHIS OK]', 0
            GOTOXY 0, 5
            PRINT 'AT_ROW_5'
            CURSOROFF
            RET
            my_str DB 'STR_OK', 0
            DEFINE_PRINT_NUM
            DEFINE_PRINT_NUM_UNS
            DEFINE_PRINT_STRING
            DEFINE_PTHIS
            END
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)
        val out = cpu.console.getOutputTrimmed()
        assertTrue("Output was:\n$out", out.contains("Testing emu8086.inc"))
        assertTrue("Output was:\n$out", out.contains("-42 12345"))
        assertTrue("Output was:\n$out", out.contains("STR_OK [PTHIS OK]"))
        assertTrue("Output was:\n$out", out.contains("AT_ROW_5"))
        assertFalse("CURSOROFF should hide cursor", cpu.console.cursorVisible)
    }

    @Test
    fun compat2b_emu8086IncScanNumAndGetStringInteractiveWork() {
        val code = """
            include "emu8086.inc"
            ORG 100h
            CALL SCAN_NUM
            MOV BX, CX
            LEA DI, buf
            MOV DX, 10
            CALL GET_STRING
            RET
            buf DB 10 DUP(0)
            DEFINE_SCAN_NUM
            DEFINE_GET_STRING
            END
        """.trimIndent()
        val res = assembler.assemble(code) as AssemblyResult.Success
        val cpu = CpuExecutor8086()
        cpu.loadProgram(res.program)
        // Queue "-256\r" for SCAN_NUM and "emu\r" for GET_STRING
        for (ch in "-256\remu\r") {
            cpu.enqueueConsoleKey(ch)
        }
        var steps = 0
        while (!cpu.halted && cpu.errorMessage == null && !cpu.isWaitingForInput && steps < 5000) {
            cpu.step()
            steps++
        }
        assertEquals(null, cpu.errorMessage)
        assertTrue(cpu.halted)
        assertEquals((-256) and 0xFFFF, cpu.regs.bx)
        val bufOff = res.program.symbols["BUF"]!!
        val readStr = buildString {
            var i = 0
            while (i < 10) {
                val b = cpu.memory.readByte(res.program.initialDs, bufOff + i)
                if (b == 0) break
                append(b.toChar())
                i++
            }
        }
        assertEquals("emu", readStr)
    }

    @Test
    fun compat3_directB800hColoredVideoMemorySyncAndStepBack() {
        val code = """
            ORG 100h
            MOV AX, 0B800h
            MOV ES, AX
            MOV b.ES:[0], 'H'
            MOV b.ES:[1], 0Eh      ; Yellow on black
            MOV b.ES:[2], 'i'
            MOV b.ES:[3], 1Fh      ; White on blue
            MOV b.ES:[4], '!'
            MOV b.ES:[5], 2Ah      ; Light green on green
            HLT
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)

        val snap = cpu.console.snapshot()
        assertTrue("Screen must show 'Hi!'", snap.lines[0].startsWith("Hi!"))
        assertEquals(0x0E, snap.attributes[0])
        assertEquals(0x1F, snap.attributes[1])
        assertEquals(0x2A, snap.attributes[2])

        // Verify Step Back cleanly rolls back direct B800h video RAM writes!
        while (cpu.canStepBack) {
            assertTrue(cpu.stepBack())
        }
        val rolledSnap = cpu.console.snapshot()
        assertEquals("", cpu.console.getOutputTrimmed())
        assertEquals(0x07, rolledSnap.attributes[0])
        assertEquals(0x07, rolledSnap.attributes[1])
    }

    @Test
    fun compat4_classicMultiSegmentExeWithAssumeAndNonColonVsOffset() {
        val code = """
            data segment
                var1 db 25
                num1 dw 1234h
                msg  db 'EXE_OK$'
                msglen equ $ - msg
            data ends

            stack segment
                dw 64 dup(0)
            stack ends

            code segment
                assume cs:code, ds:data, ss:stack
            start:
                mov ax, data
                mov ds, ax
                mov al, var1          ; Non-colon variable reads memory content (25)
                mov ah, 0
                mov bp, ax            ; Preserve var1 before AH=4Ch overwrites AX
                mov bx, num1          ; Non-colon word variable reads 1234h
                mov si, offset var1   ; OFFSET loads address
                lea di, num1          ; LEA loads address
                mov cx, msglen        ; $ - msg == 7
                lea dx, msg
                mov ah, 09h
                int 21h
                mov ax, 4c05h
                int 21h
            code ends
            end start
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)
        assertEquals(25, cpu.regs.bp)
        assertEquals(0x1234, cpu.regs.bx)
        assertEquals(7, cpu.regs.cx)
        assertEquals(0, cpu.regs.si) // var1 is first byte in data segment
        assertEquals(1, cpu.regs.di) // num1 follows var1
        assertEquals("EXE_OK", cpu.console.getOutputTrimmed())
        assertTrue(cpu.terminationMessage!!.contains("Program returned control to OS"))
        assertTrue(cpu.terminationMessage!!.contains("05h"))
    }

    @Test
    fun compat5_extendedInstructionsImmediateShiftsBcdXlatPushaPopaLahfSahf() {
        val code = """
            ORG 100h
            JMP start
            table: DB '0123456789ABCDEF'
            start:
                ; Immediate shifts > 1
                MOV AX, 0003h
                SHL AX, 4            ; 0030h
                MOV BX, 0080h
                SHR BX, 3            ; 0010h

                ; AAM & AAD
                MOV AL, 75           ; 75 decimal -> AH=7, AL=5
                AAM
                MOV CX, AX           ; CX = 0705h
                AAD                  ; AL = 7*10 + 5 = 75 (4Bh), AH = 0
                MOV DX, AX           ; DX = 004Bh

                ; AAA (ASCII adjust after addition: '8' + '7' = 15 -> AH=1, AL=5)
                MOV AX, 0038h        ; '8'
                ADD AL, 37h          ; '7' -> 6Fh
                AAA                  ; AH=1, AL=5, CF=1
                MOV SI, AX           ; SI = 0105h

                ; DAA (Packed BCD addition: 28h + 39h = 61h -> DAA -> 67h)
                MOV AL, 28h
                ADD AL, 39h
                DAA
                MOV DI, AX           ; DI low byte = 67h

                ; XLAT lookup (index 10 -> 'A')
                PUSH BX
                MOV BX, table
                MOV AL, 10
                XLAT
                MOV BP, AX           ; BP low byte = 'A' (41h)
                POP BX

                ; PUSHA / POPA & LAHF / SAHF & PUSH imm
                PUSHA
                MOV AX, 9999h
                MOV BX, 8888h
                POPA
                STC
                LAHF                 ; AH bit 0 (CF) = 1
                CLC
                SAHF                 ; Restores CF = 1
                PUSH 0BEEFh
                POP AX
                WAIT
                HLT
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)
        assertEquals(0xBEEF, cpu.regs.ax)
        assertEquals(0x0010, cpu.regs.bx)
        assertEquals(0x0705, cpu.regs.cx)
        assertEquals(0x004B, cpu.regs.dx)
        assertEquals(0x0105, cpu.regs.si)
        assertEquals(0x67, cpu.regs.di and 0xFF)
        assertEquals('A'.code, cpu.regs.bp and 0xFF)
        assertTrue("SAHF must restore CF=1", cpu.regs.cf)
    }

    @Test
    fun compat6_dosInt21h09hAndInt20hPlusFullInterruptAndExpressionSuite() {
        // Test INT 21h AH=09h + INT 20h clean exit + arithmetic expressions + b./w. shorthands
        val code = """
            ORG 100h
            JMP start
            msg DB 'Hello DOS!', '$'
            expr_val DW (10 + 2) * 3        ; 36
            case_diff DB 'a' - 'A'          ; 32
            slot DW 0
            start:
                MOV DX, OFFSET msg
                MOV AH, 09h
                INT 21h
                MOV w.[slot], 4241h
                INC b.[slot]                ; 41h -> 42h => slot = 4242h
                MOV AX, [slot]
                MOV BX, expr_val
                MOV CL, case_diff
                INT 20h
        """.trimIndent()
        val cpu = runToHalt(code)
        assertTrue(cpu.halted)
        assertEquals("Program returned control to OS", cpu.terminationMessage)
        assertEquals("Hello DOS!", cpu.console.getOutputTrimmed())
        assertEquals(0x4242, cpu.regs.ax)
        assertEquals(36, cpu.regs.bx)
        assertEquals(32, cpu.regs.cl)

        // Test INT 21h (06h, 0Bh, 0Ch, 2Ah, 2Ch), INT 10h (03h, 08h, 09h, 13h), INT 16h (01h), INT 15h (86h), INT 1Ah (00h)
        val intCode = """
            ORG 100h
            JMP run_tests
            str13 DB 'HI'
            run_tests:
                ; INT 10h AH=02h / 03h / 09h / 08h
                MOV AH, 02h
                MOV DH, 2
                MOV DL, 5
                INT 10h
                MOV AH, 09h
                MOV AL, 'Z'
                MOV BL, 1Eh
                MOV CX, 3
                INT 10h
                MOV AH, 08h
                INT 10h              ; AL='Z', AH=1Eh
                MOV SI, AX
                MOV AH, 03h
                INT 10h              ; DH=2, DL=5
                MOV DI, DX

                ; INT 10h AH=13h (Write String ES:BP at row 4, col 0, attr 0Ch, update cursor)
                MOV AH, 13h
                MOV AL, 01h
                MOV BL, 0Ch
                MOV CX, 2
                MOV DH, 4
                MOV DL, 0
                LEA BP, str13
                INT 10h

                ; INT 21h AH=2Ah (Date) & AH=2Ch (Time) & INT 1Ah AH=00h (Ticks)
                MOV AH, 2Ah
                INT 21h              ; CX = year >= 2020
                PUSH CX
                MOV AH, 2Ch
                INT 21h              ; CH=hour(0..23), CL=min(0..59)
                MOV BX, CX
                MOV AH, 00h
                INT 1Ah              ; CX:DX ticks, AL=0

                ; INT 16h AH=01h (peek queued key) + INT 21h AH=0Bh + AH=06h (DL=FFh)
                MOV AH, 0Bh
                INT 21h              ; AL=FFh since we queued 'K'
                MOV DL, AL
                MOV AH, 01h
                INT 16h              ; Peeks 'K' without consuming, ZF=0
                MOV CH, AL
                MOV AH, 06h
                MOV DL, 0FFh
                INT 21h              ; Consumes 'K' into AL, ZF=0
                MOV CL, AL

                ; INT 15h AH=86h (500,000 us = 0x0007A120)
                PUSH CX              ; Preserve CH/CL captured key results
                MOV AH, 86h
                MOV CX, 0007h
                MOV DX, 0A120h
                INT 15h
                POP CX               ; Restore CH/CL captured key results
                POP AX               ; Restore saved year from INT 21h AH=2Ah
                HLT
        """.trimIndent()
        val intResRaw = assembler.assemble(intCode)
        assertTrue("Expected clean assembly, got: $intResRaw", intResRaw is AssemblyResult.Success)
        val intRes = intResRaw as AssemblyResult.Success
        val intCpu = CpuExecutor8086()
        intCpu.loadProgram(intRes.program)
        intCpu.enqueueConsoleKey('K')
        var guard = 0
        var capturedDelay = 0L
        while (!intCpu.halted && intCpu.errorMessage == null && guard < 1000) {
            intCpu.step()
            if (intCpu.lastRequestedDelayMicros > 0L) {
                capturedDelay = intCpu.lastRequestedDelayMicros
            }
            guard++
        }
        assertEquals(null, intCpu.errorMessage)
        assertTrue(intCpu.halted)
        assertEquals(0x1E5A, intCpu.regs.si) // AH=1Eh, AL='Z'(5Ah)
        assertEquals(0x0205, intCpu.regs.di) // DH=2, DL=5
        assertTrue("Year should be >= 2020, was ${intCpu.regs.ax}", intCpu.regs.ax >= 2020)
        assertEquals('K'.code, intCpu.regs.ch)
        assertEquals('K'.code, intCpu.regs.cl)
        assertEquals(500_000L, capturedDelay)
        val snap = intCpu.console.snapshot()
        assertEquals("ZZZ", snap.lines[2].substring(5, 8))
        assertEquals(0x1E, snap.attributes[2 * 80 + 5])
        assertEquals("HI", snap.lines[4].substring(0, 2))
        assertEquals(0x0C, snap.attributes[4 * 80])
    }
}

