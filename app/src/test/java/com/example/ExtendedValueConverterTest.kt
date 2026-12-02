package com.example

import com.example.core8086.CpuRegisters
import com.example.core8086.ExtendedFieldParseResult
import com.example.core8086.ExtendedValueConverter
import com.example.core8086.ExtendedValueField
import com.example.core8086.ExtendedValueMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedValueConverterTest {

    @Test
    fun testCase1_zeroWordDisplay() {
        val d = ExtendedValueConverter.fromWord(0x0000)
        assertEquals("00", d.hexH)
        assertEquals("00000000", d.binH)
        assertEquals("000", d.octH)
        assertEquals("0", d.dec8UnsignedH)
        assertEquals("0", d.dec8SignedH)
        assertEquals("", d.asciiH)

        assertEquals("00", d.hexL)
        assertEquals("00000000", d.binL)
        assertEquals("000", d.octL)
        assertEquals("0", d.dec8UnsignedL)
        assertEquals("0", d.dec8SignedL)
        assertEquals("", d.asciiL)

        assertEquals("0", d.dec16Unsigned)
        assertEquals("0", d.dec16Signed)
    }

    @Test
    fun testCase2_allOnes0xFFFFDisplay() {
        val d = ExtendedValueConverter.fromWord(0xFFFF)
        assertEquals("FF", d.hexH)
        assertEquals("11111111", d.binH)
        assertEquals("377", d.octH)
        assertEquals("255", d.dec8UnsignedH)
        assertEquals("-1", d.dec8SignedH)

        assertEquals("FF", d.hexL)
        assertEquals("11111111", d.binL)
        assertEquals("377", d.octL)
        assertEquals("255", d.dec8UnsignedL)
        assertEquals("-1", d.dec8SignedL)

        assertEquals("65535", d.dec16Unsigned)
        assertEquals("-1", d.dec16Signed)
    }

    @Test
    fun testCase3_minSigned16Bit0x8000Display() {
        val d = ExtendedValueConverter.fromWord(0x8000)
        assertEquals("80", d.hexH)
        assertEquals("10000000", d.binH)
        assertEquals("200", d.octH)
        assertEquals("128", d.dec8UnsignedH)
        assertEquals("-128", d.dec8SignedH)

        assertEquals("00", d.hexL)
        assertEquals("00000000", d.binL)
        assertEquals("000", d.octL)
        assertEquals("0", d.dec8UnsignedL)
        assertEquals("0", d.dec8SignedL)

        assertEquals("32768", d.dec16Unsigned)
        assertEquals("-32768", d.dec16Signed)
    }

    @Test
    fun testCase4_maxSigned16Bit0x7FFFDisplay() {
        val d = ExtendedValueConverter.fromWord(0x7FFF)
        assertEquals("7F", d.hexH)
        assertEquals("01111111", d.binH)
        assertEquals("177", d.octH)
        assertEquals("127", d.dec8UnsignedH)
        assertEquals("127", d.dec8SignedH)

        assertEquals("FF", d.hexL)
        assertEquals("11111111", d.binL)
        assertEquals("377", d.octL)
        assertEquals("255", d.dec8UnsignedL)
        assertEquals("-1", d.dec8SignedL)

        assertEquals("32767", d.dec16Unsigned)
        assertEquals("32767", d.dec16Signed)
    }

    @Test
    fun testCase5_asciiDisplayAndLiveEditLowByteToZ() {
        val initial = ExtendedValueConverter.fromWord(0x4161)
        assertEquals("A", initial.asciiH)
        assertEquals("65", initial.dec8UnsignedH)
        assertEquals("a", initial.asciiL)
        assertEquals("97", initial.dec8UnsignedL)

        // Typing 'Z' directly or appending 'Z' to existing 'a' ("aZ") both produce 0x415A
        val resSingle = ExtendedValueConverter.parseFieldEdit(
            field = ExtendedValueField.ASCII_L,
            rawInput = "Z",
            currentValue = 0x4161,
            mode = ExtendedValueMode.WORD,
            previousText = "a"
        )
        assertEquals(ExtendedFieldParseResult.Valid(0x415A), resSingle)

        val resAppended = ExtendedValueConverter.parseFieldEdit(
            field = ExtendedValueField.ASCII_L,
            rawInput = "aZ",
            currentValue = 0x4161,
            mode = ExtendedValueMode.WORD,
            previousText = "a"
        )
        assertEquals(ExtendedFieldParseResult.Valid(0x415A), resAppended)

        val updated = ExtendedValueConverter.fromWord(0x415A)
        assertEquals("41", updated.hexH)
        assertEquals("A", updated.asciiH)
        assertEquals("5A", updated.hexL)
        assertEquals("01011010", updated.binL)
        assertEquals("132", updated.octL)
        assertEquals("90", updated.dec8UnsignedL)
        assertEquals("90", updated.dec8SignedL)
        assertEquals("Z", updated.asciiL)
    }

    @Test
    fun testCase6_editSigned16BitToNegative50Produces0xFFCE() {
        val regs = CpuRegisters()
        regs.ax = 0x1234

        // Intermediate '-' while typing must be Incomplete (no error, no mutation)
        val minusOnly = ExtendedValueConverter.parseFieldEdit(
            field = ExtendedValueField.DEC16_SIGNED,
            rawInput = "-",
            currentValue = regs.ax,
            mode = ExtendedValueMode.WORD
        )
        assertEquals(ExtendedFieldParseResult.Incomplete, minusOnly)
        assertEquals(0x1234, regs.ax)

        val res = ExtendedValueConverter.parseFieldEdit(
            field = ExtendedValueField.DEC16_SIGNED,
            rawInput = "-50",
            currentValue = regs.ax,
            mode = ExtendedValueMode.WORD
        )
        assertEquals(ExtendedFieldParseResult.Valid(0xFFCE), res)
        regs.ax = (res as ExtendedFieldParseResult.Valid).newValue
        assertEquals(0xFFCE, regs.ax)

        val d = ExtendedValueConverter.fromWord(regs.ax)
        assertEquals("FF", d.hexH)
        assertEquals("CE", d.hexL)
        assertEquals("11001110", d.binL)
        assertEquals("316", d.octL)
        assertEquals("206", d.dec8UnsignedL)
        assertEquals("-50", d.dec8SignedL)
        assertEquals("65486", d.dec16Unsigned)
        assertEquals("-50", d.dec16Signed)
    }

    @Test
    fun testCase7_rejectInvalidAndOutOfRangeInputsWithoutMutatingRegister() {
        val regs = CpuRegisters()
        regs.bx = 0x1234

        val invalidCases = listOf(
            ExtendedValueField.DEC8_UNSIGNED_L to "256",
            ExtendedValueField.DEC8_UNSIGNED_H to "300",
            ExtendedValueField.DEC8_SIGNED_L to "128",
            ExtendedValueField.DEC8_SIGNED_H to "-129",
            ExtendedValueField.OCT_L to "400",
            ExtendedValueField.OCT_H to "8",
            ExtendedValueField.BIN_L to "2",
            ExtendedValueField.BIN_H to "101010101",
            ExtendedValueField.HEX_L to "1FF",
            ExtendedValueField.HEX_H to "GG",
            ExtendedValueField.DEC16_SIGNED to "-32769",
            ExtendedValueField.DEC16_SIGNED to "32768",
            ExtendedValueField.DEC16_UNSIGNED to "65536",
            ExtendedValueField.DEC16_UNSIGNED to "-1"
        )

        for ((field, badInput) in invalidCases) {
            val result = ExtendedValueConverter.parseFieldEdit(
                field = field,
                rawInput = badInput,
                currentValue = regs.bx,
                mode = ExtendedValueMode.WORD
            )
            assertEquals("Expected Invalid for $field = '$badInput'", ExtendedFieldParseResult.Invalid, result)
            assertEquals("Register must remain untouched on invalid input '$badInput'", 0x1234, regs.bx)
        }
    }

    @Test
    fun testByteModeEditingSuffixLeniencyAndRegisterMapping() {
        assertEquals("AX", ExtendedValueConverter.mapToWordRegister("AH"))
        assertEquals("AX", ExtendedValueConverter.mapToWordRegister("AL"))
        assertEquals("DX", ExtendedValueConverter.mapToWordRegister("DH"))
        assertEquals("CS", ExtendedValueConverter.mapToWordRegister("CS"))

        assertEquals("AL", ExtendedValueConverter.mapToByteRegister("AX"))
        assertEquals("BL", ExtendedValueConverter.mapToByteRegister("BX"))
        assertEquals("AL", ExtendedValueConverter.mapToByteRegister("CS"))
        assertEquals("CH", ExtendedValueConverter.mapToByteRegister("CH"))

        // Suffix leniency in hex/bin/oct and negative 8-bit signed in BYTE mode
        assertEquals(
            ExtendedFieldParseResult.Valid(0x5A),
            ExtendedValueConverter.parseFieldEdit(ExtendedValueField.HEX_H, "5ah", 0x00, ExtendedValueMode.BYTE)
        )
        assertEquals(
            ExtendedFieldParseResult.Valid(0x5A),
            ExtendedValueConverter.parseFieldEdit(ExtendedValueField.BIN_H, "0101 1010b", 0x00, ExtendedValueMode.BYTE)
        )
        assertEquals(
            ExtendedFieldParseResult.Valid(0x5A),
            ExtendedValueConverter.parseFieldEdit(ExtendedValueField.OCT_H, "132o", 0x00, ExtendedValueMode.BYTE)
        )
        assertEquals(
            ExtendedFieldParseResult.Valid(0xCE),
            ExtendedValueConverter.parseFieldEdit(ExtendedValueField.DEC8_SIGNED_H, "-50", 0x00, ExtendedValueMode.BYTE)
        )
        // Extended ASCII bytes 128..255 must safely format to single non-empty glyphs without crashing
        for (b in 128..255) {
            val glyph = ExtendedValueConverter.formatAsciiByte(b)
            assertTrue("Expected visible glyph for byte $b", glyph.length == 1)
        }
    }
}
