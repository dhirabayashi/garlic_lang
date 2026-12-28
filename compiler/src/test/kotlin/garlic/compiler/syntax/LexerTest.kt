package garlic.compiler.syntax

import garlic.compiler.syntax.TokenKind.*
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 期待値は仕様書第 1 章から導いた。節の番号は仕様書のもの。 */
class LexerTest {
    private fun lex(text: String): LexedSource = Lexer.lex(SourceText("test.grlc", text)).also(::checkLossless)

    /** 空白・コメント・ファイルの終わりを除いた字句。誤りがあれば失敗する */
    private fun tokens(text: String): List<Token> {
        val lexed = lex(text)
        assertEquals(emptyList(), lexed.diagnostics, text)
        return lexed.tokens.filter { !it.kind.isTrivia && it.kind != END_OF_FILE }
    }

    private fun kinds(text: String) = tokens(text).map { it.kind }.let {
        // 1 行の式を調べるテストでは、ファイルの終わりに挿入されるセミコロンは見ない
        if (it.lastOrNull() == SEMICOLON) it.dropLast(1) else it
    }

    /** 字句の綴りを空白でつないだもの。挿入されたセミコロンは `<;>` */
    private fun spell(text: String): String {
        val lexed = lex(text)
        return lexed.tokens.filter { !it.kind.isTrivia && it.kind != END_OF_FILE }.joinToString(" ") {
            if (it.kind == SEMICOLON && it.start == it.end) "<;>" else lexed.textOf(it)
        }
    }

    private fun value(text: String): Any? = tokens(text).first().value

    /** 誤りの範囲の文字列。1 つだけでなければ失敗する */
    private fun errorIn(text: String, message: String = ""): String {
        val lexed = lex(text)
        val error = lexed.diagnostics.singleOrNull()
            ?: throw AssertionError("$text: エラーは 1 つのはず: ${lexed.diagnostics}")
        assertTrue(message in error.message, "$text: ${error.message}")
        return text.substring(error.start, error.end)
    }

    // ---- 1.1 と 1.2 ----

    @Test
    fun `1_1 先頭の BOM だけを無視する`() {
        assertEquals(listOf(VAL), kinds("\uFEFFval"))
        assertEquals("\uFEFF", errorIn("val \uFEFFx = 1", "U+FEFF"))
        assertEquals("\uFEFF", errorIn("\uFEFF\uFEFFval"))
        assertEquals("a\uFEFFb", tokens("\"a\uFEFFb\"")[1].value)
        assertEquals('\uFEFF', value("'\uFEFF'"))
        assertEquals("`a\uFEFFb`", errorIn("`a\uFEFFb`"))
        // 識別子の一部にもならない
        assertEquals("\uFEFF", errorIn("a\uFEFFb"))
    }

    @Test
    fun `1_1 正しくない UTF-8`() {
        val diagnostics = mutableListOf<Diagnostic>()
        val source = SourceText.decode("a.grlc", "π\n".toByteArray() + 0xFF.toByte() + 'x'.code.toByte(), diagnostics)
        assertEquals(listOf(2 to 3), diagnostics.map { it.start to it.end })
        assertEquals("π\n\uFFFDx", source.text)

        diagnostics.clear()
        SourceText.decode("a.grlc", "a".toByteArray() + 0xE3.toByte(), diagnostics) // 途中で終わる
        assertEquals(1, diagnostics.single().start)

        diagnostics.clear()
        assertEquals("val 名前 = '😀'", SourceText.decode("a.grlc", "val 名前 = '😀'".toByteArray(), diagnostics).text)
        assertEquals(emptyList(), diagnostics)
    }

    @Test
    fun `1_1_1 行末は LF と CR と CR LF`() {
        for (newline in listOf("\n", "\r", "\r\n")) {
            assertEquals("a <;> b <;>", spell("a${newline}b"))
            assertEquals("a <;> b <;>", spell("a // x${newline}b"))
        }
        val source = SourceText("a.grlc", "a\nb\r\nc\rd\n")
        assertEquals(listOf(1, 1, 2, 2, 2, 3, 3, 4, 4, 5), (0..9).map(source::lineAt))
    }

    @Test
    fun `1_2 空白は 4 種類だけ`() {
        assertEquals("a b <;>", spell("a \t\u000Cb"))
        assertEquals("\u00A0", errorIn("val\u00A0b", "U+00A0"))
        assertEquals("\u000B", errorIn("val \u000Bb", "U+000B"))
        assertEquals("#", errorIn("a # b", "'#'"))
        assertEquals("😀", errorIn("a 😀 b", "U+1F600"))
    }

    // ---- 1.3 ----

    @Test
    fun `1_3 コメント`() {
        assertEquals("a b <;>", spell("a /* x /* y */ z */ b"))
        assertEquals("a b <;>", spell("a /**/ b"))
        assertEquals("a b <;>", spell("a /*/ */ b"))
        assertEquals("a b <;>", spell("a /* // */ b"))
        assertEquals("a <;>", spell("a // /* b"))
        assertEquals("/* a /* b */ c", errorIn("x /* a /* b */ c", "Unterminated block comment"))
        // 引用符には意味がない
        assertEquals(listOf(STRING_START, STRING_TEXT, STRING_END), kinds("/* \"*/\" */\""))
    }

    // ---- 1.4 ----

    @Test
    fun `1_4 識別子`() {
        for (name in listOf("a", "_a", "_1", "名前", "π", "a1_b", "a\u200Db", "𠮷")) {
            assertEquals(listOf(Token(IDENTIFIER, 0, name.length, name)), tokens(name).dropLast(1), name)
        }
        assertEquals(listOf("when", "_", "a b", "a\$b"), listOf("`when`", "`_`", "`a b`", "`a\$b`").map(::value))
        assertEquals("__", errorIn("val __ = 1", "underscores"))
        assertEquals("$", errorIn("val a\$b = 1", "back quotes"))
        for (c in ".;[]/<>:\\") assertEquals("`a${c}b`", errorIn("x + `a${c}b` + y", "'$c'"))
        assertEquals("``", errorIn("``", "empty"))
        assertEquals("`a b", errorIn("`a b\nc", "Unterminated"))
    }

    @Test
    fun `1_1_2 XID_Start と XID_Continue`() {
        // Java の API と結果が違う文字(IdentifierCharacters の説明を参照)
        for (c in listOf(0x37A, 0x2E2F, 0x309B, 0xFC5E, 0xFC63, 0xFDFA, 0xFE70, 0xFE74, 0xFE7E, 0x00, 0xAD, 0xFEFF)) {
            assertEquals(false to false, IdentifierCharacters.isStart(c) to IdentifierCharacters.isContinue(c), "%04X".format(c))
        }
        for (c in listOf(0xE33, 0xEB3, 0xFF9E, 0xFF9F, 0x200C, 0x200D, 0x301, 0x661, '_'.code, '0'.code)) {
            assertEquals(false to true, IdentifierCharacters.isStart(c) to IdentifierCharacters.isContinue(c), "%04X".format(c))
        }
        for (c in listOf('a'.code, 'Z'.code, 0x3C0, 0xFE71, 0xFE7F, 0xFC64, 0x20BB7, 0x2118)) {
            assertEquals(true to true, IdentifierCharacters.isStart(c) to IdentifierCharacters.isContinue(c), "%04X".format(c))
        }
    }

    // ---- 1.5 ----

    @Test
    fun `1_5_2 セミコロンを挿入する字句と、しない字句`() {
        val inserting = listOf(
            "a", "`a`", "1", "1n", "1.5", "'a'", "\"a\"", "\"\"\"a\"\"\"", "true", "false", "null", "this", "super",
            "return", "break", "continue", "a::class", "break@a", ")", "]", "}", ">", "*", "?", "!!", "++", "--",
        )
        for (end in inserting) assertEquals("$end <;> x <;>".replace(" ", ""), spell("$end\nx").replace(" ", ""), end)

        val notInserting = TokenKind.entries.mapNotNull { kind -> kind.text.takeIf { kind >= AS } } - inserting.toSet() -
            setOf("try", "catch", "finally", "throw") + "a@"
        assertTrue("class" in notInserting && "else" in notInserting && "_" in notInserting && ">=" in notInserting)
        for (end in notInserting) {
            // 開いたままの ( と [ の中では、ファイルの終わりにも挿入しない(条件 1)
            val atEnd = if (end == "(" || end == "[") "" else " <;>"
            assertEquals("$end x$atEnd", spell("$end\nx"), end)
        }
    }

    @Test
    fun `1_5_2 続きの字句の前には挿入しない`() {
        for (next in listOf(".", "?.", "?:", "&&", "||")) {
            assertEquals("a $next b <;>", spell("a\n\n  // x\n  /* y */ $next b"))
        }
        for (next in listOf("..", "..<", "?", "::", "+", "-", "else", "->", ":", "as", "!in", ")", "]", "}", "{", "=")) {
            assertEquals("a <;> $next b", spell("a\n$next b").removeSuffix(" <;>"), next)
        }
    }

    @Test
    fun `1_5_2 かっこの中では挿入しない`() {
        assertEquals("( a b ) <;>", spell("(\na\nb\n)\n"))
        assertEquals("[ a ] <;>", spell("[\na\n]"))
        assertEquals("{ a <;> b <;> } <;>", spell("{\na\nb\n}\n"))
        assertEquals("f ( { a <;> b <;> } c ) <;> d <;>", spell("f({\na\nb\n}\nc\n)\nd"))
        assertEquals("{ ( a ) <;> b <;> } <;>", spell("{ (\na\n)\nb\n}"))
        assertEquals("\" \${ a b } \" <;> c <;>", spell("\"\${\na\nb\n}\"\nc"))
        assertEquals("\" \${ { a <;> b <;> } c } \" <;>", spell("\"\${{\na\nb\n}\nc\n}\""))
    }

    @Test
    fun `1_5_2 ブロックコメントとファイルの終わり`() {
        assertEquals("a <;> b <;>", spell("a /*\n*/ b"))
        assertEquals("a <;> b <;>", spell("a /*\r*/ b"))
        assertEquals("a :: /* */ class <;> x <;>".replace("/* */ ", ""), spell("a:: /* */ class\nx"))
        assertEquals("a b <;>", spell("a /* */ b"))
        assertEquals("a . b <;>", spell("a /*\n*/ .b"))
        assertEquals("a <;>", spell("a  // x"))
        assertEquals("a +", spell("a +\n"))
        assertEquals("( a", spell("(a\n"))
        assertEquals("", spell("\n\n"))
    }

    @Test
    fun `1_5_2 挿入する位置は直前の字句の直後`() {
        val semicolon = tokens("ab /* x */ // y\n\nc").first { it.kind == SEMICOLON }
        assertEquals(2 to 2, semicolon.start to semicolon.end)
    }

    @Test
    fun `1_5_1 明示したセミコロンと、挿入したセミコロンは並んでよい`() {
        assertEquals("a ; b ; ;", spell("a; b;\n;\n"))
        assertEquals("a <;> ;", spell("a\n;"))
    }

    // ---- 1.6 と 1.7 ----

    @Test
    fun `1_6 キーワード`() {
        val hard = "as break class continue do else false for fun if import in interface is null object package " +
            "return super this true val var when while catch finally throw try"
        assertEquals(hard.split(" ").toSet(), TokenKind.hardKeywords.keys)
        val soft = "abstract companion const constructor data enum file get infix init inline internal open operator " +
            "out override private protected public reified sealed set test vararg where go defer select"
        for (word in soft.split(" ")) assertEquals(listOf(IDENTIFIER), kinds(word), word)
        for ((word, hint) in listOf("try" to "catching", "catch" to "catching", "finally" to "use", "throw" to "panic")) {
            assertEquals(word, errorIn("a + $word", hint))
            // Java のメンバーの名前として書いた場合
            for (dot in listOf(".", "?.", "::")) assertEquals(word, errorIn("a$dot$word", "`$word`"))
        }
    }

    @Test
    fun `1_7 演算子と記号`() {
        // 仕様書の表をそのまま並べたもの
        val table = "+ - * / % &+ &- &* = += -= *= /= %= &+= &-= &*= ++ -- == != === !== < <= > >= && || ! !in !is " +
            "!! ? ?. ?: as? . .. ..< :: , : -> @ _ ( ) [ ] { }"
        val spellings = table.split(" ")
        for (spelling in spellings) assertEquals(spelling, tokens(spelling).first().kind.text, spelling)
        assertEquals(spellings.toSet(), TokenKind.entries.filter { it >= PLUS }.map { it.text }.toSet())
    }

    @Test
    fun `1_2 最長一致`() {
        assertEquals(listOf(NOT, IDENTIFIER), kinds("!inside"))
        assertEquals(listOf(NOT, IDENTIFIER), kinds("!is_"))
        assertEquals(listOf(NOT, IDENTIFIER), kinds("!in名"))
        assertEquals(listOf(NOT_IN, LEFT_PAREN), kinds("!in(").take(2))
        assertEquals(listOf(NOT_IS), kinds("!is"))
        assertEquals(listOf(AS, QUESTION), kinds("as ?"))
        assertEquals(listOf(SAFE_AS, DOT), kinds("as?."))
        assertEquals(listOf(IDENTIFIER, QUESTION_DOT, DOT, IDENTIFIER), kinds("x?..y"))
        assertEquals(listOf(IDENTIFIER, QUESTION, RANGE, IDENTIFIER), kinds("x? .. y"))
        assertEquals(listOf(GREATER, GREATER), kinds(">>"))
        assertEquals(listOf(GREATER, GREATER_EQUAL), kinds(">>="))
        assertEquals(listOf(COLON, ASSIGN), kinds(":="))
        assertEquals(listOf(WRAPPING_PLUS, PLUS), kinds("&++"))
        assertEquals(listOf(NOT_NULL, NOT), kinds("!!!"))
    }

    @Test
    fun `1_7_1 ビット演算の記号は誤り`() {
        for ((c, hint) in listOf("&" to "'and'", "|" to "'or'", "^" to "'xor'", "~" to "'inv()'")) {
            assertEquals(c, errorIn("a $c b", hint))
        }
    }

    @Test
    fun `1_7_3 ラベルとアノテーション`() {
        assertEquals(listOf(LABEL, FOR), kinds("outer@ for"))
        assertEquals("outer", value("outer@ for"))
        assertEquals(listOf(IDENTIFIER, AT, IDENTIFIER), kinds("a @b"))
        for (word in listOf("break", "continue", "return", "this", "super")) {
            val (keyword, reference) = tokens("$word@outer")
            assertEquals(word, keyword.kind.text)
            assertEquals(Token(LABEL_REFERENCE, word.length, word.length + 6, "outer"), reference)
        }
        assertEquals(listOf(BREAK, AT, IDENTIFIER), kinds("break @outer"))
        assertEquals(listOf(BREAK, AT), kinds("break@ outer").take(2))
        assertEquals(listOf(RETURN, AT, IF), kinds("return@if"))
        assertEquals(listOf(THIS, AT, UNDERSCORE), kinds("this@_"))
        assertEquals(listOf(IF, AT, IDENTIFIER), kinds("if@a"))
        assertEquals(listOf(IDENTIFIER, AT), kinds("`a`@"))
        assertEquals(listOf(UNDERSCORE, AT), kinds("_@"))
        assertEquals(listOf(AT, IDENTIFIER, COLON, IDENTIFIER), kinds("@file:Suppress"))
        assertEquals("@ A @ B fun", spell("@A@B fun"))
        assertEquals("@ p . A @ p . B fun", spell("@p.A@p.B fun"))
        assertEquals("@ file : A @ file : B <;>", spell("@file:A@file:B"))
        // 空白があれば、アノテーション名の続きではない
        assertEquals(listOf(COLON, LABEL, LEFT_BRACE, RIGHT_BRACE), kinds(": a@{}"))
        assertEquals(listOf(LABEL, LEFT_BRACE, IDENTIFIER, RIGHT_BRACE), kinds("lit@{x}"))
    }

    // ---- 1.8.1 から 1.8.5 ----

    @Test
    fun `1_8_2 整数リテラル`() {
        val expected = mapOf(
            "0" to 0L, "42" to 42L, "1_000_000" to 1_000_000L, "0xFF_EC_DE_5E" to 0xFFECDE5E, "0Xab" to 0xABL,
            "0b1010_0101" to 0b1010_0101L, "0B1" to 1L, "0x1e3" to 0x1E3L, "0xf" to 15L,
        )
        for ((text, number) in expected) {
            assertEquals(listOf(INT_LITERAL), kinds(text), text)
            assertEquals(BigInteger.valueOf(number), value(text), text)
        }
        assertEquals(BigInteger("99999999999999999999"), value("99999999999999999999"))
        assertEquals(listOf(MINUS, INT_LITERAL), kinds("-1"))
    }

    @Test
    fun `1_8_3 BigInt リテラル`() {
        for ((text, number) in listOf("0n" to "0", "1_0n" to "10", "0xFFn" to "255", "0b11n" to "3")) {
            assertEquals(listOf(BIGINT_LITERAL), kinds(text), text)
            assertEquals(BigInteger(number), value(text), text)
        }
        assertEquals(listOf(INT_LITERAL, IDENTIFIER), kinds("1 n"))
    }

    @Test
    fun `1_8_4 浮動小数点リテラル`() {
        val expected = mapOf(
            "3.14" to 3.14, "0.5" to 0.5, "1e9" to 1e9, "6.022e23" to 6.022e23, "1.5e-3" to 1.5e-3, "1E+2" to 100.0,
            "1_0.2_5" to 10.25, "1e1_0" to 1e10, "1e05" to 1e5, "0e999" to 0.0, "0E5" to 0.0, "0.0" to 0.0,
            "1.7976931348623157e308" to Double.MAX_VALUE, "4.9e-324" to Double.MIN_VALUE,
            "2.5f" to 2.5f, "1e3f" to 1000f, "1f" to 1f, "0F" to 0f, "16777217.0000001f" to 16777218f,
        )
        for ((text, number) in expected) {
            assertEquals(listOf(FLOAT_LITERAL), kinds(text), text)
            assertEquals<Any?>(number, value(text), text)
        }
        assertIs<Float>(value("0f"))
        for (text in listOf("1e400", "1e-400", "1e39f", "1e-50f", "1e99999999999")) {
            assertEquals(text, errorIn(text, "out of the range"))
        }
        assertEquals(listOf(DOT, INT_LITERAL), kinds(".5"))
        assertEquals(listOf(INT_LITERAL, DOT), kinds("5."))
        assertEquals(listOf(INT_LITERAL, DOT, IDENTIFIER), kinds("5.e3"))
    }

    @Test
    fun `1_8_5 範囲演算子`() {
        assertEquals(listOf(INT_LITERAL, RANGE, INT_LITERAL), kinds("0..5"))
        assertEquals(listOf(INT_LITERAL, RANGE_UNTIL, IDENTIFIER), kinds("0..<n"))
        assertEquals(listOf(FLOAT_LITERAL, RANGE, FLOAT_LITERAL), kinds("0.5..1.5"))
        assertEquals(listOf(INT_LITERAL, DOT, IDENTIFIER, LEFT_PAREN, RIGHT_PAREN), kinds("1.toString()"))
        assertEquals(listOf(INT_LITERAL, DOT, IDENTIFIER), kinds("1._x"))
    }

    @Test
    fun `1_8_1 数値リテラルの誤りは、リテラル全体で 1 つ`() {
        val underscore = listOf("1__000", "0x_FF", "0xF__F", "0b1_", "1_", "1_.5", "1._5", "1.0_", "1_e3", "1e_3", "1e3_", "1_n", "1_f", "0_")
        for (text in underscore) assertEquals(text, errorIn("a + $text + b", "'_'").trim(), text)
        for (text in listOf("007", "00.5", "007.5", "007e2", "007f", "00", "00n", "0_1")) {
            assertEquals(text, errorIn("a + $text + b", "cannot start with '0'"), text)
        }
        for (text in listOf("12abc", "123nabc", "1.5foo", "1e", "1ex", "0b12", "0xG", "1.5n", "1名", "1.5ff", "0b1f")) {
            assertEquals(text, errorIn("a + $text + b", "Unexpected"), text)
        }
        for (text in listOf("0x", "0b", "0xn")) assertEquals(text, errorIn("$text + b", "at least one digit"), text)
        for (text in listOf("123L", "123l", "0xFFL")) assertEquals(text, errorIn("$text + b", "64-bit"), text)
        for (text in listOf("123u", "123U", "1UL")) assertEquals(text, errorIn("$text + b", "unsigned"), text)
        assertEquals("1e", errorIn("1e+x"))
        for (text in listOf("1uL", "1ul", "1Ul")) assertEquals(text, errorIn(text, "unsigned"), text)
        assertEquals("1.5L", errorIn("1.5L", "Unexpected 'L'"))
        assertNull(lex("123L").tokens.first().value)
    }

    // ---- 1.8.6 ----

    @Test
    fun `1_8_6 文字リテラル`() {
        val expected = mapOf(
            "'a'" to 'a', "'π'" to 'π', "'\"'" to '"', "'$'" to '$', "'\\t'" to '\t', "'\\b'" to '\b', "'\\n'" to '\n', "'\\r'" to '\r',
            "'\\''" to '\'', "'\\\"'" to '"', "'\\\\'" to '\\', "'\\$'" to '$', "'\\u0041'" to 'A',
            "'\\u{3C0}'" to 'π', "'\\u{41}'" to 'A', "'\\u{000041}'" to 'A', "'\\uD800'" to '\uD800',
        )
        for ((text, c) in expected) {
            assertEquals(listOf(CHAR_LITERAL), kinds(text), text)
            assertEquals(c, value(text), text)
        }
    }

    @Test
    fun `1_8_6 文字リテラルの誤り`() {
        assertEquals("''", errorIn("''", "empty"))
        assertEquals("'ab'", errorIn("'ab'", "exactly one"))
        assertEquals("'😀'", errorIn("'😀'", "UTF-16"))
        assertEquals("'\\u{1F600}'", errorIn("'\\u{1F600}'", "UTF-16"))
        assertEquals("'a", errorIn("'a\n", "Unterminated"))
        assertEquals("'\\", errorIn("'\\\n", "Unterminated"))
        assertEquals("'''", errorIn("'''", "single quote"))
        for (escape in listOf("\\0", "\\f", "\\x", "\\U", "\\名")) assertEquals(escape, errorIn("'$escape'", "Unknown escape"))
        assertEquals("\\u12", errorIn("'\\u12'", "4 hexadecimal"))
        for (escape in listOf("\\u{D800}", "\\u{DFFF}", "\\u{110000}")) assertEquals(escape, errorIn("'$escape'", "scalar"))
        for (escape in listOf("\\u{}", "\\u{0000041}", "\\u{41")) assertEquals(escape, errorIn("'$escape'", "1 to 6"))
    }

    // ---- 1.8.7 と 1.8.8 ----

    /** 文字列だけからなるソースの内容。テンプレートは `{式}` と表す */
    private fun content(text: String): String {
        val lexed = lex(text)
        assertEquals(emptyList(), lexed.diagnostics, text)
        return lexed.tokens.filter { it.kind != SEMICOLON }.joinToString("") {
            when (it.kind) {
                STRING_TEXT, STRING_ESCAPE -> it.value as String
                TEMPLATE_START -> "{"
                TEMPLATE_END -> "}"
                TEMPLATE_NAME_PREFIX -> "$"
                STRING_START, STRING_END, END_OF_FILE -> ""
                else -> lexed.textOf(it)
            }
        }
    }

    @Test
    fun `1_8_7 文字列リテラル`() {
        assertEquals("", content("\"\""))
        assertEquals("a\tb'\"", content("\"a\\tb'\\\"\""))
        assertEquals("😀\uD800", content("\"\\u{1F600}\\uD800\""))
        assertEquals("\uDBFF\uDFFF", content("\"\\u{10FFFF}\""))
        assertEquals("\"a\\", errorIn("\"a\\\nb", "Unterminated"))
        assertEquals("// /* x", content("\"// /* x\""))
        assertEquals("\"a\"", errorIn("\"a\nb", "Unterminated") + "\"")
        assertEquals("\\0", errorIn("\"\\0\"", "Unknown escape"))
        // 次の行からは、ふつうに字句に分ける
        assertEquals("\" a  <;> b <;>", spell("\"a\nb"))
    }

    @Test
    fun `1_8_7 生文字列`() {
        val q = "\"\"\""
        assertEquals("", content("$q$q"))
        assertEquals("a\\tb", content("${q}a\\tb$q"))
        assertEquals("abc$q", content("${q}abc$q$q"))
        assertEquals("a\"\"b\"", content("${q}a\"\"b\"$q"))
        assertEquals("a\nb\nc\nd", content("${q}a\r\nb\rc\nd$q"))
        assertEquals("{x}\"", content("$q\${x}\"$q"))
        assertEquals("${q}a\"\" b", errorIn("${q}a\"\" b", "Unterminated"))
    }

    @Test
    fun `1_8_8 テンプレート`() {
        assertEquals("Hello, \$name!", content("\"Hello, \$name!\""))
        assertEquals("\$name.length", content("\"\$name.length\""))
        assertEquals(
            listOf(STRING_START, TEMPLATE_NAME_PREFIX, THIS, STRING_TEXT, STRING_END), kinds("\"\$this@a\""),
        )
        // `$` の後が名前でも `{` でもなければ、ただの文字
        for (text in listOf("cost: $5", "$", "$ a", "$$", "\$`a`", "a$.")) {
            assertEquals(listOf(STRING_START, STRING_TEXT, STRING_END), kinds("\"$text\""), text)
            assertEquals(text, content("\"$text\""), text)
        }
        assertEquals("$\$a", content("\"$\$a\""))
        assertEquals("\$name", content("\"\\\$name\""))
        assertEquals("{xs.joinToString(, )}", content("\"\${xs.joinToString(\", \")}\""))
        assertEquals("{f{a}}", content("\"\${f{a}}\""))
        assertEquals("{a{b}}", content("\"\${\"a\${b}\"}\""))
        assertEquals("{\$}name", content("\"\"\"\${\"\$\"}name\"\"\""))
        assertEquals("\$if", errorIn("\"\$if\"", "keyword"))
        assertEquals("\$_", errorIn("\"\$_\"", "not a name"))
    }

    // ---- 誤りからの回復 ----

    @Test
    fun `誤った文字は、セミコロンの挿入に影響しない`() {
        assertEquals("1 <;> ； b <;>", spell("1；\nb"))
        assertEquals("1 <;> ； b <;>", spell("1\n；b"))
        assertEquals("1 ； . b <;>", spell("1；\n.b"))
    }

    @Test
    fun `UTF-8 でないファイルでは、誤った文字を重ねて報告しない`() {
        val diagnostics = mutableListOf<Diagnostic>()
        val source = SourceText.decode("a.grlc", "\uFEFFfun main() { }\n".toByteArray(Charsets.UTF_16LE), diagnostics)
        assertEquals(1, diagnostics.size)
        assertEquals(emptyList(), Lexer.lex(source).also(::checkLossless).diagnostics)
    }

    @Test
    fun `かっこを閉じ忘れても、波かっこの外では挿入が戻る`() {
        assertEquals("{ f ( x } <;> b <;> c <;>", spell("{\nf(x\n}\nb\nc"))
        assertEquals("{ a ) <;> b <;> } <;> c <;>", spell("{\na)\nb\n}\nc"))
        assertEquals("( { ) <;> a <;> } b ) <;>", spell("({\n)\na\n}\nb)"))
        assertEquals("} <;> a <;>", spell("}\na"))
    }

    @Test
    fun `閉じていない文字列とテンプレートも、開始と終了が対応する`() {
        for (text in listOf("\"", "\"\${", "\"\${(\"a\${{x", "\"\"\"\${a", "\"a\${b\nc", "\"\\", "'\\", "`", "/*", "\$")) {
            val lexed = lex(text)
            assertTrue(lexed.diagnostics.isNotEmpty(), text)
        }
    }

    @Test
    fun `どこで切れたソースでも、最後まで字句に分けられる`() {
        val text = "fun f() {\r\n  val s = \"a\\u{41}\${g(\"\"\"x\$y\"\" \"\"\"\")}\" /* /* */ */ !in 0x1F_n 1.5e-3f 'a' `b c` x@{ 😀 }\n}"
        for (end in 0..text.length) {
            for (start in listOf(0, end / 2)) lex(text.substring(start, end))
        }
    }
}

/** 字句の範囲を順につなぐとソース全体になり、文字列とテンプレートの開始と終了が対応することを確かめる。 */
internal fun checkLossless(lexed: LexedSource) {
    val text = lexed.source.text
    var end = 0
    val open = ArrayDeque<TokenKind>()
    for (token in lexed.tokens) {
        assertEquals(end, token.start, "すき間か重なりがある: $token")
        assertTrue(token.end >= token.start)
        if (token.start == token.end) {
            assertTrue(token.kind in setOf(SEMICOLON, TEMPLATE_END, STRING_END, END_OF_FILE), "$token")
        }
        end = token.end
        when (token.kind) {
            STRING_START, TEMPLATE_START -> open.addLast(token.kind)
            STRING_END -> assertEquals(STRING_START, open.removeLastOrNull())
            TEMPLATE_END -> assertEquals(TEMPLATE_START, open.removeLastOrNull())
            else -> {}
        }
    }
    assertEquals(text.length, end)
    assertEquals(emptyList(), open.toList())
    assertEquals(END_OF_FILE, lexed.tokens.last().kind)
    for (diagnostic in lexed.diagnostics) {
        assertTrue(diagnostic.start in 0..<diagnostic.end && diagnostic.end <= text.length, "$diagnostic")
    }
}
