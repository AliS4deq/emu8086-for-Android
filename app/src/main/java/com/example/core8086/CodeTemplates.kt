package com.example.core8086

enum class CodeTemplateOption {
    COM_TEMPLATE,
    EXE_TEMPLATE,
    BIN_TEMPLATE,
    BOOT_TEMPLATE,
    EMPTY_WORKSPACE,
    THE_EMULATOR
}

object CodeTemplates {
    fun buildTemplate(option: CodeTemplateOption, useFasmSyntax: Boolean): Pair<String, String> {
        val (fileName, baseCode) = when (option) {
            CodeTemplateOption.COM_TEMPLATE -> "mycode.asm" to """
; You may customize this and other start-up templates;
; The location of this template is c:\emu8086\inc\0_com_template.txt

org 100h

; add your code here

ret
""".trimIndent()

            CodeTemplateOption.EXE_TEMPLATE -> "mycode_exe.asm" to """
; multi-segment executable file template.

data segment
    ; add your data here!
    pkey db "press any key...${'$'}"
ends

stack segment
    dw   128  dup(0)
ends

code segment
start:
; set segment registers:
    mov ax, data
    mov ds, ax
    mov es, ax

    ; add your code here

    lea dx, pkey
    mov ah, 9
    int 21h        ; output string at ds:dx

    ; wait for any key....
    mov ah, 1
    int 21h

    mov ax, 4c00h ; exit to operating system.
    int 21h
ends

end start ; set entry point and stop the assembler.
""".trimIndent()

            CodeTemplateOption.BIN_TEMPLATE -> "mycode_bin.asm" to """
#make_bin#

; BIN is plain binary format similar to .com format, but not limited to 1 segment;
; All values between # are set in the simulator before loading the binary file.

#LOAD_SEGMENT=0500h#
#LOAD_OFFSET=0000h#

; set entry point:
#CS=0500h#
#IP=0000h#

; set segment registers:
#DS=0500h#
#ES=0500h#

; set stack:
#SS=0500h#
#SP=FFFEh#

; add your code here

hlt
""".trimIndent()

            CodeTemplateOption.BOOT_TEMPLATE -> "myboot.asm" to """
#make_boot#

; Boot record is loaded at 0000:7C00h
org 7c00h

; add your code here

hlt
""".trimIndent()

            CodeTemplateOption.EMPTY_WORKSPACE -> "untitled.asm" to ""
            CodeTemplateOption.THE_EMULATOR -> "emulator.asm" to ""
        }

        val finalCode = if (useFasmSyntax && option != CodeTemplateOption.THE_EMULATOR) {
            if (baseCode.isEmpty()) "#fasm#\n" else "#fasm#\n$baseCode"
        } else {
            baseCode
        }
        return fileName to finalCode
    }
}
