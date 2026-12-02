package com.example.core8086

/**
 * Represents a single byte mutation recorded during an instruction step for Step-Back rollback.
 */
data class MemoryByteDelta(
    val physicalAddress: Int,
    val previousValue: Byte
)

/**
 * Full 1 MB segmented byte-addressable 8086 RAM with 20-bit address wrapping and little-endian helpers.
 * Pure Kotlin, completely decoupled from Android.
 */
class Memory1MB {
    companion object {
        const val MEMORY_SIZE = 1_048_576 // 1 MB (0x100000)
        const val ADDRESS_MASK = 0xFFFFF  // 20-bit physical address wrap

        fun physicalAddress(segment: Int, offset: Int): Int {
            return (((segment and 0xFFFF) shl 4) + (offset and 0xFFFF)) and ADDRESS_MASK
        }
    }

    private val ram = ByteArray(MEMORY_SIZE)
    private var recordingDeltas = false
    private val currentStepDeltas = mutableListOf<MemoryByteDelta>()

    fun clear() {
        ram.fill(0)
        currentStepDeltas.clear()
        recordingDeltas = false
    }

    fun beginStepRecording() {
        currentStepDeltas.clear()
        recordingDeltas = true
    }

    fun finishStepRecording(): List<MemoryByteDelta> {
        recordingDeltas = false
        val result = currentStepDeltas.toList()
        currentStepDeltas.clear()
        return result
    }

    fun applyRollbackDeltas(deltas: List<MemoryByteDelta>) {
        // Replay in reverse order so multiple writes to the same address restore the earliest value
        for (i in deltas.lastIndex downTo 0) {
            val delta = deltas[i]
            ram[delta.physicalAddress and ADDRESS_MASK] = delta.previousValue
        }
    }

    fun readBytePhysical(physicalAddress: Int): Int {
        return ram[physicalAddress and ADDRESS_MASK].toInt() and 0xFF
    }

    fun writeBytePhysical(physicalAddress: Int, value: Int) {
        val addr = physicalAddress and ADDRESS_MASK
        val newByte = (value and 0xFF).toByte()
        if (recordingDeltas) {
            currentStepDeltas.add(MemoryByteDelta(addr, ram[addr]))
        }
        ram[addr] = newByte
    }

    fun readByte(segment: Int, offset: Int): Int {
        return readBytePhysical(physicalAddress(segment, offset))
    }

    fun writeByte(segment: Int, offset: Int, value: Int) {
        writeBytePhysical(physicalAddress(segment, offset), value)
    }

    /**
     * Little-endian 16-bit word read across segment:offset and segment:(offset+1 mod 65536).
     */
    fun readWord(segment: Int, offset: Int): Int {
        val lo = readByte(segment, offset and 0xFFFF)
        val hi = readByte(segment, (offset + 1) and 0xFFFF)
        return lo or (hi shl 8)
    }

    /**
     * Little-endian 16-bit word write across segment:offset and segment:(offset+1 mod 65536).
     */
    fun writeWord(segment: Int, offset: Int, value: Int) {
        writeByte(segment, offset and 0xFFFF, value and 0xFF)
        writeByte(segment, (offset + 1) and 0xFFFF, (value ushr 8) and 0xFF)
    }

    fun readBytes(segment: Int, offset: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        for (i in 0 until count) {
            out[i] = readByte(segment, (offset + i) and 0xFFFF).toByte()
        }
        return out
    }

    fun loadBytes(segment: Int, offset: Int, bytes: ByteArray) {
        for (i in bytes.indices) {
            writeByte(segment, (offset + i) and 0xFFFF, bytes[i].toInt() and 0xFF)
        }
    }

    fun readDollarTerminatedString(segment: Int, offset: Int, maxLen: Int = 4096): String {
        val sb = StringBuilder()
        for (i in 0 until maxLen) {
            val ch = readByte(segment, (offset + i) and 0xFFFF)
            if (ch == '$'.code) break
            sb.append(ch.toChar())
        }
        return sb.toString()
    }
}
