package com.shizuka.launcher.data

/**
 * Small dependency-free JSON codec used by [SettingsJson].
 *
 * Keeping the codec in pure Kotlin (instead of `org.json`, which is only a stub in
 * local JVM tests) makes export/import round-trips fully testable on the workstation
 * and keeps the on-disk settings format a standard JSON document.
 *
 * Parsed values are `Map<String, Any?>` (insertion ordered), `List<Any?>`, `String`,
 * `Long` / `Double`, `Boolean` and `null`.
 */
internal object Json {

    private const val MAX_DEPTH = 64

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        require(parser.atEnd()) { "Лишние данные в конце JSON" }
        return value
    }

    fun stringify(value: Any?, indent: Int = 2): String {
        val out = StringBuilder()
        writeValue(out, value, indent, 0)
        return out.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun asObject(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

    fun Map<String, Any?>.string(key: String): String? = this[key] as? String

    fun Map<String, Any?>.int(key: String, default: Int): Int = when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: default
        else -> default
    }

    fun Map<String, Any?>.bool(key: String, default: Boolean): Boolean =
        this[key] as? Boolean ?: default

    fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = asObject(this[key])

    fun Map<String, Any?>.arr(key: String): List<Any?>? = this[key] as? List<Any?>

    private fun writeValue(out: StringBuilder, value: Any?, indent: Int, level: Int) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Float -> {
                require(value.isFinite()) { "Число не может быть NaN/Infinity" }
                out.append(value.toString())
            }
            is Double -> {
                require(value.isFinite()) { "Число не может быть NaN/Infinity" }
                out.append(value.toString())
            }
            is Map<*, *> -> writeObject(out, value, indent, level)
            is Iterable<*> -> writeArray(out, value.toList(), indent, level)
            is Array<*> -> writeArray(out, value.toList(), indent, level)
            else -> throw IllegalArgumentException("Тип не поддерживается JSON: ${value::class.java.name}")
        }
    }

    private fun writeObject(out: StringBuilder, map: Map<*, *>, indent: Int, level: Int) {
        if (map.isEmpty()) {
            out.append("{}")
            return
        }
        out.append("{\n")
        var first = true
        for ((rawKey, rawValue) in map) {
            val key = rawKey as? String
                ?: throw IllegalArgumentException("Ключ JSON-объекта должен быть строкой")
            if (!first) out.append(",\n")
            first = false
            appendIndent(out, indent, level + 1)
            writeString(out, key)
            out.append(": ")
            writeValue(out, rawValue, indent, level + 1)
        }
        out.append('\n')
        appendIndent(out, indent, level)
        out.append('}')
    }

    private fun writeArray(out: StringBuilder, list: List<*>, indent: Int, level: Int) {
        if (list.isEmpty()) {
            out.append("[]")
            return
        }
        out.append("[\n")
        list.forEachIndexed { index, item ->
            if (index > 0) out.append(",\n")
            appendIndent(out, indent, level + 1)
            writeValue(out, item, indent, level + 1)
        }
        out.append('\n')
        appendIndent(out, indent, level)
        out.append(']')
    }

    private fun appendIndent(out: StringBuilder, indent: Int, level: Int) {
        if (indent <= 0) return
        repeat(indent * level) { out.append(' ') }
    }

    private fun writeString(out: StringBuilder, value: String) {
        out.append('"')
        for (char in value) {
            when (char) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (char < ' ') {
                    out.append("\\u")
                    out.append(char.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(char)
                }
            }
        }
        out.append('"')
    }

    private class Parser(private val text: String) {
        private var index = 0
        private var depth = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length) {
                when (text[index]) {
                    ' ', '\t', '\n', '\r' -> index++
                    else -> return
                }
            }
        }

        private fun peek(): Char {
            require(index < text.length) { "Неожиданный конец JSON" }
            return text[index]
        }

        private fun enter() {
            depth++
            require(depth <= MAX_DEPTH) { "Слишком глубокая вложенность JSON" }
        }

        private fun leave() {
            depth--
        }

        fun parseValue(): Any? {
            skipWhitespace()
            val char = peek()
            return when (char) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expectLiteral("true")
                    true
                }
                'f' -> {
                    expectLiteral("false")
                    false
                }
                'n' -> {
                    expectLiteral("null")
                    null
                }
                else -> {
                    require(char == '-' || char in '0'..'9') {
                        "Неожиданный символ '$char' в позиции $index"
                    }
                    parseNumber()
                }
            }
        }

        private fun expectLiteral(literal: String) {
            require(text.regionMatches(index, literal, 0, literal.length)) {
                "Ожидалось $literal в позиции $index"
            }
            index += literal.length
        }

        private fun parseObject(): Map<String, Any?> {
            enter()
            index++ // '{'
            val result = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                index++
                leave()
                return result
            }
            while (true) {
                skipWhitespace()
                require(peek() == '"') { "Ожидался ключ объекта в позиции $index" }
                val key = parseString()
                skipWhitespace()
                require(peek() == ':') { "Ожидалось ':' в позиции $index" }
                index++
                result[key] = parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    '}' -> {
                        index++
                        leave()
                        return result
                    }
                    else -> throw IllegalArgumentException("Ожидалась ',' или '}' в позиции $index")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            enter()
            index++ // '['
            val result = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                index++
                leave()
                return result
            }
            while (true) {
                result += parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    ']' -> {
                        index++
                        leave()
                        return result
                    }
                    else -> throw IllegalArgumentException("Ожидалась ',' или ']' в позиции $index")
                }
            }
        }

        private fun parseString(): String {
            index++ // opening quote
            val out = StringBuilder()
            while (true) {
                require(index < text.length) { "Незакрытая строка JSON" }
                val char = text[index++]
                when (char) {
                    '"' -> return out.toString()
                    '\\' -> {
                        require(index < text.length) { "Незавершённая escape-последовательность" }
                        when (val escaped = text[index++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(index + 4 <= text.length) { "Неполный \\u-код" }
                                val hex = text.substring(index, index + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Некорректный \\u-код: $hex")
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException(
                                "Неизвестная escape-последовательность \\$escaped"
                            )
                        }
                    }
                    else -> {
                        require(char >= ' ') { "Управляющий символ в строке JSON" }
                        out.append(char)
                    }
                }
            }
        }

        private fun parseNumber(): Number {
            val start = index
            if (peek() == '-') index++
            require(index < text.length && text[index].isDigit()) {
                "Некорректное число в позиции $start"
            }
            if (text[index] == '0') {
                index++
            } else {
                while (index < text.length && text[index].isDigit()) index++
            }
            var isFloat = false
            if (index < text.length && text[index] == '.') {
                isFloat = true
                index++
                require(index < text.length && text[index].isDigit()) {
                    "Некорректная дробная часть в позиции $start"
                }
                while (index < text.length && text[index].isDigit()) index++
            }
            if (index < text.length && (text[index] == 'e' || text[index] == 'E')) {
                isFloat = true
                index++
                if (index < text.length && (text[index] == '+' || text[index] == '-')) index++
                require(index < text.length && text[index].isDigit()) {
                    "Некорректная экспонента в позиции $start"
                }
                while (index < text.length && text[index].isDigit()) index++
            }
            val raw = text.substring(start, index)
            return if (isFloat) {
                raw.toDoubleOrNull() ?: throw IllegalArgumentException("Некорректное число: $raw")
            } else {
                raw.toLongOrNull() ?: throw IllegalArgumentException("Некорректное число: $raw")
            }
        }
    }
}
