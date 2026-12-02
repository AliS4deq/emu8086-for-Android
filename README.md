# emu8086 for Android

A high-fidelity, native Android replica of the classic desktop **Emulator 8086 (emu8086) 4.08** 16-bit Intel 8086 assembler and microprocessor emulator. Built with a tablet-first design and fully optimized for Android phones in forced landscape mode, it brings the authentic retro-Windows debugging experience, syntax compatibility, and offline execution of desktop `emu8086` directly to mobile devices.

---

## Key Features

### Authentic Desktop User Interface (UI)
* **Classic Code Editor:** Replicates the original `emu8086 4.08` editor with two-digit line numbers, bold monospace syntax highlighting (green comments, blue instructions, red registers, black directives and numbers), classic icon-over-text toolbar, menu bar, status bar, built-in Assembly (`.asm`) examples, and a template-based **New** file dialog.
* **Classic Multi-Pane Emulator Debugger:** Features the exact desktop horizontal layout:
  * **Registers Panel:** Live editable High (`H`) and Low (`L`) byte splits for general-purpose registers—Accumulator (`AX`), Base (`BX`), Counter (`CX`), and Data (`DX`)—alongside 16-bit Code Segment (`CS`), Instruction Pointer (`IP`), Stack Segment (`SS`), Stack Pointer (`SP`), Base Pointer (`BP`), Source Index (`SI`), Destination Index (`DI`), Data Segment (`DS`), and Extra Segment (`ES`).
  * **Live Physical Memory View:** Byte-by-byte memory list displaying 5-digit hexadecimal addresses, hexadecimal values, 3-digit decimal values, and American Standard Code for Information Interchange (ASCII) characters, with real-time blue highlighting on the currently executing instruction bytes.
  * **Disassembler & Original Source Code Sync:** Live disassembled machine code paired with the docked or toggleable `original source code` window highlighting the active execution line in yellow.
  * **Authentic Execution & Tool Controls:** Top execution bar (`Load`, `reload`, `step back`, `single step`, `run` / `stop`, and inline `step delay` in milliseconds (`ms`) slider), prominent red `back to editor` close button, and the classic 8-button bottom bar (`screen`, `source`, `reset`, auxiliary (`aux`), variables (`vars`), `debug`, `stack`, `flags`).

### Full 16-Bit 8086 Assembler & Compatibility Engine
* **Decoupled Core Engine:** Complete two-pass 8086 assembler and Central Processing Unit (CPU) emulator backed by a full 1 Megabyte (MB) segmented Random Access Memory (RAM) model and 64 Kilobyte (KB) virtual Input/Output (I/O) port space.
* **Original `emu8086` Syntax Leniency:**
  * Supports both standard square-bracket indirect addressing (`[SI]`, `[BX+DI]`) and `emu8086` parenthetical addressing (`(SI)`, `(BX)`).
  * Supports standard size overrides (`BYTE` Pointer (`PTR`), `WORD PTR`), `emu8086` byte (`b.`) and word (`w.`) shorthands, and automatic byte-size inference for untyped memory-immediate instructions.
  * Supports colon data labels on Define Byte (`DB`) and Define Word (`DW`) lines (loading offset addresses cleanly, matching desktop `emu8086`), Duplicate (`DUP(...)`) expressions, constants, macros, and procedures.
* **Multi-Format Program Support:** Seamlessly assembles Command (`.COM`), multi-segment Executable (`.EXE`), Microsoft Macro Assembler (MASM) / Turbo Assembler (TASM) simplified segments, Binary (`.BIN`), Boot sector, and Flat Assembler (FASM) style templates, including authentic `.COM` startup state (`0700:0100`) and clean Return (`RET`) program termination.
* **Built-In Offline `emu8086.inc` Library:** Natively supports `include 'emu8086.inc'` Include (`.inc`) files offline with standard macros (`PRINT`, `PRINTN`, `PUTC`, `GOTOXY`, `CLEAR_SCREEN`, `CURSOROFF`, `CURSORON`) and procedures (`SCAN_NUM`, `PRINT_STRING`, `PRINT_NUM`, `PRINT_NUM_UNS`, `GET_STRING`, `PTHIS`).
* **Extended Instruction Set:** Covers full 8086 instructions plus 80186 extensions accepted by desktop `emu8086`, including immediate shift and rotate counts, push/pop all registers, Binary-Coded Decimal (BCD) and ASCII adjustment instructions, repeated string operations, and hardware/software interrupts.

### Interactive Inspection & Debugging Tools
* **Extended Value Viewer:** Tapping any register opens a live bi-directional `extended value viewer` supporting simultaneous editing and real-time conversion across Hexadecimal, Binary, Octal, 8-bit Unsigned/Signed Decimal, ASCII, and 16-bit Unsigned/Signed Decimal.
* **Vertical Flags Panel & Lexical Flag Analyser:** Interactive dropdown editors for all 8 processor flags—Carry Flag (`CF`), Zero Flag (`ZF`), Sign Flag (`SF`), Overflow Flag (`OF`), Parity Flag (`PF`), Auxiliary Carry Flag (`AF`), Interrupt Flag (`IF`), and Direction Flag (`DF`)—plus the classic `analyse` button opening the `lexical flag analyser` with unsigned and signed condition interpretations.
* **80x25 Disk Operating System (DOS) Console & Direct Video Memory:** Full 16-color text console mapped directly to segmented video memory at hexadecimal address `B800:0000`, ensuring direct video memory writes render immediately with exact color attributes.
* **Built-In Math Utilities:** Includes a Base Converter and Expression Calculator accessible directly from the toolbar and `math` menu.

### Tablet-First & Phone-Optimized Experience
* **Forced Landscape Orientation:** Locks cleanly to sensor landscape on all devices to preserve the authentic horizontal workbench layout without cramped portrait clipping.
* **Phone Focus Typing Mode:** On compact phone screens, opening the soft keyboard automatically collapses the upper editor bars and displays a compact Assembly Quick-Keys bar directly above the keyboard with automatic vertical cursor tracking—while keeping all bars permanently visible on tablets.

---

## Supported Interrupts

| Interrupt (`INT`) | Service Category | Supported Functions |
| :--- | :--- | :--- |
| **`INT 20h`** | DOS Program Termination | Cleanly halts `.COM` programs and returns control to the Operating System (OS) |
| **`INT 21h`** | DOS System Services | Character Input/Output (Accumulator High (`AH`) `= 01h, 02h, 06h, 07h, 08h`), `$`-terminated string output (`09h`), buffered string input (`0Ah`), input status/flush (`0Bh, 0Ch`), real device date & time (`2Ah, 2Ch`), exit with code (`4Ch`) |
| **`INT 10h`** | Basic Input/Output System (BIOS) Video | Video mode & clear (`00h`), cursor positioning (`02h, 03h`), scroll/clear window (`06h, 07h`), read/write character & attribute (`08h, 09h, 0Ah`), teletype output (`0Eh`), write string (`13h`) synced with `B800:0000` |
| **`INT 16h`** | BIOS Keyboard | Blocking keypress wait (`00h`) and non-blocking keystroke check (`01h`) |
| **`INT 15h`** | BIOS Wait Services | Microsecond delay (`AH = 86h`) with UI-safe timeout capping and single-step skip |
| **`INT 1Ah`** | BIOS System Clock | System clock ticks since midnight (`AH = 00h`) |

---

## Architecture & Tech Stack

* **Language & UI Framework:** 100% Native Android built with **Kotlin** and **Jetpack Compose**.
* **Architecture:** Clean Architecture with **Model-View-ViewModel (MVVM)** separating the pure Kotlin 8086 CPU, assembler, memory, and interrupt engines from the Compose UI layer.
* **Automated Testing:** Includes unit tests validating assembler parsing quirks, register/flag arithmetic, `extended value viewer` base conversions, `emu8086.inc` execution, direct `B800h` video memory rendering, and `.COM` / `.EXE` lifecycles.

---

## Installation

### Option 1: Install Pre-Built Android Package Kit (APK)
1. Go to the **Releases** section on the right side of this GitHub repository.
2. Download the latest `.apk` file onto your Android tablet or phone.
3. Open the downloaded file and allow installation from unknown sources if prompted by Android.

### Option 2: Build from Source
**Prerequisites:** Android Studio and Java Development Kit (JDK) 17 or newer.

1. Clone this repository using the command: `git clone https://github.com/AliS4deq/emu8086-for-Android.git`
2. Open **Android Studio**, select **Open**, and choose the cloned project folder.
3. Wait for Gradle synchronization to finish.
4. Click **Run** to deploy to a physical Android device or emulator, or go to **Build > Build Bundle(s) / APK(s) > Build APK(s)** to generate an installable `.apk`.

---

## Screenshots

### Tablet View
![Tablet Code Editor](screenshots/tablet-editor.jpg)
![Tablet Emulator with Extended Value Viewer](screenshots/tablet-viewer.jpg)
![Tablet Emulator with DOS Console](screenshots/tablet-console.jpg)

### Phone View (Landscape)
![Phone Code Editor](screenshots/phone-editor.jpg)
![Phone Emulator](screenshots/phone-emulator.jpg)

---

## Author

## Author

Developed by **Ali Sadeq (`AliS4deq`)** as part of a voluntary extracurricular activity at the **Department of Computer Engineering, College of Engineering, Al-Iraqia University**.
