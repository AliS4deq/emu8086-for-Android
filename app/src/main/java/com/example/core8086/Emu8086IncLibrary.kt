package com.example.core8086

/**
 * Built-in pure-Kotlin offline copy of the classic desktop emu8086 "emu8086.inc" library.
 * Injected automatically by Assembler8086 whenever source code contains:
 *   include 'emu8086.inc'   or   include "emu8086.inc"
 *
 * Provides authentic 8086 macro & procedure implementations for:
 *   Macros:     PRINT, PRINTN, PUTC, GOTOXY, CLEAR_SCREEN, CURSOROFF, CURSORON
 *   Procedures: DEFINE_SCAN_NUM, DEFINE_PRINT_STRING, DEFINE_PRINT_NUM,
 *               DEFINE_PRINT_NUM_UNS, DEFINE_GET_STRING, DEFINE_PTHIS,
 *               DEFINE_CLEAR_SCREEN
 */
object Emu8086IncLibrary {

    val SOURCE: String = """
        ; ============================================================
        ; Built-in emu8086.inc compatible macro & procedure library
        ; ============================================================

        PUTC MACRO char
            PUSH AX
            MOV AL, char
            MOV AH, 0Eh
            INT 10h
            POP AX
        ENDM

        PRINT MACRO sdat
            LOCAL next_char, s_dcl, printed, s_dcl_end
            PUSH AX
            PUSH SI
            JMP s_dcl_end
        s_dcl DB sdat, 0
        s_dcl_end:
            LEA SI, s_dcl
        next_char:
            MOV AL, CS:[SI]
            CMP AL, 0
            JZ printed
            INC SI
            MOV AH, 0Eh
            INT 10h
            JMP next_char
        printed:
            POP SI
            POP AX
        ENDM

        PRINTN MACRO sdat
            LOCAL next_char, s_dcl, printed, s_dcl_end
            PUSH AX
            PUSH SI
            JMP s_dcl_end
        s_dcl DB sdat, 13, 10, 0
        s_dcl_end:
            LEA SI, s_dcl
        next_char:
            MOV AL, CS:[SI]
            CMP AL, 0
            JZ printed
            INC SI
            MOV AH, 0Eh
            INT 10h
            JMP next_char
        printed:
            POP SI
            POP AX
        ENDM

        GOTOXY MACRO col, row
            PUSH AX
            PUSH BX
            PUSH DX
            MOV AH, 02h
            MOV DH, row
            MOV DL, col
            MOV BH, 0
            INT 10h
            POP DX
            POP BX
            POP AX
        ENDM

        CURSOROFF MACRO
            PUSH AX
            PUSH CX
            MOV AH, 01h
            MOV CH, 20h
            MOV CL, 00h
            INT 10h
            POP CX
            POP AX
        ENDM

        CURSORON MACRO
            PUSH AX
            PUSH CX
            MOV AH, 01h
            MOV CH, 06h
            MOV CL, 07h
            INT 10h
            POP CX
            POP AX
        ENDM

        CLEAR_SCREEN MACRO
            PUSH AX
            PUSH BX
            PUSH CX
            PUSH DX
            MOV AH, 06h
            MOV AL, 00h
            MOV BH, 07h
            MOV CX, 0000h
            MOV DX, 184Fh
            INT 10h
            MOV AH, 02h
            MOV BH, 00h
            MOV DX, 0000h
            INT 10h
            POP DX
            POP CX
            POP BX
            POP AX
        ENDM

        DEFINE_CLEAR_SCREEN MACRO
        CLEAR_SCREEN PROC NEAR
            PUSH AX
            PUSH BX
            PUSH CX
            PUSH DX
            MOV AH, 06h
            MOV AL, 00h
            MOV BH, 07h
            MOV CX, 0000h
            MOV DX, 184Fh
            INT 10h
            MOV AH, 02h
            MOV BH, 00h
            MOV DX, 0000h
            INT 10h
            POP DX
            POP CX
            POP BX
            POP AX
            RET
        CLEAR_SCREEN ENDP
        ENDM

        DEFINE_PRINT_STRING MACRO
            LOCAL next_char, printed
        PRINT_STRING PROC NEAR
            PUSH AX
            PUSH SI
        next_char:
            MOV AL, [SI]
            CMP AL, 0
            JZ printed
            INC SI
            MOV AH, 0Eh
            INT 10h
            JMP next_char
        printed:
            POP SI
            POP AX
            RET
        PRINT_STRING ENDP
        ENDM

        DEFINE_PTHIS MACRO
            LOCAL next_char, printed
        PTHIS PROC NEAR
            PUSH BP
            MOV BP, SP
            PUSH AX
            PUSH SI
            MOV SI, [BP+2]
        next_char:
            MOV AL, CS:[SI]
            INC SI
            CMP AL, 0
            JZ printed
            MOV AH, 0Eh
            INT 10h
            JMP next_char
        printed:
            MOV [BP+2], SI
            POP SI
            POP AX
            POP BP
            RET
        PTHIS ENDP
        ENDM

        DEFINE_PRINT_NUM_UNS MACRO
            LOCAL push_loop, pop_loop
        PRINT_NUM_UNS PROC NEAR
            PUSH AX
            PUSH BX
            PUSH CX
            PUSH DX
            MOV CX, 0
            MOV BX, 10
        push_loop:
            MOV DX, 0
            DIV BX
            PUSH DX
            INC CX
            CMP AX, 0
            JNZ push_loop
        pop_loop:
            POP DX
            ADD DL, '0'
            MOV AL, DL
            MOV AH, 0Eh
            INT 10h
            LOOP pop_loop
            POP DX
            POP CX
            POP BX
            POP AX
            RET
        PRINT_NUM_UNS ENDP
        ENDM

        DEFINE_PRINT_NUM MACRO
            LOCAL not_neg
        PRINT_NUM PROC NEAR
            PUSH AX
            CMP AX, 0
            JGE not_neg
            PUSH AX
            MOV AL, '-'
            MOV AH, 0Eh
            INT 10h
            POP AX
            NEG AX
        not_neg:
            CALL PRINT_NUM_UNS
            POP AX
            RET
        PRINT_NUM ENDP
        ENDM

        DEFINE_SCAN_NUM MACRO
            LOCAL next_digit, set_minus, not_minus, remove_not_digit, stop_input, done_scan
        SCAN_NUM PROC NEAR
            PUSH DX
            PUSH AX
            PUSH BX
            PUSH SI
            MOV CX, 0
            MOV SI, 0
        next_digit:
            MOV AH, 00h
            INT 16h
            MOV AH, 0Eh
            INT 10h
            CMP AL, '-'
            JE set_minus
            CMP AL, 13
            JE stop_input
            CMP AL, 8
            JNE not_minus
            MOV DX, 0
            MOV AX, CX
            MOV BX, 10
            DIV BX
            MOV CX, AX
            JMP next_digit
        set_minus:
            MOV SI, 1
            JMP next_digit
        not_minus:
            CMP AL, '0'
            JB remove_not_digit
            CMP AL, '9'
            JA remove_not_digit
            SUB AL, '0'
            MOV AH, 0
            PUSH AX
            MOV AX, CX
            MOV DX, 10
            MUL DX
            MOV CX, AX
            POP AX
            ADD CX, AX
            JMP next_digit
        remove_not_digit:
            MOV AL, 8
            MOV AH, 0Eh
            INT 10h
            JMP next_digit
        stop_input:
            CMP SI, 0
            JE done_scan
            NEG CX
        done_scan:
            POP SI
            POP BX
            POP AX
            POP DX
            RET
        SCAN_NUM ENDP
        ENDM

        DEFINE_GET_STRING MACRO
            LOCAL wait_for_key, handle_bs, finish_get
        GET_STRING PROC NEAR
            PUSH AX
            PUSH CX
            PUSH DI
            PUSH DX
            MOV CX, 0
            CMP DX, 1
            JBE finish_get
            DEC DX
        wait_for_key:
            MOV AH, 00h
            INT 16h
            CMP AL, 13
            JE finish_get
            CMP AL, 8
            JE handle_bs
            CMP CX, DX
            JAE wait_for_key
            MOV [DI], AL
            INC DI
            INC CX
            MOV AH, 0Eh
            INT 10h
            JMP wait_for_key
        handle_bs:
            CMP CX, 0
            JE wait_for_key
            DEC DI
            DEC CX
            MOV AL, 8
            MOV AH, 0Eh
            INT 10h
            JMP wait_for_key
        finish_get:
            MOV b.[DI], 0
            POP DX
            POP DI
            POP CX
            POP AX
            RET
        GET_STRING ENDP
        ENDM
    """.trimIndent()
}
