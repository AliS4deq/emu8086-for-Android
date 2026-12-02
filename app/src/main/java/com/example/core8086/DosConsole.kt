package com.example.core8086

/**
 * Interactive keyboard input state when an emulated DOS/BIOS interrupt awaits user input.
 */
sealed class ConsoleInputRequest {
    data object None : ConsoleInputRequest()
    data object DosReadCharEcho : ConsoleInputRequest()      // INT 21h AH=01h
    data object DosReadCharNoEcho : ConsoleInputRequest()    // INT 21h AH=07h / 08h
    data object BiosWaitKey : ConsoleInputRequest()          // INT 16h AH=00h
    data class DosBufferedInput(                             // INT 21h AH=0Ah
        val bufferSeg: Int,
        val bufferOff: Int,
        val maxChars: Int,
        val currentBuffer: String = ""
    ) : ConsoleInputRequest()
}

data class KeyEvent8086(
    val ascii: Int,
    val scanCode: Int
)

data class DosConsoleSnapshot(
    val lines: List<String>,
    val attributes: IntArray,
    val cursorRow: Int,
    val cursorCol: Int,
    val cursorVisible: Boolean = true,
    val cursorStartScanLine: Int = 6,
    val cursorEndScanLine: Int = 7,
    val inputRequest: ConsoleInputRequest = ConsoleInputRequest.None
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DosConsoleSnapshot) return false
        return lines == other.lines &&
            attributes.contentEquals(other.attributes) &&
            cursorRow == other.cursorRow &&
            cursorCol == other.cursorCol &&
            cursorVisible == other.cursorVisible &&
            cursorStartScanLine == other.cursorStartScanLine &&
            cursorEndScanLine == other.cursorEndScanLine &&
            inputRequest == other.inputRequest
    }

    override fun hashCode(): Int {
        var result = lines.hashCode()
        result = 31 * result + attributes.contentHashCode()
        result = 31 * result + cursorRow
        result = 31 * result + cursorCol
        result = 31 * result + cursorVisible.hashCode()
        result = 31 * result + cursorStartScanLine
        result = 31 * result + cursorEndScanLine
        result = 31 * result + inputRequest.hashCode()
        return result
    }

    companion object {
        fun empty(): DosConsoleSnapshot = DosConsoleSnapshot(
            lines = List(DosConsole.ROWS) { " ".repeat(DosConsole.COLS) },
            attributes = IntArray(DosConsole.ROWS * DosConsole.COLS) { DosConsole.DEFAULT_ATTR },
            cursorRow = 0,
            cursorCol = 0,
            cursorVisible = true,
            cursorStartScanLine = 6,
            cursorEndScanLine = 7,
            inputRequest = ConsoleInputRequest.None
        )
    }
}

/**
 * Classic 80x25 DOS Text-Mode Emulator Screen directly mapped to physical Video RAM
 * at segment B800:0000 (physical 0xB8000..0xB8F9F, 4000 bytes: even=ASCII char, odd=DOS 16-color attr).
 *
 * Because all character & attribute cells live inside Memory1MB, direct writes via ES:[DI]
 * and BIOS/DOS interrupts (INT 10h / INT 21h) stay 100% synchronized and roll back cleanly on Step Back.
 */
class DosConsole(private val memory: Memory1MB) {
    companion object {
        const val COLS = 80
        const val ROWS = 25
        const val VRAM_SEG = 0xB800
        const val VRAM_BASE = 0xB8000
        const val DEFAULT_ATTR = 0x07 // Classic DOS Light Gray on Black
    }

    var cursorRow: Int = 0
        private set
    var cursorCol: Int = 0
        private set
    var cursorVisible: Boolean = true
        private set
    var cursorStartScanLine: Int = 6
        private set
    var cursorEndScanLine: Int = 7
        private set
    var inputRequest: ConsoleInputRequest = ConsoleInputRequest.None

    private val keyQueue = ArrayDeque<KeyEvent8086>()

    private fun cellPhys(row: Int, col: Int): Int = VRAM_BASE + (row * COLS + col) * 2

    fun clear(attr: Int = DEFAULT_ATTR) {
        val a = attr and 0xFF
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val p = cellPhys(r, c)
                memory.writeBytePhysical(p, 0x20)
                memory.writeBytePhysical(p + 1, a)
            }
        }
        cursorRow = 0
        cursorCol = 0
        cursorVisible = true
        cursorStartScanLine = 6
        cursorEndScanLine = 7
        inputRequest = ConsoleInputRequest.None
        keyQueue.clear()
    }

    fun setCursor(row: Int, col: Int) {
        cursorRow = row.coerceIn(0, ROWS - 1)
        cursorCol = col.coerceIn(0, COLS - 1)
    }

    fun setCursorShape(startScanLine: Int, endScanLine: Int) {
        cursorStartScanLine = startScanLine and 0x3F
        cursorEndScanLine = endScanLine and 0x1F
        // BIOS convention: bit 5 of CH (0x20) disables/hides cursor (used by emu8086 CURSOROFF)
        cursorVisible = (startScanLine and 0x20) == 0
    }

    fun readCellChar(row: Int, col: Int): Int {
        val r = row.coerceIn(0, ROWS - 1)
        val c = col.coerceIn(0, COLS - 1)
        return memory.readBytePhysical(cellPhys(r, c))
    }

    fun readCellAttr(row: Int, col: Int): Int {
        val r = row.coerceIn(0, ROWS - 1)
        val c = col.coerceIn(0, COLS - 1)
        return memory.readBytePhysical(cellPhys(r, c) + 1)
    }

    fun writeCell(row: Int, col: Int, charCode: Int, attr: Int? = null) {
        val r = row.coerceIn(0, ROWS - 1)
        val c = col.coerceIn(0, COLS - 1)
        val p = cellPhys(r, c)
        memory.writeBytePhysical(p, charCode and 0xFF)
        if (attr != null) {
            memory.writeBytePhysical(p + 1, attr and 0xFF)
        } else {
            val curAttr = memory.readBytePhysical(p + 1)
            if (curAttr == 0) {
                memory.writeBytePhysical(p + 1, DEFAULT_ATTR)
            }
        }
    }

    fun writeCharRepeated(charCode: Int, count: Int, attr: Int? = null) {
        val n = count.coerceIn(0, ROWS * COLS)
        var r = cursorRow
        var c = cursorCol
        repeat(n) {
            writeCell(r, c, charCode, attr)
            c++
            if (c >= COLS) {
                c = 0
                r++
                if (r >= ROWS) return
            }
        }
    }

    fun scrollUp(
        linesToScroll: Int,
        topRow: Int = 0,
        leftCol: Int = 0,
        bottomRow: Int = ROWS - 1,
        rightCol: Int = COLS - 1,
        fillAttr: Int = DEFAULT_ATTR
    ) {
        val r0 = topRow.coerceIn(0, ROWS - 1)
        val r1 = bottomRow.coerceIn(r0, ROWS - 1)
        val c0 = leftCol.coerceIn(0, COLS - 1)
        val c1 = rightCol.coerceIn(c0, COLS - 1)
        val count = if (linesToScroll == 0) (r1 - r0 + 1) else linesToScroll.coerceAtMost(r1 - r0 + 1)
        val a = fillAttr and 0xFF

        for (r in r0..r1) {
            val src = r + count
            for (c in c0..c1) {
                val dstP = cellPhys(r, c)
                if (src <= r1) {
                    val srcP = cellPhys(src, c)
                    memory.writeBytePhysical(dstP, memory.readBytePhysical(srcP))
                    memory.writeBytePhysical(dstP + 1, memory.readBytePhysical(srcP + 1))
                } else {
                    memory.writeBytePhysical(dstP, 0x20)
                    memory.writeBytePhysical(dstP + 1, a)
                }
            }
        }
    }

    fun scrollDown(
        linesToScroll: Int,
        topRow: Int = 0,
        leftCol: Int = 0,
        bottomRow: Int = ROWS - 1,
        rightCol: Int = COLS - 1,
        fillAttr: Int = DEFAULT_ATTR
    ) {
        val r0 = topRow.coerceIn(0, ROWS - 1)
        val r1 = bottomRow.coerceIn(r0, ROWS - 1)
        val c0 = leftCol.coerceIn(0, COLS - 1)
        val c1 = rightCol.coerceIn(c0, COLS - 1)
        val count = if (linesToScroll == 0) (r1 - r0 + 1) else linesToScroll.coerceAtMost(r1 - r0 + 1)
        val a = fillAttr and 0xFF

        for (r in r1 downTo r0) {
            val src = r - count
            for (c in c0..c1) {
                val dstP = cellPhys(r, c)
                if (src >= r0) {
                    val srcP = cellPhys(src, c)
                    memory.writeBytePhysical(dstP, memory.readBytePhysical(srcP))
                    memory.writeBytePhysical(dstP + 1, memory.readBytePhysical(srcP + 1))
                } else {
                    memory.writeBytePhysical(dstP, 0x20)
                    memory.writeBytePhysical(dstP + 1, a)
                }
            }
        }
    }

    fun writeChar(ch: Char, attr: Int? = null) {
        when (ch.code and 0xFF) {
            0x0D -> { // CR
                cursorCol = 0
            }
            0x0A -> { // LF
                cursorRow++
                if (cursorRow >= ROWS) {
                    scrollUp(1)
                    cursorRow = ROWS - 1
                }
            }
            0x08 -> { // Backspace
                if (cursorCol > 0) {
                    cursorCol--
                    writeCell(cursorRow, cursorCol, 0x20, attr)
                } else if (cursorRow > 0) {
                    cursorRow--
                    cursorCol = COLS - 1
                    writeCell(cursorRow, cursorCol, 0x20, attr)
                }
            }
            0x09 -> { // Tab
                val spaces = 8 - (cursorCol % 8)
                repeat(spaces) { writeChar(' ', attr) }
            }
            0x07 -> {
                // Bell - no-op in screen buffer
            }
            else -> {
                writeCell(cursorRow, cursorCol, ch.code and 0xFF, attr)
                cursorCol++
                if (cursorCol >= COLS) {
                    cursorCol = 0
                    cursorRow++
                    if (cursorRow >= ROWS) {
                        scrollUp(1)
                        cursorRow = ROWS - 1
                    }
                }
            }
        }
    }

    fun writeString(text: String, attr: Int? = null) {
        for (ch in text) {
            writeChar(ch, attr)
        }
    }

    // --- Keyboard Type-Ahead Buffer (INT 16h AH=01h, INT 21h AH=06h/0Bh/0Ch) ---

    fun enqueueKey(ascii: Int, scanCode: Int) {
        if (keyQueue.size >= 64) keyQueue.removeFirst()
        keyQueue.addLast(KeyEvent8086(ascii and 0xFF, scanCode and 0xFF))
    }

    fun hasQueuedKey(): Boolean = keyQueue.isNotEmpty()

    fun peekQueuedKey(): KeyEvent8086? = keyQueue.firstOrNull()

    fun pollQueuedKey(): KeyEvent8086? = keyQueue.removeFirstOrNull()

    fun flushKeys() {
        keyQueue.clear()
    }

    private fun decodeDisplayChar(byteVal: Int): Char {
        val b = byteVal and 0xFF
        return when {
            b == 0x00 || b == 0x20 -> ' '
            b in 32..126 -> b.toChar()
            else -> '.'
        }
    }

    fun getOutputTrimmed(): String {
        val lines = List(ROWS) { r ->
            val chars = CharArray(COLS) { c -> decodeDisplayChar(readCellChar(r, c)) }
            String(chars).trimEnd()
        }
        return lines.dropLastWhile { it.isEmpty() }.joinToString("\n")
    }

    fun snapshot(): DosConsoleSnapshot {
        val lines = ArrayList<String>(ROWS)
        val attrs = IntArray(ROWS * COLS)
        for (r in 0 until ROWS) {
            val chars = CharArray(COLS)
            for (c in 0 until COLS) {
                val p = cellPhys(r, c)
                chars[c] = decodeDisplayChar(memory.readBytePhysical(p))
                attrs[r * COLS + c] = memory.readBytePhysical(p + 1)
            }
            lines.add(String(chars))
        }
        return DosConsoleSnapshot(
            lines = lines,
            attributes = attrs,
            cursorRow = cursorRow,
            cursorCol = cursorCol,
            cursorVisible = cursorVisible,
            cursorStartScanLine = cursorStartScanLine,
            cursorEndScanLine = cursorEndScanLine,
            inputRequest = inputRequest
        )
    }

    /**
     * Restores cursor & input metadata on Step Back.
     * Note: Memory1MB.applyRollbackDeltas() already restores the exact B800:0000 VRAM bytes!
     */
    fun restoreMetadata(snap: DosConsoleSnapshot) {
        cursorRow = snap.cursorRow.coerceIn(0, ROWS - 1)
        cursorCol = snap.cursorCol.coerceIn(0, COLS - 1)
        cursorVisible = snap.cursorVisible
        cursorStartScanLine = snap.cursorStartScanLine
        cursorEndScanLine = snap.cursorEndScanLine
        inputRequest = snap.inputRequest
    }
}
