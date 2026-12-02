package com.example.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.Emu8086Colors

/**
 * Exact emu8086 syntax highlighter VisualTransformation:
 * - Instructions / Opcodes: Blue (#0000FF)
 * - Registers: Dark Red (#A00000)
 * - Comments (; ...): Green (#008000)
 * - Numeric literals (Hex/Bin/Dec/Oct): Purple (#800080)
 * - Strings ('...' / "..."): Dark Cyan/Teal (#008080)
 * - Labels & Directives: Bold Black (#000000)
 */
object AsmSyntaxHighlighter {

    private val INSTRUCTIONS = setOf(
        "MOV", "XCHG", "PUSH", "POP", "PUSHA", "POPA", "PUSHF", "POPF", "SAHF", "LAHF",
        "LEA", "LDS", "LES", "XLAT", "XLATB", "IN", "OUT",
        "ADD", "ADC", "SUB", "SBB", "INC", "DEC", "NEG", "CMP", "MUL", "IMUL", "DIV", "IDIV",
        "CBW", "CWD", "DAA", "DAS", "AAA", "AAS", "AAM", "AAD",
        "AND", "OR", "XOR", "NOT", "TEST", "SHL", "SAL", "SHR", "SAR", "ROL", "ROR", "RCL", "RCR",
        "JMP", "CALL", "RET", "RETN", "IRET", "INT", "INTO",
        "LOOP", "LOOPE", "LOOPZ", "LOOPNE", "LOOPNZ", "JCXZ",
        "JE", "JZ", "JNE", "JNZ", "JA", "JNBE", "JAE", "JNB", "JB", "JNAE", "JBE", "JNA",
        "JG", "JNLE", "JGE", "JNL", "JL", "JNGE", "JLE", "JNG",
        "JC", "JNC", "JO", "JNO", "JS", "JNS", "JP", "JPE", "JNP", "JPO",
        "MOVSB", "MOVSW", "CMPSB", "CMPSW", "SCASB", "SCASW", "LODSB", "LODSW", "STOSB", "STOSW",
        "REP", "REPE", "REPZ", "REPNE", "REPNZ",
        "CLC", "STC", "CMC", "CLD", "STD", "CLI", "STI", "NOP", "WAIT", "FWAIT", "HLT"
    )

    private val REGISTERS = setOf(
        "AX", "BX", "CX", "DX", "AH", "AL", "BH", "BL", "CH", "CL", "DH", "DL",
        "CS", "DS", "SS", "ES", "IP", "SP", "BP", "SI", "DI"
    )

    private val DIRECTIVES = setOf(
        "ORG", "DB", "DW", "DD", "DUP", "EQU", "OFFSET", "BYTE", "WORD", "PTR",
        "PROC", "ENDP", "MACRO", "ENDM", "LOCAL", "INCLUDE", "ASSUME", "NAME", "TITLE",
        "END", "SHORT", "NEAR", "SEGMENT", "ENDS", "USE16",
        ".MODEL", ".STACK", ".DATA", ".CODE", "SMALL", "TINY", "@DATA"
    )

    fun highlight(source: String): AnnotatedString = buildAnnotatedString {
        append(source)
        var i = 0
        val n = source.length
        while (i < n) {
            val c = source[i]
            when {
                // Comment to end of line — bold green (#008000)
                c == ';' -> {
                    val end = source.indexOf('\n', i).let { if (it == -1) n else it }
                    addStyle(SpanStyle(color = Emu8086Colors.SyntaxComment, fontWeight = FontWeight.Bold), i, end)
                    i = end
                }
                // #make_COM# directive — bold black
                c == '#' -> {
                    val end = source.indexOf('#', i + 1).let { if (it == -1) i + 1 else it + 1 }
                    addStyle(SpanStyle(color = Emu8086Colors.SyntaxLabel, fontWeight = FontWeight.Bold), i, end)
                    i = end
                }
                // String literal '...' or "..."
                c == '\'' || c == '"' -> {
                    var j = i + 1
                    while (j < n && source[j] != c && source[j] != '\n') j++
                    if (j < n && source[j] == c) j++
                    addStyle(SpanStyle(color = Emu8086Colors.SyntaxString, fontWeight = FontWeight.Bold), i, j)
                    i = j
                }
                // Number literal starting with digit — bold black (Reference Image 1)
                c.isDigit() -> {
                    var j = i
                    while (j < n && (source[j].isLetterOrDigit() || source[j] == '_')) j++
                    addStyle(SpanStyle(color = Emu8086Colors.SyntaxNumber, fontWeight = FontWeight.Bold), i, j)
                    i = j
                }
                // Identifier / Instruction / Register / Directive / Label
                c.isLetter() || c == '_' || c == '.' || c == '@' -> {
                    var j = i
                    while (j < n && (source[j].isLetterOrDigit() || source[j] == '_' || source[j] == '.' || source[j] == '@')) j++
                    val word = source.substring(i, j)
                    val upper = word.uppercase()
                    val isLabel = j < n && source[j] == ':' && upper !in REGISTERS
                    when {
                        isLabel -> {
                            addStyle(SpanStyle(color = Emu8086Colors.SyntaxLabel, fontWeight = FontWeight.Bold), i, j + 1)
                            j++
                        }
                        upper in INSTRUCTIONS -> {
                            addStyle(SpanStyle(color = Emu8086Colors.SyntaxInstruction, fontWeight = FontWeight.Bold), i, j)
                        }
                        upper in REGISTERS -> {
                            addStyle(SpanStyle(color = Emu8086Colors.SyntaxRegister, fontWeight = FontWeight.Bold), i, j)
                        }
                        upper in DIRECTIVES -> {
                            addStyle(SpanStyle(color = Emu8086Colors.SyntaxLabel, fontWeight = FontWeight.Bold), i, j)
                        }
                        else -> {
                            addStyle(SpanStyle(color = Emu8086Colors.SyntaxDefault, fontWeight = FontWeight.Bold), i, j)
                        }
                    }
                    i = j
                }
                else -> i++
            }
        }
    }

    val visualTransformation = VisualTransformation { text ->
        TransformedText(highlight(text.text), OffsetMapping.Identity)
    }
}
