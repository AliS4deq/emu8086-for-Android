package com.example.ui.theme

import androidx.compose.ui.graphics.Color

object Emu8086Colors {
    // Classic Windows / XP Neutral Chrome
    val WindowBg = Color(0xFFECE9D8)
    val PanelBg = Color(0xFFF0F0F0)
    val ButtonFace = Color(0xFFE4E1D0)
    val ButtonPressed = Color(0xFFD4D0C8)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val GutterBg = Color(0xFFF2F0E4)
    val GutterText = Color(0xFF666666)

    // Classic 3D Beveled Borders
    val BevelLight = Color(0xFFFFFFFF)
    val BevelShadow = Color(0xFF808080)
    val BevelDarkShadow = Color(0xFF404040)
    val GridLine = Color(0xFFD0D0D0)

    // Active Sub-Window Title Bar Gradient (Classic Windows Blue)
    val TitleBarStart = Color(0xFF0A246A)
    val TitleBarEnd = Color(0xFFA6CAF0)
    val TitleBarText = Color(0xFFFFFFFF)

    // Exact emu8086 4.08 Desktop Light Window Chrome
    val DesktopTitleBarBg = Color(0xFFFFFFFF)
    val DesktopTitleBarBorder = Color(0xFFD4D4D4)
    val DesktopMenuBg = Color(0xFFF0F0F0)
    val DesktopToolbarBg = Color(0xFFF0F0F0)
    val EditorMarginStrip = Color(0xFF9E9E9E)
    val EditorLineNumberGray = Color(0xFF7A7A7A)
    val ScrollbarTrack = Color(0xFFF0F0F0)
    val ScrollbarThumb = Color(0xFFC1C1C1)
    val BookmarkBlue = Color(0xFF0066CC)

    // Selection & Execution Highlights
    val ActiveSourceLineYellow = Color(0xFFFFFF00)
    val ActiveDisasmBlue = Color(0xFF0000FF)
    val ActiveDisasmText = Color(0xFFFFFFFF)
    val RegisterChangedLightBlue = Color(0xFFADD8E6)
    val FlagActiveBg = Color(0xFFD9ECFF)
    val MemAddrGray = Color(0xFF5A5A5A)
    val MemHexGreen = Color(0xFF008000)

    // Exact emu8086 4.08 Syntax Highlighting Colors (Reference Image 1)
    val SyntaxInstruction = Color(0xFF0000FF) // Bold Pure Blue
    val SyntaxRegister = Color(0xFFCC0000)    // Bold Red
    val SyntaxComment = Color(0xFF008000)     // Bold Green
    val SyntaxNumber = Color(0xFF000000)      // Bold Black
    val SyntaxString = Color(0xFF008080)      // Bold Dark Cyan / Teal
    val SyntaxLabel = Color(0xFF000000)       // Bold Black
    val SyntaxDefault = Color(0xFF000000)

    // Text & Status
    val TextPrimary = Color(0xFF000000)
    val TextSecondary = Color(0xFF3A3A3A)
    val ErrorRed = Color(0xFFC00000)
    val SuccessGreen = Color(0xFF008000)
    val WarningAmber = Color(0xFFD4A017)

    // Classic emu8086 Flags & Retro Chip Icon Colors
    val FlagZeroBlue = Color(0xFF0000FF)
    val FlagOneRed = Color(0xFFCC0000)
    val ChipGreen = Color(0xFF2E7D32)
    val ChipGold = Color(0xFFE6C200)
    val InvalidInputPink = Color(0xFFFFD6D6)
    val GroupBoxBorder = Color(0xFFA0A0A0)
    val CloseButtonRed = Color(0xFFC75050)
    val CloseCapRed = Color(0xFFD32F2F)
    val CloseCapRedPressed = Color(0xFFA81C1C)

    // DOS 80x25 Console Colors
    val ConsoleBg = Color(0xFF000000)
    val ConsoleClassicGray = Color(0xFFCCCCCC)
    val ConsolePhosphorGreen = Color(0xFF33FF33)
    val ConsoleAmberCrt = Color(0xFFFFB000)
}
