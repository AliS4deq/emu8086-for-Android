package com.example.core8086

data class CodeExample(
    val id: String,
    val title: String,
    val subtitle: String,
    val fileName: String,
    val code: String
)

object BuiltInExamples {
    val all: List<CodeExample> = listOf(
        CodeExample(
            id = "hello_world",
            title = "Hello World (INT 21h)",
            subtitle = ".COM format DOS string output using INT 21h AH=09h",
            fileName = "hello_world.asm",
            code = """
; Classic emu8086 Hello World (.COM)
; Prints a greeting message to the DOS console screen.
#make_COM#
ORG 100h

JMP start

msg DB 'Hello, World! Welcome to emu8086!', 0Dh, 0Ah
    DB '16-bit Intel 8086 Microprocessor Emulator.$'

start:
    MOV DX, OFFSET msg   ; DS:DX points to $-terminated string
    MOV AH, 09h          ; DOS function 09h: Print string
    INT 21h              ; Call DOS interrupt

    MOV AH, 4Ch          ; DOS function 4Ch: Terminate program
    MOV AL, 00h          ; Return exit code 0
    INT 21h
END
""".trimIndent()
        ),
        CodeExample(
            id = "arithmetic_flags",
            title = "Arithmetic & Flags Demo",
            subtitle = "Demonstrates ADD, SUB, MUL, DIV, NEG, CMP and CPU flags",
            fileName = "arithmetic_flags.asm",
            code = """
; Arithmetic & CPU Flags Demonstration
; Watch CF, ZF, SF, OF, PF, and AF change on every step!
ORG 100h

start:
    ; 1. Basic addition & Auxiliary/Parity flags
    MOV AL, 0Fh          ; AL = 15
    ADD AL, 01h          ; AL = 10h (AF=1, PF=0)

    ; 2. Unsigned Carry (CF=1) and Zero (ZF=1)
    MOV AL, 0FFh         ; AL = 255 (-1 signed)
    ADD AL, 01h          ; AL = 00h -> CF=1, ZF=1, PF=1

    ; 3. Signed Overflow (OF=1) and Sign (SF=1)
    MOV AL, 7Fh          ; AL = +127
    ADD AL, 01h          ; AL = 80h (-128) -> OF=1, SF=1

    ; 4. 16-bit Subtraction & Borrow
    MOV AX, 1000h
    SUB AX, 2000h        ; AX = F000h -> CF=1, SF=1

    ; 5. Unsigned Multiply & Divide
    MOV AX, 0014h        ; AX = 20
    MOV BX, 0006h        ; BX = 6
    MUL BX               ; DX:AX = 120 (0078h)

    MOV CX, 000Ah        ; CX = 10
    DIV CX               ; AX = 12 (000Ch), DX = 0

    ; 6. Two's complement NEG & Compare
    MOV BX, 0005h
    NEG BX               ; BX = FFFBh (-5)
    CMP AX, 000Ch        ; ZF=1 (equal)

    HLT
END
""".trimIndent()
        ),
        CodeExample(
            id = "loop_array_sum",
            title = "Loop & Array Sum",
            subtitle = ".EXE model summing a DB array with LOOP and indexed SI",
            fileName = "array_sum.asm",
            code = """
; Loop & Array Sum (.EXE Model)
; Sums an array of 6 bytes into a 16-bit variable and prints result.
.MODEL SMALL
.STACK 100h

.DATA
    nums   DB 10, 20, 15, 25, 30, 5
    count  EQU 6
    total  DW 0
    banner DB 'Array Sum Computed! Check BX and [total] = 105 (0069h).', 0Dh, 0Ah, '$'

.CODE
main PROC
    MOV AX, @DATA
    MOV DS, AX

    XOR AX, AX           ; AX = running sum = 0
    XOR BX, BX           ; Clear BX
    MOV CX, count        ; Loop counter = 6
    LEA SI, nums         ; SI points to nums[0]

sum_loop:
    MOV BL, [SI]         ; Load byte from array
    ADD AX, BX           ; Add to 16-bit accumulator
    INC SI               ; Next byte element
    LOOP sum_loop        ; Decrement CX and repeat if CX != 0

    MOV total, AX        ; Store 105 (0069h) in memory variable

    ; Print confirmation message
    MOV DX, OFFSET banner
    MOV AH, 09h
    INT 21h

    MOV BX, total        ; Keep final sum 105 (0069h) visible in BX
    MOV AH, 4Ch
    INT 21h
main ENDP
END main
""".trimIndent()
        ),
        CodeExample(
            id = "bubble_sort",
            title = "Bubble Sort",
            subtitle = "Sorts an 8-byte array in ascending order using XCHG",
            fileName = "bubble_sort.asm",
            code = """
; Bubble Sort in 8086 Assembly
; Sorts the 'arr' bytes in ascending order. Open Vars window to watch!
ORG 100h

JMP start

arr   DB 42, 17, 93, 5, 64, 28, 11, 50
len   EQU 8
doneM DB 'Bubble Sort complete! Inspect [arr] in Vars: 5,11,17,28,42,50,64,93', 0Dh, 0Ah, '$'

start:
    MOV CX, len
    DEC CX               ; Outer loop: n - 1 passes

outer_loop:
    PUSH CX
    MOV SI, 0            ; Index i = 0

inner_loop:
    MOV AL, arr[SI]      ; AL = arr[i]
    MOV BL, arr[SI+1]    ; BL = arr[i+1]
    CMP AL, BL
    JBE no_swap          ; If arr[i] <= arr[i+1], skip swap

    MOV arr[SI], BL      ; Swap elements in memory
    MOV arr[SI+1], AL

no_swap:
    INC SI
    LOOP inner_loop

    POP CX
    LOOP outer_loop

    MOV DX, OFFSET doneM
    MOV AH, 09h
    INT 21h

    MOV AH, 4Ch
    INT 21h
END
""".trimIndent()
        ),
        CodeExample(
            id = "stack_demo",
            title = "Stack Push/Pop Demo",
            subtitle = "Live SS:SP inspection with PUSH, POP, PUSHF, CALL/RET",
            fileName = "stack_demo.asm",
            code = """
; Stack Push/Pop & Subroutine Call Demo
; Open the Stack window to see SS:SP grow and shrink live!
ORG 100h

start:
    MOV AX, 1111h
    MOV BX, 2222h
    MOV CX, 3333h

    PUSH AX              ; Push 1111h onto stack
    PUSH BX              ; Push 2222h onto stack
    PUSH CX              ; Push 3333h onto stack
    PUSHF                ; Save FLAGS register on stack

    CALL compute_sum     ; Pushes return IP onto stack

    POPF                 ; Restore saved FLAGS
    POP DX               ; DX = 3333h (LIFO order)
    POP BX               ; BX = 2222h
    POP CX               ; CX = 1111h

    HLT

compute_sum PROC
    ADD AX, BX           ; AX = 3333h
    ADD AX, CX           ; AX = 6666h
    RET                  ; Pops return address into IP
compute_sum ENDP
END
""".trimIndent()
        ),
        CodeExample(
            id = "string_reverse",
            title = "String Reverse",
            subtitle = "Reverses a string in RAM and prints both via INT 21h",
            fileName = "string_reverse.asm",
            code = """
; String Reverse using SI/DI Indexed Addressing
; Reverses 'src' into 'dst' and displays both on the DOS screen.
ORG 100h

JMP start

lbl1 DB 'Original: $'
src  DB 'INTEL 8086 ASSEMBLY$'
nl   DB 0Dh, 0Ah, 'Reversed: $'
dst  DB 20 DUP('$')

start:
    ; Print original string
    MOV DX, OFFSET lbl1
    MOV AH, 09h
    INT 21h
    MOV DX, OFFSET src
    MOV AH, 09h
    INT 21h

    ; Compute length of src up to '$'
    LEA SI, src
    XOR CX, CX
find_end:
    MOV AL, [SI]
    CMP AL, '$'
    JE start_rev
    INC SI
    INC CX
    JMP find_end

start_rev:
    DEC SI               ; Point SI to last character before '$'
    LEA DI, dst          ; Point DI to destination buffer

rev_loop:
    MOV AL, [SI]
    MOV [DI], AL
    DEC SI
    INC DI
    LOOP rev_loop

    MOV BYTE PTR [DI], '$'

    ; Print newline and reversed string
    MOV DX, OFFSET nl
    MOV AH, 09h
    INT 21h
    MOV DX, OFFSET dst
    MOV AH, 09h
    INT 21h

    MOV AH, 4Ch
    INT 21h
END
""".trimIndent()
        ),
        CodeExample(
            id = "dos_input",
            title = "Interactive DOS Input",
            subtitle = "Reads text from DOS Console using INT 21h AH=0Ah",
            fileName = "dos_input.asm",
            code = """
; Interactive DOS Console Input (INT 21h AH=0Ah)
; Click Run and type your name in the Emulator Screen!
ORG 100h

JMP start

prompt DB 'Enter your name: $'
greet  DB 0Dh, 0Ah, 'Hello, $'
bang   DB '!', 0Dh, 0Ah, '$'
inbuf  DB 30             ; Max characters allowed
       DB 0              ; Actual characters read (filled by DOS)
       DB 31 DUP('$')    ; Input characters buffer

start:
    MOV DX, OFFSET prompt
    MOV AH, 09h
    INT 21h

    ; Buffered line input (waits for Enter in Console Screen)
    MOV DX, OFFSET inbuf
    MOV AH, 0Ah
    INT 21h

    ; Null/Dollar terminate input string
    XOR BX, BX
    MOV BL, inbuf[1]     ; Actual length typed
    MOV inbuf[BX+2], '$'

    MOV DX, OFFSET greet
    MOV AH, 09h
    INT 21h

    LEA DX, inbuf[2]
    MOV AH, 09h
    INT 21h

    MOV DX, OFFSET bang
    MOV AH, 09h
    INT 21h

    MOV AH, 4Ch
    INT 21h
END
""".trimIndent()
        ),
        CodeExample(
            id = "fasm_compatibility",
            title = "FASM / Intel Syntax Demo",
            subtitle = "Demonstrates #fasm#, use16, square-bracket memory, and byte/word overrides",
            fileName = "fasm_compatibility.asm",
            code = """
#fasm#
use16
org 100h

    jmp start

; FASM-style colon-labeled data definitions
msg:    db 'FASM / Intel syntax works cleanly!', 0Dh, 0Ah, '${'$'}'
values: db 10, 20, -5, 15
sum:    dw 0

start:
    lea si, [values]
    add byte [si], 5      ; values[0] becomes 15
    xor ax, ax
    xor bx, bx
    mov bl, [si]          ; 15
    add ax, bx
    mov bl, [si+1]        ; 20
    add ax, bx
    mov [sum], ax         ; sum = 35 (0023h)

    mov dx, msg
    mov ah, 09h
    int 21h

    ret
""".trimIndent()
        )
    )

    val defaultExample: CodeExample get() = all.first()
}
