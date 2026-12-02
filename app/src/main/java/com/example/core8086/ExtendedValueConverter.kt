package com.example.core8086

/**
 * Editing/display mode for the classic emu8086 "extended value viewer" window.
 */
enum class ExtendedValueMode {
    WORD,
    BYTE
}

/**
 * Every editable field in the emu8086 "extended value viewer" window.
 */
enum class ExtendedValueField {
    HEX_H,
    HEX_L,
    BIN_H,
    BIN_L,
    OCT_H,
    OCT_L,
    DEC8_UNSIGNED_H,
    DEC8_UNSIGNED_L,
    DEC8_SIGNED_H,
    DEC8_SIGNED_L,
    ASCII_H,
    ASCII_L,
    DEC16_UNSIGNED,
    DEC16_SIGNED
}

/**
 * Canonical formatted representation of a 16-bit word (or 8-bit byte in H slot) across all bases.
 */
data class ExtendedValueDisplay(
    val wordValue: Int,
    val highByte: Int,
    val lowByte: Int,
    val hexH: String,
    val hexL: String,
    val binH: String,
    val binL: String,
    val octH: String,
    val octL: String,
    val dec8UnsignedH: String,
    val dec8UnsignedL: String,
    val dec8SignedH: String,
    val dec8SignedL: String,
    val asciiH: String,
    val asciiL: String,
    val dec16Unsigned: String,
    val dec16Signed: String
) {
    fun textFor(field: ExtendedValueField): String = when (field) {
        ExtendedValueField.HEX_H -> hexH
        ExtendedValueField.HEX_L -> hexL
        ExtendedValueField.BIN_H -> binH
        ExtendedValueField.BIN_L -> binL
        ExtendedValueField.OCT_H -> octH
        ExtendedValueField.OCT_L -> octL
        ExtendedValueField.DEC8_UNSIGNED_H -> dec8UnsignedH
        ExtendedValueField.DEC8_UNSIGNED_L -> dec8UnsignedL
        ExtendedValueField.DEC8_SIGNED_H -> dec8SignedH
        ExtendedValueField.DEC8_SIGNED_L -> dec8SignedL
        ExtendedValueField.ASCII_H -> asciiH
        ExtendedValueField.ASCII_L -> asciiL
        ExtendedValueField.DEC16_UNSIGNED -> dec16Unsigned
        ExtendedValueField.DEC16_SIGNED -> dec16Signed
    }
}

/**
 * Outcome of parsing a live draft string typed into one of the extended value viewer boxes.
 */
sealed class ExtendedFieldParseResult {
    /** Valid in-range value; [newValue] is 0..0xFFFF in WORD mode or 0..0xFF in BYTE mode. */
    data class Valid(val newValue: Int) : ExtendedFieldParseResult()

    /** Transitional editing state (empty string or standalone sign '-'/'+'); keep UI neutral. */
    data object Incomplete : ExtendedFieldParseResult()

    /** Out-of-range or syntactically invalid token; tint field pink and do not mutate CPU state. */
    data object Invalid : ExtendedFieldParseResult()
}

/**
 * Pure-Kotlin bidirectional base converter & validator matching classic emu8086's
 * "extended value viewer" math across Hex, Binary, Octal, 8-bit Unsigned/Signed Decimal,
 * ASCII, and 16-bit Unsigned/Signed Decimal.
 */
object ExtendedValueConverter {

    val WORD_REGISTERS: List<String> = listOf(
        "AX", "BX", "CX", "DX", "CS", "IP", "SS", "SP", "BP", "SI", "DI", "DS", "ES"
    )

    val BYTE_REGISTERS: List<String> = listOf(
        "AH", "AL", "BH", "BL", "CH", "CL", "DH", "DL"
    )

    // Safe printable CP437 glyphs for extended bytes 128..255 (never emits ISO control chars).
    private const val CP437_EXTENDED =
        "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒ" +
        "áíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐" +
        "└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀" +
        "αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■·"

    private val HEX_BYTE_REGEX = Regex("^[0-9A-Fa-f]{1,2}$")
    private val BIN_BYTE_REGEX = Regex("^[01]{1,8}$")
    private val OCT_BYTE_REGEX = Regex("^[0-7]{1,3}$")
    private val UNSIGNED_DEC_REGEX = Regex("^[0-9]+$")
    private val SIGNED_DEC_REGEX = Regex("^[+-]?[0-9]+$")

    fun mapToWordRegister(regName: String): String = when (val upper = regName.uppercase()) {
        "AH", "AL" -> "AX"
        "BH", "BL" -> "BX"
        "CH", "CL" -> "CX"
        "DH", "DL" -> "DX"
        else -> if (upper in WORD_REGISTERS) upper else "AX"
    }

    fun mapToByteRegister(regName: String): String = when (val upper = regName.uppercase()) {
        in BYTE_REGISTERS -> upper
        "AX" -> "AL"
        "BX" -> "BL"
        "CX" -> "CL"
        "DX" -> "DL"
        else -> "AL"
    }

    fun readRegisterValue(regs: CpuStateSnapshot, regName: String): Int = when (regName.uppercase()) {
        "AX" -> regs.ax
        "AH" -> regs.ah
        "AL" -> regs.al
        "BX" -> regs.bx
        "BH" -> regs.bh
        "BL" -> regs.bl
        "CX" -> regs.cx
        "CH" -> regs.ch
        "CL" -> regs.cl
        "DX" -> regs.dx
        "DH" -> regs.dh
        "DL" -> regs.dl
        "CS" -> regs.cs
        "IP" -> regs.ip
        "SS" -> regs.ss
        "SP" -> regs.sp
        "BP" -> regs.bp
        "SI" -> regs.si
        "DI" -> regs.di
        "DS" -> regs.ds
        "ES" -> regs.es
        else -> 0
    }

    // --- Canonical Display Formatting ---

    fun formatHexByte(byteVal: Int): String = (byteVal and 0xFF).toString(16).uppercase().padStart(2, '0')

    fun formatBinByte(byteVal: Int): String = (byteVal and 0xFF).toString(2).padStart(8, '0')

    fun formatOctByte(byteVal: Int): String = (byteVal and 0xFF).toString(8).padStart(3, '0')

    fun formatDec8Unsigned(byteVal: Int): String = (byteVal and 0xFF).toString()

    fun formatDec8Signed(byteVal: Int): String = (byteVal and 0xFF).toByte().toInt().toString()

    fun formatAsciiByte(byteVal: Int): String {
        val b = byteVal and 0xFF
        return when {
            b in 32..126 -> b.toChar().toString()
            b in 128..255 -> CP437_EXTENDED[b - 128].toString()
            else -> ""
        }
    }

    fun formatDec16Unsigned(wordVal: Int): String = (wordVal and 0xFFFF).toString()

    fun formatDec16Signed(wordVal: Int): String = (wordVal and 0xFFFF).toShort().toInt().toString()

    fun fromWord(wordValue: Int): ExtendedValueDisplay {
        val masked = wordValue and 0xFFFF
        val h = (masked ushr 8) and 0xFF
        val l = masked and 0xFF
        return ExtendedValueDisplay(
            wordValue = masked,
            highByte = h,
            lowByte = l,
            hexH = formatHexByte(h),
            hexL = formatHexByte(l),
            binH = formatBinByte(h),
            binL = formatBinByte(l),
            octH = formatOctByte(h),
            octL = formatOctByte(l),
            dec8UnsignedH = formatDec8Unsigned(h),
            dec8UnsignedL = formatDec8Unsigned(l),
            dec8SignedH = formatDec8Signed(h),
            dec8SignedL = formatDec8Signed(l),
            asciiH = formatAsciiByte(h),
            asciiL = formatAsciiByte(l),
            dec16Unsigned = formatDec16Unsigned(masked),
            dec16Signed = formatDec16Signed(masked)
        )
    }

    /**
     * Formats an 8-bit register value into the H (primary single-column) slots for BYTE mode.
     */
    fun fromByte(byteValue: Int): ExtendedValueDisplay {
        val b = byteValue and 0xFF
        return ExtendedValueDisplay(
            wordValue = b,
            highByte = b,
            lowByte = 0,
            hexH = formatHexByte(b),
            hexL = "",
            binH = formatBinByte(b),
            binL = "",
            octH = formatOctByte(b),
            octL = "",
            dec8UnsignedH = formatDec8Unsigned(b),
            dec8UnsignedL = "",
            dec8SignedH = formatDec8Signed(b),
            dec8SignedL = "",
            asciiH = formatAsciiByte(b),
            asciiL = "",
            dec16Unsigned = b.toString(),
            dec16Signed = b.toByte().toInt().toString()
        )
    }

    // --- Live Parsing & Validation ---

    fun parseFieldEdit(
        field: ExtendedValueField,
        rawInput: String,
        currentValue: Int,
        mode: ExtendedValueMode = ExtendedValueMode.WORD,
        previousText: String = ""
    ): ExtendedFieldParseResult {
        if (mode == ExtendedValueMode.BYTE) {
            val byteResult = when (field) {
                ExtendedValueField.HEX_H -> parseByteHex(rawInput)
                ExtendedValueField.BIN_H -> parseByteBin(rawInput)
                ExtendedValueField.OCT_H -> parseByteOct(rawInput)
                ExtendedValueField.DEC8_UNSIGNED_H -> parseByteDecUnsigned(rawInput)
                ExtendedValueField.DEC8_SIGNED_H -> parseByteDecSigned(rawInput)
                ExtendedValueField.ASCII_H -> parseByteAscii(rawInput, previousText)
                else -> ExtendedFieldParseResult.Invalid
            }
            return byteResult
        }

        val currentWord = currentValue and 0xFFFF
        return when (field) {
            ExtendedValueField.HEX_H -> mergeHighByte(currentWord, parseByteHex(rawInput))
            ExtendedValueField.HEX_L -> mergeLowByte(currentWord, parseByteHex(rawInput))
            ExtendedValueField.BIN_H -> mergeHighByte(currentWord, parseByteBin(rawInput))
            ExtendedValueField.BIN_L -> mergeLowByte(currentWord, parseByteBin(rawInput))
            ExtendedValueField.OCT_H -> mergeHighByte(currentWord, parseByteOct(rawInput))
            ExtendedValueField.OCT_L -> mergeLowByte(currentWord, parseByteOct(rawInput))
            ExtendedValueField.DEC8_UNSIGNED_H -> mergeHighByte(currentWord, parseByteDecUnsigned(rawInput))
            ExtendedValueField.DEC8_UNSIGNED_L -> mergeLowByte(currentWord, parseByteDecUnsigned(rawInput))
            ExtendedValueField.DEC8_SIGNED_H -> mergeHighByte(currentWord, parseByteDecSigned(rawInput))
            ExtendedValueField.DEC8_SIGNED_L -> mergeLowByte(currentWord, parseByteDecSigned(rawInput))
            ExtendedValueField.ASCII_H -> mergeHighByte(currentWord, parseByteAscii(rawInput, previousText))
            ExtendedValueField.ASCII_L -> mergeLowByte(currentWord, parseByteAscii(rawInput, previousText))
            ExtendedValueField.DEC16_UNSIGNED -> parseWordDecUnsigned(rawInput)
            ExtendedValueField.DEC16_SIGNED -> parseWordDecSigned(rawInput)
        }
    }

    /**
     * Extracts the single newly typed character when a user types into a 1-char ASCII box.
     */
    fun extractAsciiChar(rawInput: String, previousText: String = ""): Char? {
        if (rawInput.isEmpty()) return null
        if (rawInput.length == 1) return rawInput[0]
        if (previousText.length == 1) {
            if (rawInput.startsWith(previousText)) return rawInput.last()
            if (rawInput.endsWith(previousText)) return rawInput.first()
        }
        return rawInput.last()
    }

    private fun mergeHighByte(currentWord: Int, byteRes: ExtendedFieldParseResult): ExtendedFieldParseResult =
        when (byteRes) {
            is ExtendedFieldParseResult.Valid ->
                ExtendedFieldParseResult.Valid(((byteRes.newValue and 0xFF) shl 8) or (currentWord and 0x00FF))
            ExtendedFieldParseResult.Incomplete -> ExtendedFieldParseResult.Incomplete
            ExtendedFieldParseResult.Invalid -> ExtendedFieldParseResult.Invalid
        }

    private fun mergeLowByte(currentWord: Int, byteRes: ExtendedFieldParseResult): ExtendedFieldParseResult =
        when (byteRes) {
            is ExtendedFieldParseResult.Valid ->
                ExtendedFieldParseResult.Valid((currentWord and 0xFF00) or (byteRes.newValue and 0x00FF))
            ExtendedFieldParseResult.Incomplete -> ExtendedFieldParseResult.Incomplete
            ExtendedFieldParseResult.Invalid -> ExtendedFieldParseResult.Invalid
        }

    private fun parseByteHex(raw: String): ExtendedFieldParseResult {
        var s = raw.trim()
        if (s.isEmpty()) return ExtendedFieldParseResult.Incomplete
        if (s.endsWith("h", ignoreCase = true) && s.length > 1) s = s.dropLast(1)
        if (s.startsWith("0x", ignoreCase = true) && s.length > 2) s = s.substring(2)
        if (!HEX_BYTE_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toIntOrNull(16) ?: return ExtendedFieldParseResult.Invalid
        return if (v in 0..0xFF) ExtendedFieldParseResult.Valid(v) else ExtendedFieldParseResult.Invalid
    }

    private fun parseByteBin(raw: String): ExtendedFieldParseResult {
        var s = raw.trim().replace(" ", "").replace("_", "")
        if (s.isEmpty()) return ExtendedFieldParseResult.Incomplete
        if (s.endsWith("b", ignoreCase = true) && s.length > 1) s = s.dropLast(1)
        if (!BIN_BYTE_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toIntOrNull(2) ?: return ExtendedFieldParseResult.Invalid
        return if (v in 0..0xFF) ExtendedFieldParseResult.Valid(v) else ExtendedFieldParseResult.Invalid
    }

    private fun parseByteOct(raw: String): ExtendedFieldParseResult {
        var s = raw.trim()
        if (s.isEmpty()) return ExtendedFieldParseResult.Incomplete
        if ((s.endsWith("o", ignoreCase = true) || s.endsWith("q", ignoreCase = true)) && s.length > 1) {
            s = s.dropLast(1)
        }
        if (!OCT_BYTE_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toIntOrNull(8) ?: return ExtendedFieldParseResult.Invalid
        return if (v in 0..0xFF) ExtendedFieldParseResult.Valid(v) else ExtendedFieldParseResult.Invalid
    }

    private fun parseByteDecUnsigned(raw: String): ExtendedFieldParseResult {
        val s = raw.trim()
        if (s.isEmpty()) return ExtendedFieldParseResult.Incomplete
        if (!UNSIGNED_DEC_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toLongOrNull(10) ?: return ExtendedFieldParseResult.Invalid
        return if (v in 0L..255L) ExtendedFieldParseResult.Valid(v.toInt()) else ExtendedFieldParseResult.Invalid
    }

    private fun parseByteDecSigned(raw: String): ExtendedFieldParseResult {
        val s = raw.trim()
        if (s.isEmpty() || s == "-" || s == "+") return ExtendedFieldParseResult.Incomplete
        if (!SIGNED_DEC_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toLongOrNull(10) ?: return ExtendedFieldParseResult.Invalid
        return if (v in -128L..127L) {
            ExtendedFieldParseResult.Valid(v.toInt() and 0xFF)
        } else {
            ExtendedFieldParseResult.Invalid
        }
    }

    private fun parseByteAscii(raw: String, previousText: String): ExtendedFieldParseResult {
        if (raw.isEmpty()) return ExtendedFieldParseResult.Incomplete
        val ch = extractAsciiChar(raw, previousText) ?: return ExtendedFieldParseResult.Incomplete
        val code = ch.code
        if (code in 0..255) return ExtendedFieldParseResult.Valid(code and 0xFF)
        val cp437Idx = CP437_EXTENDED.indexOf(ch)
        return if (cp437Idx >= 0) {
            ExtendedFieldParseResult.Valid(128 + cp437Idx)
        } else {
            ExtendedFieldParseResult.Invalid
        }
    }

    private fun parseWordDecUnsigned(raw: String): ExtendedFieldParseResult {
        val s = raw.trim()
        if (s.isEmpty()) return ExtendedFieldParseResult.Incomplete
        if (!UNSIGNED_DEC_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toLongOrNull(10) ?: return ExtendedFieldParseResult.Invalid
        return if (v in 0L..65535L) ExtendedFieldParseResult.Valid(v.toInt()) else ExtendedFieldParseResult.Invalid
    }

    private fun parseWordDecSigned(raw: String): ExtendedFieldParseResult {
        val s = raw.trim()
        if (s.isEmpty() || s == "-" || s == "+") return ExtendedFieldParseResult.Incomplete
        if (!SIGNED_DEC_REGEX.matches(s)) return ExtendedFieldParseResult.Invalid
        val v = s.toLongOrNull(10) ?: return ExtendedFieldParseResult.Invalid
        return if (v in -32768L..32767L) {
            ExtendedFieldParseResult.Valid(v.toInt() and 0xFFFF)
        } else {
            ExtendedFieldParseResult.Invalid
        }
    }
}
