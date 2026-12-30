package com.shizuka.launcher.data

/**
 * Minimal 5x7 bitmap font used for monogram icons, letter glyphs (VK, Pinterest) and the
 * retro window captions inside generated icons. Pure Kotlin, no Android dependencies.
 */
object PixelFont {

    const val GLYPH_WIDTH = 5
    const val GLYPH_HEIGHT = 7

    private val GLYPHS: Map<Char, IntArray> = mapOf(
        'A' to glyph("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
        'B' to glyph("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
        'C' to glyph("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
        'D' to glyph("11110", "10001", "10001", "10001", "10001", "10001", "11110"),
        'E' to glyph("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
        'F' to glyph("11111", "10000", "10000", "11110", "10000", "10000", "10000"),
        'G' to glyph("01110", "10001", "10000", "10111", "10001", "10001", "01110"),
        'H' to glyph("10001", "10001", "10001", "11111", "10001", "10001", "10001"),
        'I' to glyph("11111", "00100", "00100", "00100", "00100", "00100", "11111"),
        'J' to glyph("00111", "00010", "00010", "00010", "00010", "10010", "01100"),
        'K' to glyph("10001", "10010", "10100", "11000", "10100", "10010", "10001"),
        'L' to glyph("10000", "10000", "10000", "10000", "10000", "10000", "11111"),
        'M' to glyph("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
        'N' to glyph("10001", "11001", "10101", "10011", "10001", "10001", "10001"),
        'O' to glyph("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
        'P' to glyph("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
        'Q' to glyph("01110", "10001", "10001", "10001", "10101", "10010", "01101"),
        'R' to glyph("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
        'S' to glyph("01111", "10000", "10000", "01110", "00001", "00001", "11110"),
        'T' to glyph("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
        'U' to glyph("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
        'V' to glyph("10001", "10001", "10001", "10001", "10001", "01010", "00100"),
        'W' to glyph("10001", "10001", "10001", "10101", "10101", "11011", "10001"),
        'X' to glyph("10001", "10001", "01010", "00100", "01010", "10001", "10001"),
        'Y' to glyph("10001", "10001", "01010", "00100", "00100", "00100", "00100"),
        'Z' to glyph("11111", "00001", "00010", "00100", "01000", "10000", "11111"),
        '0' to glyph("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to glyph("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to glyph("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to glyph("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to glyph("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to glyph("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to glyph("01110", "10000", "10000", "11110", "10001", "10001", "01110"),
        '7' to glyph("11111", "00001", "00010", "00100", "00100", "00100", "00100"),
        '8' to glyph("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to glyph("01110", "10001", "10001", "01111", "00001", "00001", "01110"),
        '-' to glyph("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
        '.' to glyph("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
        '?' to glyph("01110", "10001", "00001", "00010", "00100", "00000", "00100"),
        '<' to glyph("00010", "00100", "01000", "10000", "01000", "00100", "00010"),
        '>' to glyph("01000", "00100", "00010", "00001", "00010", "00100", "01000"),
        '/' to glyph("00001", "00010", "00010", "00100", "01000", "01000", "10000"),
        '=' to glyph("00000", "00000", "11111", "00000", "11111", "00000", "00000"),
        '+' to glyph("00000", "00100", "00100", "11111", "00100", "00100", "00000"),
        ':' to glyph("00000", "01100", "01100", "00000", "01100", "01100", "00000"),
        '!' to glyph("00100", "00100", "00100", "00100", "00100", "00000", "00100"),
        '[' to glyph("01110", "01000", "01000", "01000", "01000", "01000", "01110"),
        ']' to glyph("01110", "00010", "00010", "00010", "00010", "00010", "01110"),
        '_' to glyph("00000", "00000", "00000", "00000", "00000", "00000", "11111"),
        ' ' to glyph("00000", "00000", "00000", "00000", "00000", "00000", "00000"),
    )

    private fun glyph(vararg rows: String): IntArray {
        val bits = IntArray(GLYPH_HEIGHT)
        for (row in 0 until GLYPH_HEIGHT) {
            var value = 0
            val line = rows[row]
            for (column in 0 until GLYPH_WIDTH) {
                if (line[column] == '1') value = value or (1 shl (GLYPH_WIDTH - 1 - column))
            }
            bits[row] = value
        }
        return bits
    }

    /**
     * Returns a printable glyph key for [char]: A-Z and 0-9 map to themselves; Cyrillic
     * letters are transliterated to their closest Latin look-alike; anything else becomes '?'.
     */
    fun normalize(char: Char): Char {
        val upper = char.uppercaseChar()
        if (upper in GLYPHS) return upper
        return when (upper) {
            'А' -> 'A'; 'Б' -> 'B'; 'В' -> 'B'; 'Г' -> 'G'; 'Д' -> 'D'; 'Е', 'Ё' -> 'E'
            'Ж' -> 'X'; 'З' -> '3'; 'И' -> 'N'; 'Й' -> 'N'; 'К' -> 'K'; 'Л' -> 'L'
            'М' -> 'M'; 'Н' -> 'H'; 'О' -> 'O'; 'П' -> 'P'; 'Р' -> 'P'; 'С' -> 'C'
            'Т' -> 'T'; 'У' -> 'Y'; 'Ф' -> 'F'; 'Х' -> 'X'; 'Ц' -> 'U'; 'Ч' -> '4'
            'Ш' -> 'W'; 'Щ' -> 'W'; 'Ъ' -> 'B'; 'Ы' -> 'I'; 'Ь' -> 'B'; 'Э' -> 'E'
            'Ю' -> 'I'; 'Я' -> 'R'
            else -> '?'
        }
    }

    fun textWidth(text: String, scale: Int = 1, spacing: Int = 1): Int {
        if (text.isEmpty()) return 0
        return (text.length * GLYPH_WIDTH + (text.length - 1) * spacing) * scale
    }

    fun textHeight(scale: Int = 1): Int = GLYPH_HEIGHT * scale

    /** Draws [text] with the top-left pixel at ([x], [y]). Unknown characters become '?'. */
    fun drawText(
        canvas: PixelCanvas,
        text: String,
        x: Int,
        y: Int,
        tone: Int,
        scale: Int = 1,
        spacing: Int = 1,
    ) {
        var cursor = x
        for (index in text.indices) {
            val key = normalize(text[index])
            val bits = GLYPHS[key] ?: GLYPHS.getValue('?')
            for (row in 0 until GLYPH_HEIGHT) {
                for (column in 0 until GLYPH_WIDTH) {
                    if ((bits[row] shr (GLYPH_WIDTH - 1 - column)) and 1 == 1) {
                        canvas.fillRect(
                            cursor + column * scale,
                            y + row * scale,
                            scale,
                            scale,
                            tone,
                        )
                    }
                }
            }
            cursor += (GLYPH_WIDTH + spacing) * scale
        }
    }

    /** First meaningful character of [label] (letters/digits only) for a monogram icon. */
    fun monogramLetter(label: String, fallback: String = "?"): Char {
        val source = label.trim().ifEmpty { fallback }
        val first = source.firstOrNull { it.isLetterOrDigit() } ?: '?'
        return normalize(first)
    }
}
