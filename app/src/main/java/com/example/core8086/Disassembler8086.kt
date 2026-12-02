package com.example.core8086

/**
 * Decoded instruction entry for the Disassembler & Machine Code Table.
 */
data class DisassembledRow(
    val segment: Int,
    val offset: Int,
    val physicalAddress: Int,
    val length: Int,
    val bytesHex: String,
    val mnemonicText: String,
    val sourceLine: Int?
)

/**
 * Real 16-bit Intel 8086 machine-code disassembler reading live bytes directly from Memory1MB.
 */
object Disassembler8086 {

    private val ALU_NAMES = arrayOf("ADD", "OR", "ADC", "SBB", "AND", "SUB", "XOR", "CMP")
    private val SHIFT_NAMES = arrayOf("ROL", "ROR", "RCL", "RCR", "SHL", "SHR", "SAL", "SAR")
    private val JCC_NAMES = arrayOf(
        "JO", "JNO", "JB", "JAE", "JE", "JNE", "JBE", "JA",
        "JS", "JNS", "JP", "JNP", "JL", "JGE", "JLE", "JG"
    )
    private val RM_BASE = arrayOf("BX+SI", "BX+DI", "BP+SI", "BP+DI", "SI", "DI", "BP", "BX")

    fun formatHex8(v: Int): String = "%02X".format(v and 0xFF)
    fun formatHex16(v: Int): String = "%04X".format(v and 0xFFFF)

    fun disassembleWindow(
        memory: Memory1MB,
        cs: Int,
        startIp: Int,
        rowCount: Int,
        addressToSourceLine: Map<Int, Int>
    ): List<DisassembledRow> {
        val rows = mutableListOf<DisassembledRow>()
        var ip = startIp and 0xFFFF
        for (i in 0 until rowCount) {
            val row = disassembleAt(memory, cs, ip, addressToSourceLine)
            rows.add(row)
            ip = (ip + row.length) and 0xFFFF
        }
        return rows
    }

    fun disassembleAt(
        memory: Memory1MB,
        cs: Int,
        startIp: Int,
        addressToSourceLine: Map<Int, Int> = emptyMap()
    ): DisassembledRow {
        var cursor = startIp and 0xFFFF
        fun fetch8(): Int {
            val b = memory.readByte(cs, cursor)
            cursor = (cursor + 1) and 0xFFFF
            return b
        }
        fun fetch16(): Int {
            val lo = fetch8()
            val hi = fetch8()
            return lo or (hi shl 8)
        }

        var segOverride: String? = null
        var repPrefix: String? = null
        var op = fetch8()

        // Consume up to 4 prefixes
        var prefixGuard = 0
        while (prefixGuard < 4) {
            when (op) {
                0x26 -> { segOverride = "ES:"; op = fetch8(); prefixGuard++ }
                0x2E -> { segOverride = "CS:"; op = fetch8(); prefixGuard++ }
                0x36 -> { segOverride = "SS:"; op = fetch8(); prefixGuard++ }
                0x3E -> { segOverride = "DS:"; op = fetch8(); prefixGuard++ }
                0xF2 -> { repPrefix = "REPNE "; op = fetch8(); prefixGuard++ }
                0xF3 -> { repPrefix = "REP "; op = fetch8(); prefixGuard++ }
                else -> break
            }
        }

        fun decodeRm(modrm: Int, isWord: Boolean, showSizePtr: Boolean = false): String {
            val mod = (modrm ushr 6) and 3
            val rm = modrm and 7
            if (mod == 3) {
                return if (isWord) RegKind.general16(rm).regName else RegKind.general8(rm).regName
            }
            val sizePrefix = if (showSizePtr) (if (isWord) "WORD PTR " else "BYTE PTR ") else ""
            val seg = segOverride ?: ""
            if (mod == 0 && rm == 6) {
                val disp16 = fetch16()
                return "${sizePrefix}${seg}[${formatHex16(disp16)}h]"
            }
            val base = RM_BASE[rm]
            return when (mod) {
                0 -> "${sizePrefix}${seg}[$base]"
                1 -> {
                    val d8 = fetch8().toByte().toInt()
                    val sign = if (d8 >= 0) "+" else "-"
                    val mag = kotlin.math.abs(d8)
                    if (mag == 0) "${sizePrefix}${seg}[$base]"
                    else "${sizePrefix}${seg}[$base$sign${formatHex8(mag)}h]"
                }
                else -> {
                    val d16 = fetch16()
                    "${sizePrefix}${seg}[$base+${formatHex16(d16)}h]"
                }
            }
        }

        val text: String = when (op) {
            // ALU r/m, r & r, r/m & AL/AX, imm
            in 0x00..0x3F -> {
                val aluIdx = (op ushr 3) and 7
                val sub = op and 7
                when (sub) {
                    0, 1 -> {
                        val isW = sub == 1
                        val modrm = fetch8()
                        val reg = (modrm ushr 3) and 7
                        val rName = if (isW) RegKind.general16(reg).regName else RegKind.general8(reg).regName
                        val rmStr = decodeRm(modrm, isW)
                        "${ALU_NAMES[aluIdx]} $rmStr, $rName"
                    }
                    2, 3 -> {
                        val isW = sub == 3
                        val modrm = fetch8()
                        val reg = (modrm ushr 3) and 7
                        val rName = if (isW) RegKind.general16(reg).regName else RegKind.general8(reg).regName
                        val rmStr = decodeRm(modrm, isW)
                        "${ALU_NAMES[aluIdx]} $rName, $rmStr"
                    }
                    4 -> "${ALU_NAMES[aluIdx]} AL, ${formatHex8(fetch8())}h"
                    5 -> "${ALU_NAMES[aluIdx]} AX, ${formatHex16(fetch16())}h"
                    6 -> when (op) {
                        0x06 -> "PUSH ES"; 0x0E -> "PUSH CS"; 0x16 -> "PUSH SS"; 0x1E -> "PUSH DS"
                        else -> "DB ${formatHex8(op)}h"
                    }
                    7 -> when (op) {
                        0x07 -> "POP ES"; 0x17 -> "POP SS"; 0x1F -> "POP DS"
                        0x27 -> "DAA"; 0x2F -> "DAS"; 0x37 -> "AAA"; 0x3F -> "AAS"
                        else -> "DB ${formatHex8(op)}h"
                    }
                    else -> "DB ${formatHex8(op)}h"
                }
            }
            in 0x40..0x47 -> "INC ${RegKind.general16(op - 0x40).regName}"
            in 0x48..0x4F -> "DEC ${RegKind.general16(op - 0x48).regName}"
            in 0x50..0x57 -> "PUSH ${RegKind.general16(op - 0x50).regName}"
            in 0x58..0x5F -> "POP ${RegKind.general16(op - 0x58).regName}"
            0x60 -> "PUSHA"
            0x61 -> "POPA"
            0x68 -> "PUSH ${formatHex16(fetch16())}h"
            0x6A -> "PUSH ${formatHex16(fetch8().toByte().toInt() and 0xFFFF)}h"
            in 0x70..0x7F -> {
                val rel = fetch8().toByte().toInt()
                val target = (cursor + rel) and 0xFFFF
                "${JCC_NAMES[op - 0x70]} ${formatHex16(target)}h"
            }
            0x80, 0x81, 0x83 -> {
                val isW = op != 0x80
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                val immStr = when (op) {
                    0x80 -> "${formatHex8(fetch8())}h"
                    0x81 -> "${formatHex16(fetch16())}h"
                    else -> "${formatHex16(fetch8().toByte().toInt() and 0xFFFF)}h"
                }
                "${ALU_NAMES[ext]} $rmStr, $immStr"
            }
            0x84, 0x85 -> {
                val isW = op == 0x85
                val modrm = fetch8()
                val rName = if (isW) RegKind.general16((modrm ushr 3) and 7).regName else RegKind.general8((modrm ushr 3) and 7).regName
                "TEST ${decodeRm(modrm, isW)}, $rName"
            }
            0x86, 0x87 -> {
                val isW = op == 0x87
                val modrm = fetch8()
                val rName = if (isW) RegKind.general16((modrm ushr 3) and 7).regName else RegKind.general8((modrm ushr 3) and 7).regName
                "XCHG ${decodeRm(modrm, isW)}, $rName"
            }
            0x88, 0x89 -> {
                val isW = op == 0x89
                val modrm = fetch8()
                val rName = if (isW) RegKind.general16((modrm ushr 3) and 7).regName else RegKind.general8((modrm ushr 3) and 7).regName
                "MOV ${decodeRm(modrm, isW)}, $rName"
            }
            0x8A, 0x8B -> {
                val isW = op == 0x8B
                val modrm = fetch8()
                val rName = if (isW) RegKind.general16((modrm ushr 3) and 7).regName else RegKind.general8((modrm ushr 3) and 7).regName
                "MOV $rName, ${decodeRm(modrm, isW)}"
            }
            0x8C -> {
                val modrm = fetch8()
                val sName = RegKind.segment((modrm ushr 3) and 3).regName
                "MOV ${decodeRm(modrm, true)}, $sName"
            }
            0x8D -> {
                val modrm = fetch8()
                val rName = RegKind.general16((modrm ushr 3) and 7).regName
                "LEA $rName, ${decodeRm(modrm, true)}"
            }
            0x8E -> {
                val modrm = fetch8()
                val sName = RegKind.segment((modrm ushr 3) and 3).regName
                "MOV $sName, ${decodeRm(modrm, true)}"
            }
            0x8F -> {
                val modrm = fetch8()
                "POP ${decodeRm(modrm, true, showSizePtr = true)}"
            }
            0x90 -> "NOP"
            in 0x91..0x97 -> "XCHG AX, ${RegKind.general16(op - 0x90).regName}"
            0x98 -> "CBW"
            0x99 -> "CWD"
            0x9B -> "WAIT"
            0x9C -> "PUSHF"
            0x9D -> "POPF"
            0x9E -> "SAHF"
            0x9F -> "LAHF"
            0xA0 -> "MOV AL, ${segOverride ?: ""}[${formatHex16(fetch16())}h]"
            0xA1 -> "MOV AX, ${segOverride ?: ""}[${formatHex16(fetch16())}h]"
            0xA2 -> "MOV ${segOverride ?: ""}[${formatHex16(fetch16())}h], AL"
            0xA3 -> "MOV ${segOverride ?: ""}[${formatHex16(fetch16())}h], AX"
            0xA4 -> "${repPrefix ?: ""}MOVSB"
            0xA5 -> "${repPrefix ?: ""}MOVSW"
            0xA6 -> "${repPrefix ?: ""}CMPSB"
            0xA7 -> "${repPrefix ?: ""}CMPSW"
            0xAA -> "${repPrefix ?: ""}STOSB"
            0xAB -> "${repPrefix ?: ""}STOSW"
            0xAC -> "${repPrefix ?: ""}LODSB"
            0xAD -> "${repPrefix ?: ""}LODSW"
            0xAE -> "${repPrefix ?: ""}SCASB"
            0xAF -> "${repPrefix ?: ""}SCASW"
            in 0xB0..0xB7 -> "MOV ${RegKind.general8(op - 0xB0).regName}, ${formatHex8(fetch8())}h"
            in 0xB8..0xBF -> "MOV ${RegKind.general16(op - 0xB8).regName}, ${formatHex16(fetch16())}h"
            0xC0, 0xC1 -> {
                val isW = op == 0xC1
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                val cnt = fetch8()
                "${SHIFT_NAMES[ext]} $rmStr, ${formatHex8(cnt)}h"
            }
            0xC2 -> "RET ${formatHex16(fetch16())}h"
            0xC3 -> "RET"
            0xC4 -> {
                val modrm = fetch8()
                "LES ${RegKind.general16((modrm ushr 3) and 7).regName}, ${decodeRm(modrm, true)}"
            }
            0xC5 -> {
                val modrm = fetch8()
                "LDS ${RegKind.general16((modrm ushr 3) and 7).regName}, ${decodeRm(modrm, true)}"
            }
            0xC6, 0xC7 -> {
                val isW = op == 0xC7
                val modrm = fetch8()
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                val imm = if (isW) "${formatHex16(fetch16())}h" else "${formatHex8(fetch8())}h"
                "MOV $rmStr, $imm"
            }
            0xCC -> "INT 03h"
            0xCD -> "INT ${formatHex8(fetch8())}h"
            0xCE -> "INTO"
            0xCF -> "IRET"
            0xD0, 0xD1, 0xD2, 0xD3 -> {
                val isW = (op and 1) != 0
                val byCl = (op and 2) != 0
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                "${SHIFT_NAMES[ext]} $rmStr, ${if (byCl) "CL" else "1"}"
            }
            0xD4 -> {
                val base = fetch8()
                if (base == 0x0A) "AAM" else "AAM ${formatHex8(base)}h"
            }
            0xD5 -> {
                val base = fetch8()
                if (base == 0x0A) "AAD" else "AAD ${formatHex8(base)}h"
            }
            0xD7 -> "XLAT"
            0xE0 -> "LOOPNE ${formatHex16((cursor + fetch8().toByte().toInt()) and 0xFFFF)}h"
            0xE1 -> "LOOPE ${formatHex16((cursor + fetch8().toByte().toInt()) and 0xFFFF)}h"
            0xE2 -> "LOOP ${formatHex16((cursor + fetch8().toByte().toInt()) and 0xFFFF)}h"
            0xE3 -> "JCXZ ${formatHex16((cursor + fetch8().toByte().toInt()) and 0xFFFF)}h"
            0xE4 -> "IN AL, ${formatHex8(fetch8())}h"
            0xE5 -> "IN AX, ${formatHex8(fetch8())}h"
            0xE6 -> "OUT ${formatHex8(fetch8())}h, AL"
            0xE7 -> "OUT ${formatHex8(fetch8())}h, AX"
            0xE8 -> {
                val rel = fetch16().toShort().toInt()
                "CALL ${formatHex16((cursor + rel) and 0xFFFF)}h"
            }
            0xE9 -> {
                val rel = fetch16().toShort().toInt()
                "JMP ${formatHex16((cursor + rel) and 0xFFFF)}h"
            }
            0xEB -> {
                val rel = fetch8().toByte().toInt()
                "JMP ${formatHex16((cursor + rel) and 0xFFFF)}h"
            }
            0xEC -> "IN AL, DX"
            0xED -> "IN AX, DX"
            0xEE -> "OUT DX, AL"
            0xEF -> "OUT DX, AX"
            0xF4 -> "HLT"
            0xF5 -> "CMC"
            0xF6, 0xF7 -> {
                val isW = op == 0xF7
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                when (ext) {
                    0 -> {
                        val imm = if (isW) "${formatHex16(fetch16())}h" else "${formatHex8(fetch8())}h"
                        "TEST $rmStr, $imm"
                    }
                    2 -> "NOT $rmStr"
                    3 -> "NEG $rmStr"
                    4 -> "MUL $rmStr"
                    5 -> "IMUL $rmStr"
                    6 -> "DIV $rmStr"
                    7 -> "IDIV $rmStr"
                    else -> "DB ${formatHex8(op)}h"
                }
            }
            0xF8 -> "CLC"
            0xF9 -> "STC"
            0xFA -> "CLI"
            0xFB -> "STI"
            0xFC -> "CLD"
            0xFD -> "STD"
            0xFE, 0xFF -> {
                val isW = op == 0xFF
                val modrm = fetch8()
                val ext = (modrm ushr 3) and 7
                val rmStr = decodeRm(modrm, isW, showSizePtr = true)
                when (ext) {
                    0 -> "INC $rmStr"
                    1 -> "DEC $rmStr"
                    2 -> "CALL $rmStr"
                    4 -> "JMP $rmStr"
                    6 -> "PUSH $rmStr"
                    else -> "DB ${formatHex8(op)}h"
                }
            }
            else -> "DB ${formatHex8(op)}h"
        }

        val length = ((cursor - startIp) and 0xFFFF).coerceAtLeast(1)
        val hexBuilder = StringBuilder()
        for (i in 0 until length) {
            if (i > 0) hexBuilder.append(' ')
            hexBuilder.append(formatHex8(memory.readByte(cs, (startIp + i) and 0xFFFF)))
        }
        val phys = Memory1MB.physicalAddress(cs, startIp)
        return DisassembledRow(
            segment = cs and 0xFFFF,
            offset = startIp and 0xFFFF,
            physicalAddress = phys,
            length = length,
            bytesHex = hexBuilder.toString(),
            mnemonicText = text,
            sourceLine = addressToSourceLine[phys]
        )
    }
}
