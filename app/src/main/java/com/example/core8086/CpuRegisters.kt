package com.example.core8086

/**
 * Immutable snapshot of all 16-bit Intel 8086 registers and the 16-bit FLAGS register.
 */
data class CpuStateSnapshot(
    val ax: Int = 0,
    val bx: Int = 0,
    val cx: Int = 0,
    val dx: Int = 0,
    val cs: Int = 0x0100,
    val ip: Int = 0x0100,
    val ss: Int = 0x0100,
    val sp: Int = 0xFFFE,
    val bp: Int = 0,
    val si: Int = 0,
    val di: Int = 0,
    val ds: Int = 0x0100,
    val es: Int = 0x0100,
    val flags: Int = CpuRegisters.DEFAULT_FLAGS
) {
    val ah: Int get() = (ax ushr 8) and 0xFF
    val al: Int get() = ax and 0xFF
    val bh: Int get() = (bx ushr 8) and 0xFF
    val bl: Int get() = bx and 0xFF
    val ch: Int get() = (cx ushr 8) and 0xFF
    val cl: Int get() = cx and 0xFF
    val dh: Int get() = (dx ushr 8) and 0xFF
    val dl: Int get() = dx and 0xFF

    val cf: Boolean get() = (flags and CpuRegisters.MASK_CF) != 0
    val pf: Boolean get() = (flags and CpuRegisters.MASK_PF) != 0
    val af: Boolean get() = (flags and CpuRegisters.MASK_AF) != 0
    val zf: Boolean get() = (flags and CpuRegisters.MASK_ZF) != 0
    val sf: Boolean get() = (flags and CpuRegisters.MASK_SF) != 0
    val tf: Boolean get() = (flags and CpuRegisters.MASK_TF) != 0
    val intf: Boolean get() = (flags and CpuRegisters.MASK_IF) != 0
    val df: Boolean get() = (flags and CpuRegisters.MASK_DF) != 0
    val of: Boolean get() = (flags and CpuRegisters.MASK_OF) != 0

    fun changedRegistersFrom(previous: CpuStateSnapshot?): Set<String> {
        if (previous == null) return emptySet()
        val changed = mutableSetOf<String>()
        if (ah != previous.ah) changed += "AH"
        if (al != previous.al) changed += "AL"
        if (ax != previous.ax) changed += "AX"
        if (bh != previous.bh) changed += "BH"
        if (bl != previous.bl) changed += "BL"
        if (bx != previous.bx) changed += "BX"
        if (ch != previous.ch) changed += "CH"
        if (cl != previous.cl) changed += "CL"
        if (cx != previous.cx) changed += "CX"
        if (dh != previous.dh) changed += "DH"
        if (dl != previous.dl) changed += "DL"
        if (dx != previous.dx) changed += "DX"
        if (cs != previous.cs) changed += "CS"
        if (ip != previous.ip) changed += "IP"
        if (ss != previous.ss) changed += "SS"
        if (sp != previous.sp) changed += "SP"
        if (bp != previous.bp) changed += "BP"
        if (si != previous.si) changed += "SI"
        if (di != previous.di) changed += "DI"
        if (ds != previous.ds) changed += "DS"
        if (es != previous.es) changed += "ES"
        if (flags != previous.flags) changed += "FLAGS"
        return changed
    }
}

/**
 * Mutable 16-bit Intel 8086 CPU register file with linked 8-bit High/Low access and hardware-accurate FLAGS.
 */
class CpuRegisters {
    companion object {
        const val MASK_CF = 0x0001 // Bit 0: Carry
        const val MASK_PF = 0x0004 // Bit 2: Parity
        const val MASK_AF = 0x0010 // Bit 4: Auxiliary Carry
        const val MASK_ZF = 0x0040 // Bit 6: Zero
        const val MASK_SF = 0x0080 // Bit 7: Sign
        const val MASK_TF = 0x0100 // Bit 8: Trap
        const val MASK_IF = 0x0200 // Bit 9: Interrupt Enable
        const val MASK_DF = 0x0400 // Bit 10: Direction
        const val MASK_OF = 0x0800 // Bit 11: Overflow

        // On real 8086, reserved bits 12..15 are 1 and bit 1 is 1; IF=1 by default
        const val RESERVED_ONE_BITS = 0xF002
        const val DEFAULT_FLAGS = 0x0202 // IF=1, bit 1=1 (matches emu8086 display)

        fun computeParityEven(lowByte: Int): Boolean {
            var v = lowByte and 0xFF
            var bits = 0
            while (v != 0) {
                bits += v and 1
                v = v ushr 1
            }
            return (bits % 2) == 0
        }

        /**
         * Parses user input in Hex (e.g., "1A2B", "0x1A2B", "1A2Bh"), Binary ("1010b"),
         * Unsigned Decimal ("255d" or "255" when decMode), or Signed Decimal ("-5").
         */
        fun parseNumericInput(raw: String, preferHex: Boolean = true): Int? {
            val s = raw.trim().replace("_", "").replace(" ", "")
            if (s.isEmpty()) return null
            return try {
                when {
                    s.startsWith("0x", ignoreCase = true) -> s.substring(2).toLong(16).toInt()
                    s.endsWith("h", ignoreCase = true) -> s.dropLast(1).toLong(16).toInt()
                    s.startsWith("0b", ignoreCase = true) && s.length > 2 && s.substring(2).all { it == '0' || it == '1' } ->
                        s.substring(2).toLong(2).toInt()
                    s.endsWith("b", ignoreCase = true) && s.length > 1 && s.dropLast(1).all { it == '0' || it == '1' } && !preferHex ->
                        s.dropLast(1).toLong(2).toInt()
                    s.endsWith("b", ignoreCase = true) && s.length > 4 && s.dropLast(1).all { it == '0' || it == '1' } ->
                        s.dropLast(1).toLong(2).toInt()
                    s.endsWith("d", ignoreCase = true) && s.length > 1 && s.dropLast(1).all { it.isDigit() } && !preferHex ->
                        s.dropLast(1).toLong(10).toInt()
                    s.startsWith("-") || s.startsWith("+") -> s.toLong(10).toInt()
                    s.length == 3 && s.startsWith("'") && s.endsWith("'") -> s[1].code
                    preferHex -> s.toLong(16).toInt()
                    else -> s.toLong(10).toInt()
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }

    var ax: Int = 0
        set(value) { field = value and 0xFFFF }
    var bx: Int = 0
        set(value) { field = value and 0xFFFF }
    var cx: Int = 0
        set(value) { field = value and 0xFFFF }
    var dx: Int = 0
        set(value) { field = value and 0xFFFF }

    var cs: Int = 0x0100
        set(value) { field = value and 0xFFFF }
    var ip: Int = 0x0100
        set(value) { field = value and 0xFFFF }
    var ss: Int = 0x0100
        set(value) { field = value and 0xFFFF }
    var sp: Int = 0xFFFE
        set(value) { field = value and 0xFFFF }
    var bp: Int = 0
        set(value) { field = value and 0xFFFF }
    var si: Int = 0
        set(value) { field = value and 0xFFFF }
    var di: Int = 0
        set(value) { field = value and 0xFFFF }
    var ds: Int = 0x0100
        set(value) { field = value and 0xFFFF }
    var es: Int = 0x0100
        set(value) { field = value and 0xFFFF }

    var flags: Int = DEFAULT_FLAGS
        set(value) {
            field = (value and 0x0FD5) or 0x0002
        }

    // Linked 8-bit High/Low accessors
    var ah: Int
        get() = (ax ushr 8) and 0xFF
        set(value) { ax = (ax and 0x00FF) or ((value and 0xFF) shl 8) }
    var al: Int
        get() = ax and 0xFF
        set(value) { ax = (ax and 0xFF00) or (value and 0xFF) }

    var bh: Int
        get() = (bx ushr 8) and 0xFF
        set(value) { bx = (bx and 0x00FF) or ((value and 0xFF) shl 8) }
    var bl: Int
        get() = bx and 0xFF
        set(value) { bx = (bx and 0xFF00) or (value and 0xFF) }

    var ch: Int
        get() = (cx ushr 8) and 0xFF
        set(value) { cx = (cx and 0x00FF) or ((value and 0xFF) shl 8) }
    var cl: Int
        get() = cx and 0xFF
        set(value) { cx = (cx and 0xFF00) or (value and 0xFF) }

    var dh: Int
        get() = (dx ushr 8) and 0xFF
        set(value) { dx = (dx and 0x00FF) or ((value and 0xFF) shl 8) }
    var dl: Int
        get() = dx and 0xFF
        set(value) { dx = (dx and 0xFF00) or (value and 0xFF) }

    // Flag bit accessors
    var cf: Boolean
        get() = (flags and MASK_CF) != 0
        set(value) { setFlagBit(MASK_CF, value) }
    var pf: Boolean
        get() = (flags and MASK_PF) != 0
        set(value) { setFlagBit(MASK_PF, value) }
    var af: Boolean
        get() = (flags and MASK_AF) != 0
        set(value) { setFlagBit(MASK_AF, value) }
    var zf: Boolean
        get() = (flags and MASK_ZF) != 0
        set(value) { setFlagBit(MASK_ZF, value) }
    var sf: Boolean
        get() = (flags and MASK_SF) != 0
        set(value) { setFlagBit(MASK_SF, value) }
    var tf: Boolean
        get() = (flags and MASK_TF) != 0
        set(value) { setFlagBit(MASK_TF, value) }
    var intf: Boolean
        get() = (flags and MASK_IF) != 0
        set(value) { setFlagBit(MASK_IF, value) }
    var df: Boolean
        get() = (flags and MASK_DF) != 0
        set(value) { setFlagBit(MASK_DF, value) }
    var of: Boolean
        get() = (flags and MASK_OF) != 0
        set(value) { setFlagBit(MASK_OF, value) }

    private fun setFlagBit(mask: Int, on: Boolean) {
        flags = if (on) (flags or mask) else (flags and mask.inv())
    }

    fun updateSZP(result: Int, isWord: Boolean) {
        val masked = if (isWord) (result and 0xFFFF) else (result and 0xFF)
        zf = masked == 0
        sf = if (isWord) (masked and 0x8000) != 0 else (masked and 0x80) != 0
        pf = computeParityEven(masked and 0xFF)
    }

    fun getRegisterByName(name: String): Int = when (name.uppercase()) {
        "AX" -> ax
        "BX" -> bx
        "CX" -> cx
        "DX" -> dx
        "AH" -> ah
        "AL" -> al
        "BH" -> bh
        "BL" -> bl
        "CH" -> ch
        "CL" -> cl
        "DH" -> dh
        "DL" -> dl
        "CS" -> cs
        "IP" -> ip
        "SS" -> ss
        "SP" -> sp
        "BP" -> bp
        "SI" -> si
        "DI" -> di
        "DS" -> ds
        "ES" -> es
        "FLAGS" -> flags
        else -> 0
    }

    fun setRegisterByName(name: String, value: Int) {
        when (name.uppercase()) {
            "AX" -> ax = value
            "BX" -> bx = value
            "CX" -> cx = value
            "DX" -> dx = value
            "AH" -> ah = value
            "AL" -> al = value
            "BH" -> bh = value
            "BL" -> bl = value
            "CH" -> ch = value
            "CL" -> cl = value
            "DH" -> dh = value
            "DL" -> dl = value
            "CS" -> cs = value
            "IP" -> ip = value
            "SS" -> ss = value
            "SP" -> sp = value
            "BP" -> bp = value
            "SI" -> si = value
            "DI" -> di = value
            "DS" -> ds = value
            "ES" -> es = value
            "FLAGS" -> flags = value
        }
    }

    fun setFlagByName(name: String, value: Boolean) {
        when (name.uppercase()) {
            "CF" -> cf = value
            "PF" -> pf = value
            "AF" -> af = value
            "ZF" -> zf = value
            "SF" -> sf = value
            "TF" -> tf = value
            "IF" -> intf = value
            "DF" -> df = value
            "OF" -> of = value
        }
    }

    fun toggleFlagByName(name: String) {
        when (name.uppercase()) {
            "CF" -> cf = !cf
            "PF" -> pf = !pf
            "AF" -> af = !af
            "ZF" -> zf = !zf
            "SF" -> sf = !sf
            "TF" -> tf = !tf
            "IF" -> intf = !intf
            "DF" -> df = !df
            "OF" -> of = !of
        }
    }

    fun reset(
        cs: Int = 0x0100,
        ip: Int = 0x0100,
        ds: Int = 0x0100,
        es: Int = 0x0100,
        ss: Int = 0x0100,
        sp: Int = 0xFFFE
    ) {
        ax = 0
        bx = 0
        cx = 0
        dx = 0
        bp = 0
        si = 0
        di = 0
        this.cs = cs
        this.ip = ip
        this.ds = ds
        this.es = es
        this.ss = ss
        this.sp = sp
        flags = DEFAULT_FLAGS
    }

    fun snapshot(): CpuStateSnapshot = CpuStateSnapshot(
        ax = ax, bx = bx, cx = cx, dx = dx,
        cs = cs, ip = ip, ss = ss, sp = sp,
        bp = bp, si = si, di = di, ds = ds, es = es,
        flags = flags
    )

    fun restore(snap: CpuStateSnapshot) {
        ax = snap.ax
        bx = snap.bx
        cx = snap.cx
        dx = snap.dx
        cs = snap.cs
        ip = snap.ip
        ss = snap.ss
        sp = snap.sp
        bp = snap.bp
        si = snap.si
        di = snap.di
        ds = snap.ds
        es = snap.es
        flags = snap.flags
    }
}
