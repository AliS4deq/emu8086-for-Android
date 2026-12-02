package com.example.core8086

/**
 * Real 16-bit Intel 8086 machine-code encoder.
 * Encodes parsed instruction mnemonics and operands into authentic 8086 opcode + ModR/M + disp + imm bytes.
 */
object X86Encoder {

    data class EncodedResult(
        val bytes: ByteArray = ByteArray(0),
        val error: String? = null
    )

    private fun ByteArrayBuilder(): MutableList<Byte> = mutableListOf()

    private fun MutableList<Byte>.emit(v: Int) {
        add((v and 0xFF).toByte())
    }

    private fun MutableList<Byte>.emit16(v: Int) {
        add((v and 0xFF).toByte())
        add(((v ushr 8) and 0xFF).toByte())
    }

    private fun segmentPrefixByte(seg: RegKind?): Int? = when (seg) {
        RegKind.ES -> 0x26
        RegKind.CS -> 0x2E
        RegKind.SS -> 0x36
        RegKind.DS -> 0x3E
        else -> null
    }

    /**
     * Emits ModR/M and optional displacement for a register or memory operand.
     * Uses fixed 16-bit displacement when symbolName != null or displacement outside signed 8-bit
     * so Pass 1 and Pass 2 sizes always match deterministically.
     */
    private fun emitModRM(
        out: MutableList<Byte>,
        regField: Int,
        rmOperand: Operand
    ): String? {
        val regBits = (regField and 7) shl 3
        return when (rmOperand) {
            is Operand.Reg -> {
                out.emit(0xC0 or regBits or (rmOperand.reg.code and 7))
                null
            }
            is Operand.Mem -> {
                val base = rmOperand.baseReg
                val idx = rmOperand.indexReg
                val disp = rmOperand.displacement
                val forceDisp16 = rmOperand.symbolName != null

                // Direct memory [disp16]
                if (base == null && idx == null) {
                    out.emit(0x00 or regBits or 0x06)
                    out.emit16(disp)
                    return null
                }

                val rmCode = when {
                    base == RegKind.BX && idx == RegKind.SI -> 0
                    base == RegKind.BX && idx == RegKind.DI -> 1
                    base == RegKind.BP && idx == RegKind.SI -> 2
                    base == RegKind.BP && idx == RegKind.DI -> 3
                    base == null && idx == RegKind.SI -> 4
                    base == null && idx == RegKind.DI -> 5
                    base == RegKind.BP && idx == null -> 6
                    base == RegKind.BX && idx == null -> 7
                    else -> return "Invalid 8086 addressing combination: [${base?.regName ?: ""}+${idx?.regName ?: ""}]"
                }

                if (!forceDisp16 && disp == 0 && rmCode != 6) {
                    // mod = 00 (no displacement), note [BP] requires disp8=0
                    out.emit(0x00 or regBits or rmCode)
                } else if (!forceDisp16 && disp in -128..127) {
                    // mod = 01 (disp8)
                    out.emit(0x40 or regBits or rmCode)
                    out.emit(disp)
                } else {
                    // mod = 10 (disp16)
                    out.emit(0x80 or regBits or rmCode)
                    out.emit16(disp)
                }
                null
            }
            else -> "Expected register or memory operand"
        }
    }

    private fun inferSize(op1: Operand?, op2: Operand?): OperandSize {
        if (op1 is Operand.Reg) return if (op1.reg.isWord) OperandSize.WORD else OperandSize.BYTE
        if (op2 is Operand.Reg) return if (op2.reg.isWord) OperandSize.WORD else OperandSize.BYTE
        if (op1 is Operand.Mem && op1.size != OperandSize.UNKNOWN) return op1.size
        if (op2 is Operand.Mem && op2.size != OperandSize.UNKNOWN) return op2.size
        return OperandSize.UNKNOWN
    }

    private fun emitSegPrefixIfNeeded(out: MutableList<Byte>, vararg ops: Operand?) {
        for (op in ops) {
            if (op is Operand.Mem && op.segmentOverride != null) {
                segmentPrefixByte(op.segmentOverride)?.let { out.emit(it) }
                break
            }
        }
    }

    fun encode(
        mnemonicRaw: String,
        operands: List<Operand>,
        currentOffset: Int,
        pass: Int,
        repPrefix: String? = null
    ): EncodedResult {
        val m = mnemonicRaw.uppercase()
        val out = ByteArrayBuilder()

        if (repPrefix != null) {
            when (repPrefix.uppercase()) {
                "REP", "REPE", "REPZ" -> out.emit(0xF3)
                "REPNE", "REPNZ" -> out.emit(0xF2)
                else -> return EncodedResult(error = "Unknown prefix: $repPrefix")
            }
        }

        // Zero-operand instructions
        val zeroOpByte: Int? = when (m) {
            "NOP" -> 0x90
            "WAIT", "FWAIT" -> 0x9B
            "HLT" -> 0xF4
            "CLC" -> 0xF8
            "STC" -> 0xF9
            "CMC" -> 0xF5
            "CLD" -> 0xFC
            "STD" -> 0xFD
            "CLI" -> 0xFA
            "STI" -> 0xFB
            "CBW" -> 0x98
            "CWD" -> 0x99
            "PUSHF" -> 0x9C
            "POPF" -> 0x9D
            "SAHF" -> 0x9E
            "LAHF" -> 0x9F
            "PUSHA" -> 0x60
            "POPA" -> 0x61
            "DAA" -> 0x27
            "DAS" -> 0x2F
            "AAA" -> 0x37
            "AAS" -> 0x3F
            "INTO" -> 0xCE
            "XLAT", "XLATB" -> 0xD7
            "MOVSB" -> 0xA4
            "MOVSW" -> 0xA5
            "CMPSB" -> 0xA6
            "CMPSW" -> 0xA7
            "STOSB" -> 0xAA
            "STOSW" -> 0xAB
            "LODSB" -> 0xAC
            "LODSW" -> 0xAD
            "SCASB" -> 0xAE
            "SCASW" -> 0xAF
            "IRET" -> 0xCF
            else -> null
        }
        if (zeroOpByte != null) {
            if (operands.isNotEmpty()) return EncodedResult(error = "$m takes no operands")
            out.emit(zeroOpByte)
            return EncodedResult(out.toByteArray())
        }

        if (m == "RET" || m == "RETN") {
            return when (operands.size) {
                0 -> { out.emit(0xC3); EncodedResult(out.toByteArray()) }
                1 -> {
                    val imm = operands[0] as? Operand.Imm
                        ?: return EncodedResult(error = "RET operand must be immediate")
                    out.emit(0xC2)
                    out.emit16(imm.value)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Too many operands for RET")
            }
        }

        if (m == "AAM" || m == "AAD") {
            val base = when (operands.size) {
                0 -> 0x0A
                1 -> (operands[0] as? Operand.Imm)?.value
                    ?: return EncodedResult(error = "$m base operand must be immediate")
                else -> return EncodedResult(error = "Too many operands for $m")
            }
            out.emit(if (m == "AAM") 0xD4 else 0xD5)
            out.emit(base)
            return EncodedResult(out.toByteArray())
        }

        if (m == "INT") {
            if (operands.size != 1 || operands[0] !is Operand.Imm) {
                return EncodedResult(error = "INT requires an 8-bit immediate vector (e.g. INT 21h)")
            }
            val vec = (operands[0] as Operand.Imm).value and 0xFF
            if (vec == 3) {
                out.emit(0xCC)
            } else {
                out.emit(0xCD)
                out.emit(vec)
            }
            return EncodedResult(out.toByteArray())
        }

        // Conditional jumps & LOOP / JCXZ (always 2 bytes: opcode + rel8)
        val jccOpcode: Int? = when (m) {
            "JO" -> 0x70
            "JNO" -> 0x71
            "JB", "JC", "JNAE" -> 0x72
            "JAE", "JNB", "JNC" -> 0x73
            "JE", "JZ" -> 0x74
            "JNE", "JNZ" -> 0x75
            "JBE", "JNA" -> 0x76
            "JA", "JNBE" -> 0x77
            "JS" -> 0x78
            "JNS" -> 0x79
            "JP", "JPE" -> 0x7A
            "JNP", "JPO" -> 0x7B
            "JL", "JNGE" -> 0x7C
            "JGE", "JNL" -> 0x7D
            "JLE", "JNG" -> 0x7E
            "JG", "JNLE" -> 0x7F
            "LOOPNE", "LOOPNZ" -> 0xE0
            "LOOPE", "LOOPZ" -> 0xE1
            "LOOP" -> 0xE2
            "JCXZ" -> 0xE3
            else -> null
        }
        if (jccOpcode != null) {
            if (operands.size != 1 || operands[0] !is Operand.Imm) {
                return EncodedResult(error = "$m requires a label target")
            }
            val target = (operands[0] as Operand.Imm).value
            val nextIp = (currentOffset + 2) and 0xFFFF
            val rel = if (pass == 1) 0 else ((target - nextIp).toShort().toInt())
            if (pass == 2 && (rel < -128 || rel > 127)) {
                return EncodedResult(error = "Jump target out of short range (-128..+127 bytes): delta=$rel")
            }
            out.emit(jccOpcode)
            out.emit(rel)
            return EncodedResult(out.toByteArray())
        }

        // JMP & CALL
        if (m == "JMP" || m == "CALL") {
            if (operands.size != 1) return EncodedResult(error = "$m requires 1 operand")
            val op = operands[0]
            return when (op) {
                is Operand.Imm -> {
                    // Always near relative 16-bit (3 bytes) for deterministic Pass 1/Pass 2 size
                    val nextIp = (currentOffset + 3) and 0xFFFF
                    val rel = if (pass == 1) 0 else ((op.value - nextIp) and 0xFFFF)
                    out.emit(if (m == "JMP") 0xE9 else 0xE8)
                    out.emit16(rel)
                    EncodedResult(out.toByteArray())
                }
                is Operand.Reg, is Operand.Mem -> {
                    if (op is Operand.Reg && !op.reg.isWord) {
                        return EncodedResult(error = "$m indirect requires 16-bit operand")
                    }
                    emitSegPrefixIfNeeded(out, op)
                    out.emit(0xFF)
                    val err = emitModRM(out, if (m == "JMP") 4 else 2, op)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
            }
        }

        // PUSH / POP
        if (m == "PUSH" || m == "POP") {
            if (operands.size != 1) return EncodedResult(error = "$m requires 1 operand")
            val op = operands[0]
            return when (op) {
                is Operand.Reg -> {
                    if (op.reg.isSegment) {
                        if (m == "POP" && op.reg == RegKind.CS) {
                            return EncodedResult(error = "Cannot POP CS on 8086")
                        }
                        val base = when (op.reg) {
                            RegKind.ES -> if (m == "PUSH") 0x06 else 0x07
                            RegKind.CS -> 0x0E
                            RegKind.SS -> if (m == "PUSH") 0x16 else 0x17
                            RegKind.DS -> if (m == "PUSH") 0x1E else 0x1F
                            else -> 0x06
                        }
                        out.emit(base)
                        EncodedResult(out.toByteArray())
                    } else {
                        if (!op.reg.isWord) return EncodedResult(error = "$m requires a 16-bit register")
                        out.emit((if (m == "PUSH") 0x50 else 0x58) + op.reg.code)
                        EncodedResult(out.toByteArray())
                    }
                }
                is Operand.Mem -> {
                    emitSegPrefixIfNeeded(out, op)
                    if (m == "PUSH") {
                        out.emit(0xFF)
                        val err = emitModRM(out, 6, op)
                        if (err != null) return EncodedResult(error = err)
                    } else {
                        out.emit(0x8F)
                        val err = emitModRM(out, 0, op)
                        if (err != null) return EncodedResult(error = err)
                    }
                    EncodedResult(out.toByteArray())
                }
                is Operand.Imm -> {
                    if (m == "PUSH") {
                        // 80186-compatible PUSH imm16 (supported by emu8086)
                        out.emit(0x68)
                        out.emit16(op.value)
                        EncodedResult(out.toByteArray())
                    } else {
                        EncodedResult(error = "Cannot POP into an immediate value")
                    }
                }
            }
        }

        // MOV
        if (m == "MOV") {
            if (operands.size != 2) return EncodedResult(error = "MOV requires 2 operands")
            val dst = operands[0]
            val src = operands[1]
            emitSegPrefixIfNeeded(out, dst, src)

            // Segment register moves
            if (dst is Operand.Reg && dst.reg.isSegment) {
                if (dst.reg == RegKind.CS) return EncodedResult(error = "Cannot MOV directly into CS")
                if (src is Operand.Imm) return EncodedResult(error = "Cannot MOV immediate directly into segment register")
                if (src is Operand.Reg && (!src.reg.isWord || src.reg.isSegment)) {
                    return EncodedResult(error = "MOV to segment register requires 16-bit general register or memory")
                }
                out.emit(0x8E)
                val err = emitModRM(out, dst.reg.code, src)
                if (err != null) return EncodedResult(error = err)
                return EncodedResult(out.toByteArray())
            }
            if (src is Operand.Reg && src.reg.isSegment) {
                if (dst is Operand.Reg && (!dst.reg.isWord || dst.reg.isSegment)) {
                    return EncodedResult(error = "MOV from segment register requires 16-bit general register or memory")
                }
                out.emit(0x8C)
                val err = emitModRM(out, src.reg.code, dst)
                if (err != null) return EncodedResult(error = err)
                return EncodedResult(out.toByteArray())
            }

            return when {
                // MOV reg, imm
                dst is Operand.Reg && src is Operand.Imm -> {
                    val base = if (dst.reg.isWord) 0xB8 else 0xB0
                    out.emit(base + dst.reg.code)
                    if (dst.reg.isWord) out.emit16(src.value) else out.emit(src.value)
                    EncodedResult(out.toByteArray())
                }
                // MOV mem, imm
                dst is Operand.Mem && src is Operand.Imm -> {
                    val isWord = when (dst.size) {
                        OperandSize.WORD -> true
                        OperandSize.BYTE -> false
                        OperandSize.UNKNOWN -> src.value !in -128..255
                    }
                    out.emit(if (isWord) 0xC7 else 0xC6)
                    val err = emitModRM(out, 0, dst)
                    if (err != null) return EncodedResult(error = err)
                    if (isWord) out.emit16(src.value) else out.emit(src.value)
                    EncodedResult(out.toByteArray())
                }
                // MOV r/m, reg
                src is Operand.Reg && (dst is Operand.Reg || dst is Operand.Mem) -> {
                    if (dst is Operand.Reg && dst.reg.isWord != src.reg.isWord) {
                        return EncodedResult(error = "Operand size mismatch in MOV")
                    }
                    out.emit(if (src.reg.isWord) 0x89 else 0x88)
                    val err = emitModRM(out, src.reg.code, dst)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                // MOV reg, mem
                dst is Operand.Reg && src is Operand.Mem -> {
                    out.emit(if (dst.reg.isWord) 0x8B else 0x8A)
                    val err = emitModRM(out, dst.reg.code, src)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Invalid operands for MOV")
            }
        }

        // XCHG
        if (m == "XCHG") {
            if (operands.size != 2) return EncodedResult(error = "XCHG requires 2 operands")
            val op1 = operands[0]
            val op2 = operands[1]
            emitSegPrefixIfNeeded(out, op1, op2)
            return when {
                op1 is Operand.Reg && op2 is Operand.Reg -> {
                    if (op1.reg.isSegment || op2.reg.isSegment) return EncodedResult(error = "Cannot XCHG segment registers")
                    if (op1.reg.isWord != op2.reg.isWord) return EncodedResult(error = "Operand size mismatch in XCHG")
                    if (op1.reg == RegKind.AX) {
                        out.emit(0x90 + op2.reg.code)
                    } else if (op2.reg == RegKind.AX) {
                        out.emit(0x90 + op1.reg.code)
                    } else {
                        out.emit(if (op1.reg.isWord) 0x87 else 0x86)
                        emitModRM(out, op1.reg.code, op2)
                    }
                    EncodedResult(out.toByteArray())
                }
                op1 is Operand.Reg && op2 is Operand.Mem -> {
                    out.emit(if (op1.reg.isWord) 0x87 else 0x86)
                    val err = emitModRM(out, op1.reg.code, op2)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                op1 is Operand.Mem && op2 is Operand.Reg -> {
                    out.emit(if (op2.reg.isWord) 0x87 else 0x86)
                    val err = emitModRM(out, op2.reg.code, op1)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Invalid operands for XCHG")
            }
        }

        // LEA, LDS, LES
        if (m == "LEA" || m == "LDS" || m == "LES") {
            if (operands.size != 2) return EncodedResult(error = "$m requires 2 operands")
            val dst = operands[0] as? Operand.Reg
                ?: return EncodedResult(error = "$m destination must be a 16-bit register")
            val src = operands[1] as? Operand.Mem
                ?: return EncodedResult(error = "$m source must be a memory operand")
            if (!dst.reg.isWord || dst.reg.isSegment) {
                return EncodedResult(error = "$m destination must be a 16-bit general register")
            }
            if (m != "LEA") emitSegPrefixIfNeeded(out, src)
            out.emit(when (m) { "LEA" -> 0x8D; "LDS" -> 0xC5; else -> 0xC4 })
            val err = emitModRM(out, dst.reg.code, src)
            if (err != null) return EncodedResult(error = err)
            return EncodedResult(out.toByteArray())
        }

        // IN / OUT
        if (m == "IN" || m == "OUT") {
            if (operands.size != 2) return EncodedResult(error = "$m requires 2 operands")
            val op1 = operands[0]
            val op2 = operands[1]
            return if (m == "IN") {
                val acc = op1 as? Operand.Reg ?: return EncodedResult(error = "IN destination must be AL or AX")
                if (acc.reg != RegKind.AL && acc.reg != RegKind.AX) return EncodedResult(error = "IN destination must be AL or AX")
                val w = if (acc.reg == RegKind.AX) 1 else 0
                when (op2) {
                    is Operand.Imm -> { out.emit(0xE4 + w); out.emit(op2.value); EncodedResult(out.toByteArray()) }
                    is Operand.Reg -> {
                        if (op2.reg != RegKind.DX) return EncodedResult(error = "IN port register must be DX")
                        out.emit(0xEC + w); EncodedResult(out.toByteArray())
                    }
                    else -> EncodedResult(error = "Invalid port operand for IN")
                }
            } else {
                val acc = op2 as? Operand.Reg ?: return EncodedResult(error = "OUT source must be AL or AX")
                if (acc.reg != RegKind.AL && acc.reg != RegKind.AX) return EncodedResult(error = "OUT source must be AL or AX")
                val w = if (acc.reg == RegKind.AX) 1 else 0
                when (op1) {
                    is Operand.Imm -> { out.emit(0xE6 + w); out.emit(op1.value); EncodedResult(out.toByteArray()) }
                    is Operand.Reg -> {
                        if (op1.reg != RegKind.DX) return EncodedResult(error = "OUT port register must be DX")
                        out.emit(0xEE + w); EncodedResult(out.toByteArray())
                    }
                    else -> EncodedResult(error = "Invalid port operand for OUT")
                }
            }
        }

        // ALU 2-operand family: ADD, OR, ADC, SBB, AND, SUB, XOR, CMP
        val aluIndex: Int? = when (m) {
            "ADD" -> 0
            "OR"  -> 1
            "ADC" -> 2
            "SBB" -> 3
            "AND" -> 4
            "SUB" -> 5
            "XOR" -> 6
            "CMP" -> 7
            else -> null
        }
        if (aluIndex != null) {
            if (operands.size != 2) return EncodedResult(error = "$m requires 2 operands")
            val dst = operands[0]
            val src = operands[1]
            emitSegPrefixIfNeeded(out, dst, src)

            return when {
                src is Operand.Imm -> {
                    val size = inferSize(dst, null)
                    val isWord = when (size) {
                        OperandSize.WORD -> true
                        OperandSize.BYTE -> false
                        OperandSize.UNKNOWN -> src.value !in -128..255
                    }
                    out.emit(if (isWord) 0x81 else 0x80)
                    val err = emitModRM(out, aluIndex, dst)
                    if (err != null) return EncodedResult(error = err)
                    if (isWord) out.emit16(src.value) else out.emit(src.value)
                    EncodedResult(out.toByteArray())
                }
                src is Operand.Reg && (dst is Operand.Reg || dst is Operand.Mem) -> {
                    if (src.reg.isSegment) return EncodedResult(error = "Cannot use segment register in $m")
                    if (dst is Operand.Reg && dst.reg.isWord != src.reg.isWord) {
                        return EncodedResult(error = "Operand size mismatch in $m")
                    }
                    val opcode = (aluIndex shl 3) or (if (src.reg.isWord) 0x01 else 0x00)
                    out.emit(opcode)
                    val err = emitModRM(out, src.reg.code, dst)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                dst is Operand.Reg && src is Operand.Mem -> {
                    if (dst.reg.isSegment) return EncodedResult(error = "Cannot use segment register in $m")
                    val opcode = (aluIndex shl 3) or (if (dst.reg.isWord) 0x03 else 0x02)
                    out.emit(opcode)
                    val err = emitModRM(out, dst.reg.code, src)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Invalid operands for $m")
            }
        }

        // TEST
        if (m == "TEST") {
            if (operands.size != 2) return EncodedResult(error = "TEST requires 2 operands")
            val dst = operands[0]
            val src = operands[1]
            emitSegPrefixIfNeeded(out, dst, src)
            return when {
                src is Operand.Imm -> {
                    val size = inferSize(dst, null)
                    val isWord = when (size) {
                        OperandSize.WORD -> true
                        OperandSize.BYTE -> false
                        OperandSize.UNKNOWN -> src.value !in -128..255
                    }
                    out.emit(if (isWord) 0xF7 else 0xF6)
                    val err = emitModRM(out, 0, dst)
                    if (err != null) return EncodedResult(error = err)
                    if (isWord) out.emit16(src.value) else out.emit(src.value)
                    EncodedResult(out.toByteArray())
                }
                src is Operand.Reg && (dst is Operand.Reg || dst is Operand.Mem) -> {
                    out.emit(if (src.reg.isWord) 0x85 else 0x84)
                    val err = emitModRM(out, src.reg.code, dst)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                dst is Operand.Reg && src is Operand.Mem -> {
                    out.emit(if (dst.reg.isWord) 0x85 else 0x84)
                    val err = emitModRM(out, dst.reg.code, src)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Invalid operands for TEST")
            }
        }

        // INC / DEC
        if (m == "INC" || m == "DEC") {
            if (operands.size != 1) return EncodedResult(error = "$m requires 1 operand")
            val op = operands[0]
            emitSegPrefixIfNeeded(out, op)
            return when (op) {
                is Operand.Reg -> {
                    if (op.reg.isSegment) return EncodedResult(error = "Cannot $m segment register")
                    if (op.reg.isWord) {
                        out.emit((if (m == "INC") 0x40 else 0x48) + op.reg.code)
                    } else {
                        out.emit(0xFE)
                        emitModRM(out, if (m == "INC") 0 else 1, op)
                    }
                    EncodedResult(out.toByteArray())
                }
                is Operand.Mem -> {
                    val isWord = op.size == OperandSize.WORD
                    out.emit(if (isWord) 0xFF else 0xFE)
                    val err = emitModRM(out, if (m == "INC") 0 else 1, op)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "Invalid operand for $m")
            }
        }

        // Unary F6/F7 group: NOT(/2), NEG(/3), MUL(/4), IMUL(/5), DIV(/6), IDIV(/7)
        val unaryExt: Int? = when (m) {
            "NOT"  -> 2
            "NEG"  -> 3
            "MUL"  -> 4
            "IMUL" -> 5
            "DIV"  -> 6
            "IDIV" -> 7
            else -> null
        }
        if (unaryExt != null) {
            if (operands.size != 1) return EncodedResult(error = "$m requires 1 operand")
            val op = operands[0]
            emitSegPrefixIfNeeded(out, op)
            val size = inferSize(op, null)
            if (op is Operand.Imm) return EncodedResult(error = "$m cannot operate directly on an immediate")
            val isWord = size == OperandSize.WORD
            out.emit(if (isWord) 0xF7 else 0xF6)
            val err = emitModRM(out, unaryExt, op)
            if (err != null) return EncodedResult(error = err)
            return EncodedResult(out.toByteArray())
        }

        // Shift & Rotate: ROL(/0), ROR(/1), RCL(/2), RCR(/3), SHL/SAL(/4), SHR(/5), SAR(/7)
        val shiftExt: Int? = when (m) {
            "ROL" -> 0
            "ROR" -> 1
            "RCL" -> 2
            "RCR" -> 3
            "SHL", "SAL" -> 4
            "SHR" -> 5
            "SAR" -> 7
            else -> null
        }
        if (shiftExt != null) {
            if (operands.size != 2) return EncodedResult(error = "$m requires 2 operands (target, count)")
            val dst = operands[0]
            val cnt = operands[1]
            emitSegPrefixIfNeeded(out, dst)
            val size = inferSize(dst, null)
            val isWord = size == OperandSize.WORD
            return when {
                cnt is Operand.Reg && cnt.reg == RegKind.CL -> {
                    out.emit(if (isWord) 0xD3 else 0xD2)
                    val err = emitModRM(out, shiftExt, dst)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                cnt is Operand.Imm && cnt.value == 1 -> {
                    out.emit(if (isWord) 0xD1 else 0xD0)
                    val err = emitModRM(out, shiftExt, dst)
                    if (err != null) return EncodedResult(error = err)
                    EncodedResult(out.toByteArray())
                }
                cnt is Operand.Imm -> {
                    // 186-compatible immediate shift count (supported by emu8086)
                    out.emit(if (isWord) 0xC1 else 0xC0)
                    val err = emitModRM(out, shiftExt, dst)
                    if (err != null) return EncodedResult(error = err)
                    out.emit(cnt.value and 0xFF)
                    EncodedResult(out.toByteArray())
                }
                else -> EncodedResult(error = "$m shift count must be CL or immediate")
            }
        }

        return EncodedResult(error = "Unsupported or unknown instruction: $mnemonicRaw")
    }
}
