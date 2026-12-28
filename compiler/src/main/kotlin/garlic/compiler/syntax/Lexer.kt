package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.*
import java.math.BigInteger

/**
 * 字句解析(仕様書第 1 章)。誤りがあっても止まらず、ファイルの終わりまで字句に分ける。
 *
 * かっこの対応の誤りは報告しない。それは構文解析の仕事である。
 *
 * `(`・`[`・`${` を閉じ忘れると、それを囲む `{ }` が閉じるまで(最上位ならファイルの終わりまで)、
 * セミコロンが挿入されない。[UnclosedBrackets] が、後ろの宣言を手がかりに一部を直す。
 * 構文解析は、セミコロンがなくても [NEWLINE] を手がかりに回復する必要がある。
 */
class Lexer private constructor(private val source: SourceText, private val bracketEnds: Map<Int, Int>) {
    private val text = source.text
    private val tokens = mutableListOf<Token>()
    private val diagnostics = mutableListOf<Diagnostic>()
    private var pos = 0

    /** 開いているかっこ・文字列・テンプレート。文字列の中かどうかも、いちばん上の要素で決まる */
    private val open = ArrayDeque<Open>()

    private enum class Open { PAREN, BRACKET, BRACE, ESCAPED_STRING, RAW_STRING, TEMPLATE }

    /** 直前の字句(空白・コメント・誤った文字を除く)の [tokens] での位置。まだなければ -1 */
    private var last = -1

    /** [last] の後に、行末か、行末を含むブロックコメントがあったか */
    private var newlineSeen = false

    /** 開いている文字列の開始位置。閉じていないときにエラーの範囲を示すために使う */
    private val stringStarts = ArrayDeque<Int>()

    private fun lex(): LexedSource {
        if (text.startsWith(BOM)) {
            pos = 1
            addTrivia(BYTE_ORDER_MARK, 0)
        }
        while (pos < text.length) {
            when (open.lastOrNull()) {
                Open.ESCAPED_STRING -> lexStringPart(raw = false)
                Open.RAW_STRING -> lexStringPart(raw = true)
                else -> lexCode()
            }
        }
        closeStringsAtEndOfFile()
        if (canInsertSemicolon()) insertSemicolon()
        tokens += Token(END_OF_FILE, pos, pos)
        return LexedSource(source, tokens, diagnostics, bracketEnds.keys)
    }

    // ---- 字句の追加とセミコロンの挿入 ----

    private fun add(kind: TokenKind, start: Int, value: Any? = null) {
        if (newlineSeen && kind !in CONTINUATION && canInsertSemicolon()) insertSemicolon()
        newlineSeen = false
        last = tokens.size
        tokens += Token(kind, start, pos, value)
    }

    private fun addTrivia(kind: TokenKind, start: Int) {
        tokens += Token(kind, start, pos)
    }

    /** 1.5.2 の条件 1 と 2 */
    private fun canInsertSemicolon(): Boolean {
        if (last < 0 || open.isNotEmpty() && open.last() != Open.BRACE) return false
        val kind = tokens[last].kind
        return kind in BEFORE_SEMICOLON || kind == CLASS && previousKind(last) == COLON_COLON
    }

    private fun insertSemicolon() {
        val at = tokens[last].end
        tokens.add(last + 1, Token(SEMICOLON, at, at))
        last++
    }

    private fun previousKind(index: Int): TokenKind? {
        var i = index - 1
        while (i >= 0 && tokens[i].kind.isTrivia) i--
        return tokens.getOrNull(i)?.kind
    }

    private fun error(start: Int, end: Int, message: String) {
        diagnostics += Diagnostic(start, end, message)
    }

    // ---- 文字列の外 ----

    private fun lexCode() {
        val start = pos
        if (bracketEnds.isNotEmpty()) {
            repeat(bracketEnds[pos] ?: 0) {
                if (open.lastOrNull() == Open.PAREN || open.lastOrNull() == Open.BRACKET) open.removeLast()
            }
        }
        val c = text[pos]
        val newline = newlineLength(text, pos)
        when {
            newline > 0 -> {
                pos += newline
                addTrivia(NEWLINE, start)
                newlineSeen = true
            }
            isBlank(c) -> {
                while (pos < text.length && isBlank(text[pos])) pos++
                addTrivia(WHITESPACE, start)
            }
            text.startsWith("//", pos) -> {
                skipToEndOfLine()
                addTrivia(LINE_COMMENT, start)
            }
            text.startsWith("/*", pos) -> lexBlockComment()
            c == '"' -> lexStringStart()
            c == '\'' -> lexChar()
            c == '`' -> lexQuotedIdentifier()
            isDigit(c) -> lexNumber()
            c == ';' -> {
                pos++
                add(SEMICOLON, start)
            }
            c == '_' || IdentifierCharacters.isStart(text.codePointAt(pos)) -> lexWord()
            else -> lexOperator()
        }
    }

    private fun lexBlockComment() {
        val start = pos
        pos += 2
        var depth = 1
        while (depth > 0 && pos < text.length) {
            when {
                text.startsWith("/*", pos) -> { depth++; pos += 2 }
                text.startsWith("*/", pos) -> { depth--; pos += 2 }
                else -> {
                    if (newlineLength(text, pos) > 0) newlineSeen = true
                    pos++
                }
            }
        }
        if (depth > 0) error(start, pos, "Unterminated block comment")
        addTrivia(BLOCK_COMMENT, start)
    }

    private fun lexWord() {
        val start = pos
        skipIdentifierPart()
        val word = text.substring(start, pos)
        val keyword = TokenKind.hardKeywords[word]
        when {
            word == "_" -> add(UNDERSCORE, start)
            word.all { it == '_' } -> {
                error(start, pos, "A name cannot consist only of underscores")
                add(IDENTIFIER, start, word)
            }
            keyword == AS && text.startsWith("?", pos) -> {
                pos++
                add(SAFE_AS, start)
            }
            keyword != null -> {
                reportRemovedKeyword(keyword, start)
                add(keyword, start)
                if (keyword in BEFORE_LABEL_REFERENCE) lexLabelReference()
            }
            text.startsWith("@", pos) && !isInAnnotationName(start) -> {
                pos++
                add(LABEL, start, word)
            }
            else -> add(IDENTIFIER, start, word)
        }
    }

    /** 直前が `@`・`.`・`:` の名前は、`@A@B` のようなアノテーション名の一部であり、ラベルにはならない(1.7.3) */
    private fun isInAnnotationName(start: Int): Boolean =
        last >= 0 && tokens[last].end == start && tokens[last].kind in BEFORE_ANNOTATION_NAME

    private fun reportRemovedKeyword(keyword: TokenKind, start: Int) {
        val hint = REMOVED_KEYWORDS[keyword] ?: return
        val isMemberName = last >= 0 && tokens[last].kind in BEFORE_MEMBER_NAME
        val name = keyword.text
        error(start, pos, if (isMemberName) "'$name' is a keyword; to use a member with this name, write `$name`" else hint)
    }

    /** `break` などの直後で呼ぶ。`@名前` が空白なしで続いていれば読む */
    private fun lexLabelReference() {
        if (!text.startsWith("@", pos)) return
        val start = pos
        pos++
        val name = plainWordAtPos()
        if (name.isEmpty() || name.all { it == '_' } || name in TokenKind.hardKeywords) {
            pos = start
        } else {
            pos += name.length
            add(LABEL_REFERENCE, start, name)
        }
    }

    private fun lexQuotedIdentifier() {
        val start = pos
        pos++
        while (pos < text.length && text[pos] != '`' && newlineLength(text, pos) == 0) pos++
        val name = text.substring(start + 1, pos)
        val terminated = text.startsWith("`", pos)
        if (terminated) pos++
        val forbidden = name.firstOrNull { it in FORBIDDEN_IN_NAMES }
        when {
            !terminated -> error(start, pos, "Unterminated quoted identifier: expected a closing '`'")
            name.isEmpty() -> error(start, pos, "A quoted identifier cannot be empty")
            forbidden == BOM -> error(start, pos, "U+FEFF is not permitted in a quoted identifier")
            forbidden != null -> error(start, pos, "'$forbidden' is not permitted in a quoted identifier")
        }
        add(IDENTIFIER, start, name)
    }

    private fun lexOperator() {
        val start = pos
        val kind = TokenKind.operators[text[pos]].orEmpty().firstOrNull { matchesOperator(it) }
        if (kind == null) {
            val c = text.codePointAt(pos)
            pos += Character.charCount(c)
            // UTF-8 でないファイルでは誤った文字が大量に出るので、decode の報告だけにする
            if (!source.isMalformed) error(start, pos, invalidCharacterMessage(c))
            // セミコロンの挿入では空白と同じに扱う。行末に紛れた全角の「；」などで、次の行までつながらないようにする
            addTrivia(INVALID, start)
            return
        }
        pos += kind.text!!.length
        // セミコロンの挿入は、行末を読んだ時点のかっこの状態で決まる。だから、add の後でかっこを開閉する
        when (kind) {
            RIGHT_BRACE -> {
                val closed = open.lastOrNull { it == Open.BRACE || it == Open.TEMPLATE }
                add(if (closed == Open.TEMPLATE) TEMPLATE_END else kind, start)
                if (closed != null) while (open.removeLast() != closed) { /* 閉じ忘れた ( と [ を捨てる */ }
            }
            RIGHT_PAREN -> {
                add(kind, start)
                closeInsideBraces(Open.PAREN)
            }
            RIGHT_BRACKET -> {
                add(kind, start)
                closeInsideBraces(Open.BRACKET)
            }
            else -> {
                add(kind, start)
                when (kind) {
                    LEFT_PAREN -> open.addLast(Open.PAREN)
                    LEFT_BRACKET -> open.addLast(Open.BRACKET)
                    LEFT_BRACE -> open.addLast(Open.BRACE)
                    else -> {}
                }
            }
        }
    }

    /** `)` か `]` に対応する開きかっこまでを取り除く。`{` や `${` より外にしかなければ、余分な閉じかっことして無視する */
    private fun closeInsideBraces(bracket: Open) {
        val index = open.indexOfLast { it == bracket || it == Open.BRACE || it == Open.TEMPLATE }
        if (index >= 0 && open[index] == bracket) while (open.size > index) open.removeLast()
    }

    private fun matchesOperator(kind: TokenKind): Boolean {
        val spelling = kind.text!!
        if (!text.startsWith(spelling, pos)) return false
        val next = pos + spelling.length
        return kind != NOT_IN && kind != NOT_IS ||
            next >= text.length || !IdentifierCharacters.isContinue(text.codePointAt(next))
    }

    private fun invalidCharacterMessage(c: Int): String = when (c) {
        '&'.code -> "'&' is not an operator in Garlic; use 'and' for bitwise AND, or '&&' for logical AND"
        '|'.code -> "'|' is not an operator in Garlic; use 'or' for bitwise OR, or '||' for logical OR"
        '^'.code -> "'^' is not an operator in Garlic; use 'xor'"
        '~'.code -> "'~' is not an operator in Garlic; use 'inv()'"
        '$'.code -> "'$' is not permitted here; a name that contains '$' must be written in back quotes"
        else -> {
            val shown = if (c in 0x21..0x7E) "'${c.toChar()}'" else "U+%04X".format(c)
            "Unexpected character $shown"
        }
    }

    // ---- 数値リテラル(1.8.1 から 1.8.4) ----

    private fun lexNumber() {
        val start = pos
        val prefix = text.getOrNull(pos + 1)?.lowercaseChar()
        if (text[pos] == '0' && (prefix == 'x' || prefix == 'b')) lexPrefixedNumber(start, if (prefix == 'x') 16 else 2)
        else lexDecimalNumber(start)
    }

    private fun lexPrefixedNumber(start: Int, radix: Int) {
        pos += 2
        skipIdentifierPart()
        val word = text.substring(start + 2, pos)
        val kind = if (word.endsWith("n")) BIGINT_LITERAL else INT_LITERAL
        val digits = word.removeSuffix("n")
        val valid = digits.takeWhile { it == '_' || isDigit(it, radix) }
        val message = when {
            valid.length < digits.length -> afterLiteralMessage(digits.substring(valid.length))
            digits.none { it != '_' } -> "Expected at least one digit after '${text.substring(start, start + 2)}'"
            else -> underscoreMessage(digits)
        }
        message?.let { error(start, pos, it) }
        add(kind, start, if (message == null) BigInteger(digits.replace("_", ""), radix) else null)
    }

    private fun lexDecimalNumber(start: Int) {
        var message: String? = null
        fun problem(found: String?) {
            if (message == null) message = found
        }

        val integerPart = skipDigits()
        problem(underscoreMessage(integerPart))
        if (integerPart.length > 1 && integerPart[0] == '0') {
            problem("A decimal literal cannot start with '0'; Garlic has no octal literals")
        }

        var isFloat = false
        if (text.startsWith(".", pos) && startsWithDigits(pos + 1)) {
            isFloat = true
            pos++
            problem(underscoreMessage(skipDigits()))
        }
        if (pos < text.length && text[pos] in "eE") {
            val sign = if (pos + 1 < text.length && text[pos + 1] in "+-") 1 else 0
            if (startsWithDigits(pos + 1 + sign)) {
                isFloat = true
                pos += 1 + sign
                problem(underscoreMessage(skipDigits()))
            }
        }
        val digitsEnd = pos
        var kind = if (isFloat) FLOAT_LITERAL else INT_LITERAL
        var isSingle = false
        if (pos < text.length && text[pos] in "fF") {
            kind = FLOAT_LITERAL
            isSingle = true
            pos++
        } else if (!isFloat && text.startsWith("n", pos)) {
            kind = BIGINT_LITERAL
            pos++
        }
        val suffixEnd = pos
        skipIdentifierPart()
        if (pos > suffixEnd) problem(afterLiteralMessage(text.substring(digitsEnd, pos), isFloat))

        val digits = text.substring(start, digitsEnd).replace("_", "")
        val value: Any? = when {
            message != null -> null
            kind == FLOAT_LITERAL -> floatValue(digits, isSingle).also {
                if (it == null) problem("The value of the literal is out of the range of ${if (isSingle) "Float" else "Double"}")
            }
            else -> BigInteger(digits)
        }
        message?.let { error(start, pos, it) }
        add(kind, start, value)
    }

    /** 1.8.4 の規則 3。無限大になる値と、0 でないのに 0 に丸められる値は null */
    private fun floatValue(digits: String, isSingle: Boolean): Any? {
        val isZero = digits.takeWhile { it != 'e' && it != 'E' }.all { it == '0' || it == '.' }
        val value: Any = if (isSingle) digits.toFloat() else digits.toDouble()
        val asDouble = (value as Number).toDouble()
        return value.takeUnless { asDouble.isInfinite() || asDouble == 0.0 && !isZero }
    }

    /** [at] から `_` を飛ばした先に数字があるか。`1._5` を誤ったリテラルとして読むために `_` も許す */
    private fun startsWithDigits(at: Int): Boolean {
        var i = at
        while (text.startsWith("_", i)) i++
        return i < text.length && isDigit(text[i])
    }

    private fun skipDigits(): String {
        val start = pos
        while (pos < text.length && (isDigit(text[pos]) || text[pos] == '_')) pos++
        return text.substring(start, pos)
    }

    private fun underscoreMessage(digits: String): String? =
        if (digits.startsWith("_") || digits.endsWith("_") || "__" in digits) {
            "'_' in a numeric literal must be a single '_' between two digits"
        } else {
            null
        }

    private fun afterLiteralMessage(rest: String, isFloat: Boolean = false): String = when (rest) {
        "L", "l" -> if (isFloat) "Unexpected '$rest' in a numeric literal" else "Garlic has no '$rest' suffix: Int is already 64-bit; remove '$rest'"
        "u", "U", "uL", "UL", "ul", "Ul" -> "Garlic has no unsigned types; remove '$rest'"
        else -> "Unexpected '$rest' in a numeric literal"
    }

    // ---- 文字リテラルとエスケープ(1.8.6) ----

    private fun lexChar() {
        val start = pos
        pos++
        val content = StringBuilder()
        var valid = true
        while (pos < text.length && text[pos] != '\'' && newlineLength(text, pos) == 0) {
            if (text[pos] == '\\') {
                val escaped = readEscape()
                if (escaped == null) valid = false else content.append(escaped)
            } else {
                content.append(text[pos])
                pos++
            }
        }
        val terminated = text.startsWith("'", pos)
        if (terminated) pos++
        val isBareQuote = pos == start + 2 && text.startsWith("'", pos) // ''' と書いた場合
        if (isBareQuote) pos++
        val message = when {
            isBareQuote -> "To write a single quote as a character, use '\\''"
            !terminated -> "Unterminated character literal: expected a closing \"'\""
            !valid || content.length == 1 -> null
            content.isEmpty() -> "A character literal cannot be empty"
            content.codePointCount(0, content.length) == 1 ->
                "This character needs two UTF-16 code units and does not fit in a Char; use a string literal"
            else -> "A character literal must contain exactly one character; use double quotes for a string"
        }
        message?.let { error(start, pos, it) }
        add(CHAR_LITERAL, start, if (valid && message == null) content[0] else null)
    }

    /**
     * `\` から始まるエスケープを読み、表す内容を返す。誤りがあれば報告して null を返す。
     * 行末の `\` は報告しない。続けて、リテラルが閉じていないことが報告される。
     */
    private fun readEscape(): String? {
        val start = pos
        pos++
        if (pos >= text.length || newlineLength(text, pos) > 0) {
            return null
        }
        val c = text.codePointAt(pos)
        pos += Character.charCount(c)
        SIMPLE_ESCAPES[c]?.let { return it }
        if (c == 'u'.code) return readUnicodeEscape(start)
        error(start, pos, "Unknown escape '${text.substring(start, pos)}'")
        return null
    }

    private fun readUnicodeEscape(start: Int): String? {
        if (!text.startsWith("{", pos)) {
            val digits = readHexDigits(max = 4)
            if (digits.length == 4) return digits.toInt(16).toChar().toString()
            error(start, pos, "Expected exactly 4 hexadecimal digits after '\\u'")
            return null
        }
        pos++
        val digits = readHexDigits(max = Int.MAX_VALUE)
        val terminated = text.startsWith("}", pos)
        if (terminated) pos++
        if (!terminated || digits.length !in 1..6) {
            error(start, pos, "Expected 1 to 6 hexadecimal digits and '}' after '\\u{'")
            return null
        }
        val value = digits.toInt(16)
        if (value > 0x10FFFF || value in 0xD800..0xDFFF) {
            error(start, pos, "U+${digits.uppercase()} is not a Unicode scalar value")
            return null
        }
        return Character.toString(value)
    }

    private fun readHexDigits(max: Int): String {
        val start = pos
        while (pos < text.length && pos - start < max && isDigit(text[pos], 16)) pos++
        return text.substring(start, pos)
    }

    // ---- 文字列リテラル(1.8.7、1.8.8) ----

    private fun lexStringStart() {
        val start = pos
        val raw = text.startsWith(RAW_QUOTE, pos)
        pos += if (raw) 3 else 1
        add(STRING_START, start)
        open.addLast(if (raw) Open.RAW_STRING else Open.ESCAPED_STRING)
        stringStarts.addLast(start)
    }

    private fun lexStringPart(raw: Boolean) {
        val start = pos
        when {
            isStringEnd(raw) -> {
                pos += if (raw) 3 else 1
                endString(start)
            }
            !raw && newlineLength(text, pos) > 0 -> {
                error(stringStarts.last(), pos, "Unterminated string literal: expected a closing '\"'")
                endString(start)
            }
            !raw && text[pos] == '\\' -> {
                val value = readEscape()
                add(STRING_ESCAPE, start, value)
            }
            text.startsWith("\${", pos) -> {
                pos += 2
                add(TEMPLATE_START, start)
                open.addLast(Open.TEMPLATE)
            }
            isTemplateName() -> lexTemplateName()
            else -> lexStringText(raw)
        }
    }

    /** 生文字列は、3 つ以上並んだ引用符の最後の 3 つで終わる */
    private fun isStringEnd(raw: Boolean): Boolean =
        if (raw) text.startsWith(RAW_QUOTE, pos) && !text.startsWith("\"", pos + 3) else text[pos] == '"'

    private fun endString(start: Int) {
        add(STRING_END, start)
        open.removeLast()
        stringStarts.removeLast()
    }

    private fun lexStringText(raw: Boolean) {
        val start = pos
        do pos++ while (pos < text.length && !endsStringText(raw))
        val content = text.substring(start, pos)
        add(STRING_TEXT, start, if (raw) content.replace("\r\n", "\n").replace('\r', '\n') else content)
    }

    private fun endsStringText(raw: Boolean): Boolean = when (text[pos]) {
        '"' -> isStringEnd(raw)
        '$' -> text.startsWith("{", pos + 1) || isTemplateName()
        '\\', '\n', '\r' -> !raw
        else -> false
    }

    private fun isTemplateName(): Boolean =
        text[pos] == '$' && pos + 1 < text.length &&
            (text[pos + 1] == '_' || IdentifierCharacters.isStart(text.codePointAt(pos + 1)))

    private fun lexTemplateName() {
        val prefix = pos
        pos++
        add(TEMPLATE_NAME_PREFIX, prefix)
        val start = pos
        skipIdentifierPart()
        val name = text.substring(start, pos)
        if (name == "this") {
            add(THIS, start)
            return
        }
        if (name in TokenKind.hardKeywords) {
            error(prefix, pos, "'$name' is a keyword and cannot be used in a template; for the text '$$name', escape the '$'")
        } else if (name.all { it == '_' }) {
            error(prefix, pos, "'$name' is not a name; for the text '$$name', escape the '$'")
        }
        add(IDENTIFIER, start, name)
    }

    /** 閉じていない文字列とテンプレートを、長さ 0 の字句で閉じる。構文解析が対応を確かめずに済むようにする */
    private fun closeStringsAtEndOfFile() {
        while (stringStarts.isNotEmpty()) {
            when (open.last()) {
                Open.ESCAPED_STRING, Open.RAW_STRING -> {
                    val quote = if (open.last() == Open.RAW_STRING) RAW_QUOTE else "\""
                    error(stringStarts.last(), pos, "Unterminated string literal: expected a closing '$quote'")
                    endString(pos)
                }
                Open.TEMPLATE -> {
                    add(TEMPLATE_END, pos)
                    open.removeLast()
                }
                else -> open.removeLast()
            }
        }
    }

    // ---- 文字の読み取り ----

    private fun skipToEndOfLine() {
        while (pos < text.length && newlineLength(text, pos) == 0) pos++
    }

    private fun skipIdentifierPart() {
        while (pos < text.length) {
            val c = text.codePointAt(pos)
            if (!IdentifierCharacters.isContinue(c)) return
            pos += Character.charCount(c)
        }
    }

    /** 今の位置にある、識別子の形をした文字の並び。なければ空。[pos] は進めない */
    private fun plainWordAtPos(): String {
        val start = pos
        if (start >= text.length || text[start] != '_' && !IdentifierCharacters.isStart(text.codePointAt(start))) return ""
        skipIdentifierPart()
        return text.substring(start, pos).also { pos = start }
    }

    companion object {
        private const val BOM = '\uFEFF'
        private const val RAW_QUOTE = "\"\"\""

        /** 引用符付きの識別子に使えない文字(1.4 の規則 5、`quoted_character`、1.1) */
        private const val FORBIDDEN_IN_NAMES = ".;[]/<>:\\$BOM"

        /** 1.5.2 の条件 2。`::` の後の `class` は別に扱う */
        private val BEFORE_SEMICOLON = setOf(
            IDENTIFIER, INT_LITERAL, BIGINT_LITERAL, FLOAT_LITERAL, CHAR_LITERAL, STRING_END,
            TRUE, FALSE, NULL, THIS, SUPER, RETURN, BREAK, CONTINUE, LABEL_REFERENCE,
            RIGHT_PAREN, RIGHT_BRACKET, RIGHT_BRACE, GREATER, STAR, QUESTION, NOT_NULL, PLUS_PLUS, MINUS_MINUS,
        )

        /** 1.5.2 の条件 3 */
        private val CONTINUATION = setOf(DOT, QUESTION_DOT, ELVIS, AND_AND, OR_OR)

        private val BEFORE_ANNOTATION_NAME = setOf(AT, DOT, COLON)

        private val BEFORE_MEMBER_NAME = setOf(DOT, QUESTION_DOT, COLON_COLON)

        private val BEFORE_LABEL_REFERENCE = setOf(BREAK, CONTINUE, RETURN, THIS, SUPER)

        /** 予約されているが、Garlic に構文のないキーワードと、代わりの書き方(1.6.1) */
        private val REMOVED_KEYWORDS = mapOf(
            TRY to "Garlic has no 'try'; use 'catching<E> { ... }' to turn a Java exception into a Result",
            CATCH to "Garlic has no 'catch'; use 'catching<E> { ... }' to turn a Java exception into a Result",
            FINALLY to "Garlic has no 'finally'; use 'use { ... }' to release a resource",
            THROW to "Garlic has no 'throw'; return a Result, or call 'panic(message)' if the program cannot continue",
        )

        private val SIMPLE_ESCAPES = mapOf(
            't' to "\t", 'b' to "\b", 'n' to "\n", 'r' to "\r", '\'' to "'", '"' to "\"", '\\' to "\\", '$' to "$",
        ).mapKeys { it.key.code }

        /** @param bracketEnds 閉じ忘れた `(` と `[` が終わったとみなす字句の開始位置と、そこで終わるかっこの数。[UnclosedBrackets] が決める */
        internal fun lex(source: SourceText, bracketEnds: Map<Int, Int>): LexedSource = Lexer(source, bracketEnds).lex()

        fun lex(source: SourceText): LexedSource = lex(source, emptyMap())

        private fun isBlank(c: Char) = c == ' ' || c == '\t' || c == '\u000C'

        private fun isDigit(c: Char, radix: Int = 10): Boolean = when (c) {
            in '0'..'9' -> c - '0' < radix
            in 'a'..'f', in 'A'..'F' -> radix == 16
            else -> false
        }
    }
}
