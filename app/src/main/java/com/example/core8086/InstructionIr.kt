package com.example.core8086

enum class RegKind(val regName: String, val isWord: Boolean, val isSegment: Boolean, val code: Int) {
    AL("AL", false, false, 0),
    CL("CL", false, false, 1),
    DL("DL", false, false, 2),
    BL("BL", false, false, 3),
    AH("AH", false, false, 4),
    CH("CH", false, false, 5),
    DH("DH", false, false, 6),
    BH("BH", false, false, 7),

    AX("AX", true, false, 0),
    CX("CX", true, false, 1),
    DX("DX", true, false, 2),
    BX("BX", true, false, 3),
    SP("SP", true, false, 4),
    BP("BP", true, false, 5),
    SI("SI", true, false, 6),
    DI("DI", true, false, 7),

    ES("ES", true, true, 0),
    CS("CS", true, true, 1),
    SS("SS", true, true, 2),
    DS("DS", true, true, 3);

    companion object {
        private val byName = entries.associateBy { it.regName }
        fun fromName(name: String): RegKind? = byName[name.uppercase()]
        fun general8(code: Int): RegKind = entries.first { !it.isWord && !it.isSegment && it.code == (code and 7) }
        fun general16(code: Int): RegKind = entries.first { it.isWord && !it.isSegment && it.code == (code and 7) }
        fun segment(code: Int): RegKind = entries.first { it.isSegment && it.code == (code and 3) }
    }
}

enum class OperandSize {
    UNKNOWN, BYTE, WORD
}

sealed class Operand {
    data class Reg(val reg: RegKind) : Operand()
    data class Imm(val value: Int, val rawLabel: String? = null) : Operand()
    data class Mem(
        val segmentOverride: RegKind? = null,
        val baseReg: RegKind? = null,   // BX or BP
        val indexReg: RegKind? = null,  // SI or DI
        val displacement: Int = 0,
        val size: OperandSize = OperandSize.UNKNOWN,
        val symbolName: String? = null
    ) : Operand()
}

data class VariableDescriptor(
    val name: String,
    val segment: Int,
    val offset: Int,
    val isWord: Boolean,
    val elementCount: Int,
    val sourceLine: Int
)

data class AssemblerError(
    val lineNumber: Int, // 1-based
    val token: String,
    val message: String
)

data class AssembledInstructionInfo(
    val segment: Int,
    val offset: Int,
    val physicalAddress: Int,
    val length: Int,
    val bytes: ByteArray,
    val disassembly: String,
    val sourceLine: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AssembledInstructionInfo) return false
        return physicalAddress == other.physicalAddress && bytes.contentEquals(other.bytes) && disassembly == other.disassembly
    }

    override fun hashCode(): Int {
        var result = physicalAddress
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + disassembly.hashCode()
        return result
    }
}

data class AssembledProgram(
    val isComFormat: Boolean,
    val initialCs: Int,
    val initialIp: Int,
    val initialDs: Int,
    val initialEs: Int,
    val initialSs: Int,
    val initialSp: Int,
    val codeBytes: Map<Int, ByteArray>, // physicalStart -> bytes
    val variables: List<VariableDescriptor>,
    val symbols: Map<String, Int>,
    val addressToSourceLine: Map<Int, Int>, // physicalAddress -> 1-based line
    val totalSizeBytes: Int,
    val sourceLines: List<String>
)

sealed class AssemblyResult {
    data class Success(val program: AssembledProgram) : AssemblyResult()
    data class Failure(val errors: List<AssemblerError>) : AssemblyResult()
}
