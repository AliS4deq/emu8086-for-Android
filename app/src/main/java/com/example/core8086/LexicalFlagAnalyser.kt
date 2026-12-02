package com.example.core8086

/**
 * Pure Kotlin replica of emu8086's "lexical flag analyser".
 * Computes the exact aligned monospace description lines from live 8086 CPU flags.
 */
object LexicalFlagAnalyser {

    data class Section(
        val header: String?,
        val lines: List<String>
    )

    fun analyze(regs: CpuStateSnapshot): List<Section> {
        val unsignedLine1 = if (!regs.cf) {
            "not below        (CF=0)"
        } else {
            "below            (CF=1)"
        }
        val unsignedLine2 = if (!regs.cf && !regs.zf) {
            "    above        (CF=0 and ZF=0)"
        } else {
            "not above        (CF=1 or ZF=1)"
        }

        val signedLine1 = if (regs.sf == regs.of) {
            "not less         (SF=OF)"
        } else {
            "less             (SF<>OF)"
        }
        val signedLine2 = if (regs.sf == regs.of && !regs.zf) {
            "  greater        (SF=OF and ZF=0)"
        } else {
            "not greater      (SF<>OF or ZF=1)"
        }

        val individualLines = listOf(
            if (!regs.zf) "not equal        (ZF=0)" else "equal            (ZF=1)",
            if (!regs.sf) "positive         (SF=0)" else "negative         (SF=1)",
            if (!regs.of) "no overflow      (OF=0)" else "overflow         (OF=1)",
            if (!regs.pf) "parity odd       (PF=0)" else "parity even      (PF=1)",
            if (!regs.af) "not aux carry    (AF=0)" else "aux carry        (AF=1)",
            if (regs.intf) "hw-int enabled   (IF=1)" else "hw-int disabled  (IF=0)",
            if (!regs.df) "forward dir      (DF=0)" else "backward dir     (DF=1)"
        )

        return listOf(
            Section("=== unsigned ===", listOf(unsignedLine1, unsignedLine2)),
            Section("=== signed ===", listOf(signedLine1, signedLine2)),
            Section(null, individualLines)
        )
    }

    fun formatFullText(regs: CpuStateSnapshot): String {
        val sections = analyze(regs)
        return buildString {
            sections.forEachIndexed { idx, sec ->
                if (idx > 0) append('\n')
                if (sec.header != null) {
                    append(sec.header).append('\n')
                }
                sec.lines.forEachIndexed { lineIdx, line ->
                    append(line)
                    if (idx < sections.lastIndex || lineIdx < sec.lines.lastIndex) {
                        append('\n')
                    }
                }
            }
        }
    }
}
