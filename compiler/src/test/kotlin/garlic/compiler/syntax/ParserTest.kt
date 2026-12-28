package garlic.compiler.syntax

import garlic.compiler.cases.CaseReader
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 期待値は仕様書第 2 章から導いた。節の番号は仕様書のもの。木の書き方は [SyntaxRenderer] にある。 */
class ParserTest {
    private fun parseExpression(text: String) = Parser.parseExpression(SourceText("test.grlc", text)).also(::checkLossless)
    private fun parseType(text: String) = Parser.parseType(SourceText("test.grlc", text)).also(::checkLossless)

    private fun renderExpression(tree: SyntaxTree) =
        SyntaxRenderer(tree).render(ExpressionSyntax.of(tree.root.nodes.first()))

    private fun renderType(tree: SyntaxTree) = SyntaxRenderer(tree).render(TypeSyntax.of(tree.root.nodes.first()))

    private fun assertExpression(expected: String, text: String) {
        val tree = parseExpression(text)
        assertEquals(emptyList(), tree.diagnostics, text)
        assertEquals(expected, renderExpression(tree), text)
    }

    private fun assertType(expected: String, text: String) {
        val tree = parseType(text)
        assertEquals(emptyList(), tree.diagnostics, text)
        assertEquals(expected, renderType(tree), text)
    }

    /** エラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むことを確かめ、木の書き方を返す */
    private fun assertError(text: String, at: String, message: String, type: Boolean = false): String {
        val tree = if (type) parseType(text) else parseExpression(text)
        val error = tree.diagnostics.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${tree.diagnostics}")
        assertEquals(at, text.substring(error.start, error.end), "$text: ${error.message}")
        assertTrue(message in error.message, "$text: ${error.message}")
        return if (type) renderType(tree) else renderExpression(tree)
    }

    // ---- 型 ----

    @Test
    fun `2_5 型`() {
        assertType("Int", "Int")
        assertType("String?", "String?")
        assertType("Map<String, List<Int>>", "Map<String, List<Int>>")
        assertType("java.util.List<String?>?", "java.util.List<String?>?")
        assertType("Comparable<in T>", "Comparable<in T>")
        assertType("List<out T>", "List<out T>")
        assertType("List<*>", "List<*>")
        assertType("Map<K, V>", "Map<K, V,>")
        assertType("Outer<Int>.Inner<String>", "Outer<Int>.Inner<String>")
    }

    @Test
    fun `2_5 関数型とかっこで囲んだ型`() {
        assertType("((Int, Int) -> Int)", "(Int, Int) -> Int")
        assertType("(() -> Unit)", "() -> Unit")
        assertType("((x: Int, y: Int) -> Int)", "(x: Int, y: Int,) -> Int")
        assertType("paren(A)", "(A)")
        assertType("((A) -> ((B) -> C))", "(A) -> (B) -> C")
        assertType("paren((() -> Unit))?", "(() -> Unit)?")
        assertType("(() -> Unit?)", "() -> Unit?")
        assertType("(StringBuilder.() -> Unit)", "StringBuilder.() -> Unit")
        assertType("(A.B.(C) -> D)", "A.B.(C) -> D")
        assertType("(paren(A).(B) -> C)", "(A).(B) -> C")
        assertType("paren(paren(((A?) -> B)))", "(((A?) -> B))")
    }

    @Test
    fun `2_5 out は名前としても使える`() {
        assertType("List<out>", "List<out>")
        assertType("List<out.T>", "List<out.T>")
        assertType("List<out<T>>", "List<out<T>>")
        assertType("List<out (() -> A)>", "List<out () -> A>")
        assertType("List<out out>", "List<out out>")
        assertError("List<`out` T>", "T", "Expected ',' or '>'", type = true)
    }

    @Test
    fun `2_7_8 レシーバの後の QUESTION_DOT を分ける`() {
        assertType("(String?.() -> Int)", "String?.() -> Int")
        assertType("(List<A>?.(B) -> C)", "List<A>?.(B) -> C")
        assertType("(paren((() -> A))?.() -> B)", "(() -> A)?.() -> B")
    }

    @Test
    fun `2_7_3 閉じる GREATER_EQUAL を分ける`() {
        for (text in listOf("List<A>= x", "Map<A, List<B>>= x")) {
            val tree = parseType(text)
            assertEquals(text.substringBefore("="), renderType(tree))
            assertEquals(listOf(text.indexOf("=")), tree.diagnostics.map { it.start }) // 型の後の = は読まない
        }
        assertError("super<A>= x", "=", "statement")
    }

    @Test
    fun `型の誤り`() {
        assertError("String??", "?", "only one '?'", type = true)
        assertError("A??.(B) -> C", "?.", "only one '?'", type = true)
        assertError("A? ?.(B) -> C", "?.", "only one '?'", type = true)
        assertType("(paren(A?)?.(B) -> C)", "(A?)?.(B) -> C")
        assertError("String?.Foo", "?.", "Unexpected", type = true)
        assertError("(Int, Int)", ")", "Expected '->'", type = true)
        assertError("List<>", ">", "Expected a type", type = true)
        assertError("List<Int", "Int", "Expected ',' or '>'", type = true)
        assertEquals("Map<String, Int>", assertError("Map<String Int>", "Int", "Expected ',' or '>'", type = true))
        assertEquals("<!>", assertError("T & Any", "&", "'&'", type = true))
        assertEquals("java.<?>", assertError("java.", ".", "Expected a name", type = true))
        assertEquals("java.<?>.List", assertError("java.in.List", "in", "`in`", type = true))
        assertEquals("Map<<?>, Int>", assertError("Map<, Int>", ",", "Expected a type", type = true))
        assertError("(1)", "1", "Expected a type", type = true)
        assertError("()", ")", "Expected '->'", type = true)
        assertError("1", "1", "Expected a type", type = true)
    }

    // ---- 演算子の優先順位 ----

    @Test
    fun `2_6_4 優先順位`() {
        assertExpression("(a + (b * c))", "a + b * c")
        assertExpression("(x ?: (y + 1))", "x ?: y + 1")
        assertExpression("(i in (0 ..< n))", "i in 0 ..< n")
        assertExpression("((-x) as Int)", "-x as Int")
        assertExpression("((!xs.isEmpty()) && done)", "!xs.isEmpty() && done")
        assertExpression("((x and 1) == 0)", "x and 1 == 0")
        assertExpression("(a shl (1 + b))", "a shl 1 + b")
        assertExpression("(-x.abs())", "-x.abs()")
        assertExpression("(-2.pow(3))", "-2.pow(3)")
    }

    @Test
    fun `2_6_4 二項演算子のすべての優先順位の組`() {
        // 弱い順。表の 13 から 4 まで。右辺が型の is と as は次のテストで調べる
        val levels = listOf("||", "&&", "==", "<", "in", "?:", "shl", "..", "+", "*")
        for ((i, weak) in levels.withIndex()) {
            for (strong in levels.drop(i + 1)) {
                assertExpression("(a $weak (b $strong c))", "a $weak b $strong c")
                assertExpression("((a $strong b) $weak c)", "a $strong b $weak c")
            }
        }
        for (operator in levels - "<") assertExpression("((a $operator b) $operator c)", "a $operator b $operator c")
    }

    @Test
    fun `2_6_4 同じ優先順位の演算子`() {
        for (group in listOf(
            listOf("*", "/", "%", "&*"), listOf("+", "-", "&+", "&-"), listOf("..", "..<"), listOf("in", "!in"),
            listOf("==", "!=", "===", "!=="), listOf("shl", "and", "to"),
        )) {
            for (first in group) for (second in group) {
                assertExpression("((a $first b) $second c)", "a $first b $second c")
            }
        }
        for (comparison in listOf("<", ">", "<=", ">=")) assertExpression("(a $comparison b)", "a $comparison b")
    }

    @Test
    fun `2_6_4 is と as`() {
        assertExpression("((x is A) && (y !is B))", "x is A && y !is B")
        assertExpression("((x as? Int) ?: 0)", "x as? Int ?: 0")
        assertExpression("((a as B) as C)", "a as B as C")
        assertExpression("(((a in b) is C) == d)", "a in b is C == d")
        assertExpression("((x as Int) * 2)", "x as Int * 2")
        assertExpression("(f as ((A) -> B))", "f as (A) -> B")
    }

    @Test
    fun `2_6_4 is の後に、より強い演算子は書けない`() {
        for (operator in listOf("?:", "to", "..", "+", "*")) {
            for (check in listOf("is", "!is")) assertError("x $check A $operator b", operator, "parentheses")
            assertExpression("(paren((x is A)) $operator b)", "(x is A) $operator b")
            assertExpression("((x $operator b) is A)", "x $operator b is A")
        }
        assertError("x is A as B", "as", "parentheses")
        for (operator in listOf("==", "&&", "||", "in")) assertExpression("((x is A) $operator b)", "x is A $operator b")
        assertExpression("(a && (x is A))", "a && x is A")
    }

    @Test
    fun `2_6_4 前置演算子`() {
        assertExpression("(-(-x))", "- -x")
        assertExpression("(!(-(+x)))", "!-+x")
        assertExpression("(++x)", "++x")
        assertExpression("(!(!x))", "! !x") // 規則 5
        assertExpression("(!paren((!x)))", "!(!x)")
        assertExpression("(-(++a.b[i]))", "-++a.b[i]")
        assertExpression("((a - (-b)) + (+c))", "a - -b + +c")
    }

    @Test
    fun `2_6_4 比較はつなげない`() {
        assertEquals("((0 < a) < 2)", assertError("0 < a < 2", "<", "chained"))
        assertError("a < b == c >= d >= e", ">=", "chained")
        assertExpression("((a < b) == (c < d))", "a < b == c < d")
    }

    // ---- 後置 ----

    @Test
    fun `2_6_6 後置`() {
        assertExpression("parseHeader(text)?.host", "parseHeader(text)?.host")
        assertExpression("(m[key]++)", "m[key]++")
        assertExpression("String::length", "String::length")
        assertExpression("String::class", "String::class")
        assertExpression("::f", "::f")
        assertExpression("((f(x)?) + 1)", "f(x)? + 1")
        assertExpression("((x?) .. y)", "x? .. y")
        assertExpression("(x!!).y", "x!!.y")
        assertExpression("grid[i, j]", "grid[i, j,]")
        assertExpression("f(x)(y)[z]", "f(x)(y)[z]")
        assertExpression("a.b?.c.d()", "a.b?.c\n    .d()")
    }

    @Test
    fun `2_6_6 引数`() {
        assertExpression("show(*a, 3, sep = \"-\")", "show(*a, 3, sep = \"-\")")
        assertExpression("f(xs = *a)", "f(xs = *a,)")
        assertExpression("f()", "f()")
        assertExpression("f((a * b), (c == d))", "f(a * b,\n  c == d\n)")
    }

    @Test
    fun `2_6_6 行末をまたぐ後置`() {
        assertExpression("paren(f(x))", "(f\n    (x))")
        for (suffix in listOf("(", "[", "::", "++", "!!")) {
            assertError("f\n    ${suffix}x", suffix, "Unexpected")
        }
        assertExpression("a?.b", "a\n    ?.b")
    }

    @Test
    fun `2_7_2 型引数と比較`() {
        assertExpression("emptyList<Int>()", "emptyList<Int>()")
        assertExpression("a.b<Int, List<String>>(c)", "a.b<Int, List<String>>(c)")
        assertExpression("Box<Int>::get", "Box<Int>::get")
        assertExpression("f(a<b, c>(d))", "f(a < b, c > (d))")
        assertExpression("f(paren((a < b)), paren((c > d)))", "f((a < b), (c > d))")
        assertExpression("f((a < b), (c > d))", "f(a < b, c > d)")
        assertExpression("(a < paren((b + c)))", "a < (b + c)")
        // 型引数は名前の後だけ。前が名前でなければ比較のまま(2.6.6 の規則 4)
        assertExpression("f((1 < b), (c > paren(d)))", "f(1 < b, c > (d))")
        assertError("(make)<Int>()", "<", "only follow a name")
        assertError("f()<T>()", "<", "only follow a name")
        assertError("f()<T>::g", "<", "only follow a name")
        assertExpression("g((::f < b), (c > paren(d)))", "g(::f < b, c > (d))")
        // 試しに読んだ後で、分けた >= が元に戻る
        assertExpression("f((a < b), (c >= paren(d)))", "f(a < b, c >= (d))")
    }

    @Test
    fun `2_7_7 キャストの後の QUESTION は型に付く`() {
        assertExpression("(x as Result<A, E>?)", "x as Result<A, E>?")
        assertExpression("(paren((x as Result<A, E>))?)", "(x as Result<A, E>)?")
        assertError("x as A?.b", "?.", "Unexpected")
    }

    @Test
    fun `2_6_2 増減の対象`() {
        for (operator in listOf("++", "--")) {
            assertExpression("(x$operator)", "x$operator")
            assertExpression("(paren(x)$operator)", "(x)$operator")
            assertExpression("($operator" + "a?.b)", "$operator" + "a?.b")
            assertError("f()$operator", operator, "needs a variable")
            assertError("${operator}1", operator, "needs a variable")
            assertError("(a + b)$operator", operator, "needs a variable")
            assertError("$operator-x", operator, "needs a variable")
        }
    }

    // ---- 一次式 ----

    @Test
    fun `2_6_7 一次式`() {
        for (text in listOf("1", "2n", "1.5", "'a'", "true", "false", "null", "this", "this@Outer", "super", "super@Outer")) {
            assertExpression(text, text)
        }
        assertExpression("super<A>.f()", "super<A>.f()")
        assertExpression("super<List<A>>.f()", "super<List<A>>.f()")
        assertExpression("paren(paren(a))", "((a))")
        assertError("super<A>@B", "@", "Unexpected")
        assertError("\"a\" \"b\"", "\"", "Unexpected string literal")
        assertExpression("`in`", "`in`")
        assertExpression("(data + open)", "data + open")
    }

    @Test
    fun `2_6_10 ジャンプ`() {
        assertExpression("(x ?: (return))", "x ?: return")
        assertExpression("(return (a + b))", "return a + b")
        assertExpression("(return@f (-x))", "return@f -x")
        assertExpression("(x ?: break@outer)", "x ?: break@outer")
        assertExpression("(x ?: continue)", "x ?: continue")
        assertExpression("(return paren(x).y)", "return (x).y")
        assertExpression("f((return), b)", "f(return, b)")
        assertError("break.x", ".", "cannot be followed")
        assertError("return.x", ".", "cannot be followed")
        assertError("break @outer", "@", "Unexpected")
        assertError("return\nx", "x", "Unexpected") // 次の行は別の文
    }

    @Test
    fun `2_6_12 文字列`() {
        assertExpression("\"a\${b}c\${(d + 1)}\"", "\"a\${b}c\${d + 1}\"")
        assertExpression("\"\${this}\"", "\"\$this\"")
        assertExpression("\"\${\"\${x}\"}\"", "\"\${\"\$x\"}\"")
        assertExpression("\"a\nb\"", "\"a\\nb\"")
        assertExpression("\"a\${f(x)}\"", "\"\"\"a\${f(\n  x)}\"\"\"")
        assertExpression("\"\${x}\".length", "\"\$x\".length")
        assertError("\"\${}\"", "}", "Expected an expression")
        assertError("\"\${a b}\"", "}", "Expected an expression")
        assertError("\"\${a; b}\"", ";", "Expected '}'")
        assertError("\"\${a 1}\" + 2", "1", "Expected '}'")
        assertError("(\"\${a)}\")", ")", "Expected '}'")
    }

    // ---- 誤りの案内と回復 ----

    @Test
    fun `1_9 と 2_10 の案内`() {
        assertError("c ? a : b", "?", "if c { a } else { b }")
        assertError("f(c ? -1 : g(d, e), h)", "?", "if c { a } else { b }")
        for (test in listOf("is", "!is", "as", "as?")) {
            for (branch in listOf("a", "-a", "\"a\"")) {
                assertEquals("<!>", assertError("x $test Foo ? $branch : b", "?", "if c { a } else { b }"))
            }
            assertExpression("((x $test Foo?) == b)", "x $test Foo? == b")
        }
        for ((operator, name) in listOf("<<" to "shl", ">>" to "shr", ">>>" to "ushr", "> >" to "shr", "< <" to "shl")) {
            assertEquals("(a <!> b)", assertError("a $operator b", operator, "'$name'"))
            assertError("(a $operator 1) == 0", operator, "'$name'")
        }
        assertEquals("(x ?: <!>)", assertError("x ?: throw e", "throw", "panic"))
        assertError("f(object : Runnable { a, b }, c)", "object", "not yet supported")
        assertError("f(a.b = c)", "=", "statement")
        assertError("(a += b)", "+=", "statement")
        assertEquals("(a <!> b)", assertError("a | b", "|", "'or'"))
        assertEquals("((a <!> (-b)) == c)", assertError("a & -b == c", "&", "'and'"))
        assertEquals("paren((a <!> (b + c)))", assertError("(a |\nb + c)", "|", "'or'"))
        assertError("x?..y", "?.", "space after '?'")
        assertError("!!x", "!!", "'! !'")
        assertError("x.in", "in", "`in`")
        assertError("x is A.(B) -> C ? a : b", "?", "if c { a } else { b }")
        assertError("x as () -> A ? b : c", "?", "if c { a } else { b }")
        assertError("f(x as ?, b)", "?", "Expected a type")
        assertError("(c as ?) == d", "?", "Expected a type")
        assertError("x is A | b", "|", "'or'")
        assertError("x is A & b == c", "&", "'and'")
        assertError("x is A >> 2", ">>", "'shr'")
        assertError("x is A >>> 1", ">>>", "'ushr'")
        assertError("x.class", "class", "'T::class'")
        assertError("x as Int & f(y)", "&", "'and'")
        assertError("a < b & c < d", "&", "'and'")
        assertError("x.throw", "throw", "`throw`")
    }

    @Test
    fun `あとに式が続く QUESTION は条件演算子とは限らない`() {
        assertExpression("((f(x)?) - y)", "f(x)? - y")
        assertExpression("((f(x)?) to y)", "f(x)? to y")
        assertExpression("f((a?), b)", "f(a?, b)")
    }

    @Test
    fun `欠けた部分があっても残りを読む`() {
        assertEquals("(a + <?>)", assertError("a +", "+", "Expected an expression after '+'"))
        assertEquals("(a + (<?> * b))", assertError("a + * b", "*", "Expected an expression"))
        assertEquals("xs.<?>", assertError("xs.", ".", "Expected a name after '.'"))
        assertEquals("(f(xs.<?>) + 1)", assertError("f(xs.) + 1", ")", "Expected a name"))
        assertEquals("f(a, b)", assertError("f(a b)", "b", "Expected ',' or ')'"))
        assertEquals("f(a, 1)", assertError("f(a 1)", "1", "Expected ',' or ')'"))
        assertEquals("f(<?>, a)", assertError("f(, a)", ",", "Expected an expression"))
        assertEquals("f(a, <?>, b)", assertError("f(a, , b)", ",", "Expected an expression"))
        assertEquals("a[1, <?>, 2]", assertError("a[1,,2]", ",", "Expected an expression"))
        assertEquals("a[b]", assertError("a[b : c]", ":", "Expected ',' or ']'"))
        assertEquals("f(a, b = c)", assertError("f(a b = c)", "b", "Expected ',' or ')'"))
        assertEquals("f(a, b.c)", assertError("f(a b.c)", "b", "Expected ',' or ')'"))
        assertEquals("emptyList<<?>>()", assertError("emptyList<>()", ">", "Expected a type"))
        assertEquals("f(a)", assertError("f(a", "a", "Expected ',' or ')'"))
        assertEquals("(f(a) + b)", assertError("f(a ] ) + b", "]", "Expected ',' or ')'"))
        assertEquals("(f(a, b) + c)", assertError("f(a : (x, y) z, b) + c", ":", "Expected ',' or ')'"))
        assertEquals("(paren(a) + c)", assertError("(a, b) + c", ",", "Expected ')'"))
        assertEquals("a[<?>]", assertError("a[]", "]", "Expected an expression"))
        assertEquals("(paren(<?>) + 1)", assertError("() + 1", ")", "Expected an expression"))
        assertEquals("a[f(b)]", assertError("a[f(b]", "]", "Expected ',' or ')'"))
        assertError("", "", "Expected an expression")
    }

    @Test
    fun `閉じていない文字列とテンプレートとかっこが重なっても読める`() {
        for (text in listOf("println(\"\${f({", "\"\${(a {", "\"\${f(1 { x", "\"\${[{", "\"\${f({ \"\${(", "\"\"\"\${(a { \"b\" [")) {
            val tree = parseExpression(text)
            assertTrue(tree.diagnostics.any { "Unterminated string" in it.message }, text)
            renderExpression(tree)
        }
    }

    @Test
    fun `離れた誤りは、それぞれ報告する`() {
        val text = "f(a +, b, (c *), d)"
        val tree = parseExpression(text)
        assertEquals(listOf(5, 14), tree.diagnostics.map { it.start })
        assertEquals("f((a + <?>), b, paren((c * <?>)), d)", renderExpression(tree))
    }

    @Test
    fun `空白とコメントは節の外側に残る`() {
        val tree = parseExpression(" /* a */ x + /* b */ y // c")
        val sum = tree.root.nodes.single()
        assertEquals("x + /* b */ y", tree.textOf(sum))
        assertEquals(listOf("x", "y"), sum.nodes.map(tree::textOf))
    }

    @Test
    fun `深い入れ子でもスタックがあふれない`() {
        var failure: Throwable? = null
        val stackSize = 1L shl 20 // 多くの環境での既定の大きさ
        Thread(null, { failure = runCatching(::parseDeeplyNested).exceptionOrNull() }, "deep", stackSize).apply {
            start()
            join()
        }
        failure?.let { throw it }
    }

    private fun parseDeeplyNested() {
        val n = 20_000
        fun assertTooDeep(tree: SyntaxTree) = assertTrue(tree.diagnostics.any { "nested too deeply" in it.message })
        // 上限まで入れ子になる間に、すべての優先順位の演算子を通る
        val deep = "a || b && c == d < e in f ?: g shl h .. i + j * -("
        for (text in listOf("(".repeat(n), "(".repeat(n) + "a" + ")".repeat(n), deep.repeat(n), "f(a[".repeat(n), "\"\${".repeat(n) + "a" + "}\"".repeat(n), "return ".repeat(n), "a?..".repeat(n))) {
            assertTooDeep(parseExpression(text))
        }
        for (text in listOf("(".repeat(n), "A<".repeat(n), "() -> ".repeat(n), "A.(".repeat(n))) {
            assertTooDeep(parseType(text))
        }
        // 深くならない長い式は読める
        assertEquals(emptyList(), parseExpression("a" + " + a".repeat(n)).diagnostics)
        assertEquals(emptyList(), parseExpression("a" + ".b()".repeat(n)).diagnostics)
        assertEquals(emptyList(), parseExpression("- ".repeat(n) + "a").diagnostics)
        assertEquals(emptyList(), parseExpression("(".repeat(100) + "a" + ")".repeat(100)).diagnostics)
    }

    @Test
    fun `長い式を、長さに比例する時間で読む`() {
        val n = 40_000 // ふだんは 1 秒未満。2 乗の時間がかかると、合わせて 7 秒ほどになる
        val start = System.nanoTime()
        assertEquals(emptyList(), parseExpression("a? + ".repeat(n) + "a").diagnostics)
        assertEquals(emptyList(), parseExpression("\n".repeat(n) + "a" + " + a".repeat(n)).diagnostics)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue(seconds < 4, "$seconds 秒")
    }

    // ---- まとめて確かめる ----

    /** ブロックを含む式はまだ読めないので除く */
    private val unsupported = Regex("""[{}]|\b(if|when|fun|else)\b""")

    /** ブロックを含まない `${ 式 }` */
    private val simpleTemplate = Regex("""\$\{[^{}]*}""")

    @Test
    fun `事例集の構文の誤りを、印の付いた行で見つける`() {
        val cases = CaseReader.readAll().associateBy { it.id }
        for (id in listOf(
            "02-syntax/comparison-not-associative", "02-syntax/double-negation-without-a-space",
            "02-syntax/type-check-before-a-tighter-operator",
            "02-syntax/type-arguments-only-after-names", "01-lexical-structure/invalid-templates",
        )) {
            val garlic = cases.getValue(id).garlic
            for (line in garlic.expected.errors) {
                val code = garlic.text.lines()[line - 1].substringBefore(" //").substringAfter(" = ").trim()
                assertTrue(parseExpression(code).diagnostics.isNotEmpty(), "$id: $code")
            }
        }
    }

    @Test
    fun `事例集の println の引数を、エラーなしで読む`() {
        var count = 0
        for (case in CaseReader.readAll()) {
            for ((index, line) in case.garlic.text.lines().withIndex()) {
                val code = line.substringBefore(" //").trim()
                if (index + 1 in case.garlic.expected.errors || !code.startsWith("println(") || !code.endsWith(")")) continue
                if (unsupported in code.replace(simpleTemplate, "") || code.contains("\"\"\"") && code.split("\"\"\"").size % 2 == 0) continue
                assertEquals(emptyList(), parseExpression(code).diagnostics, "${case.id}: $code")
                count++
            }
        }
        assertTrue(count > 500, "$count")
    }

    @Test
    fun `壊れた入力でも、止まらずにソースを復元できる木を作る`() {
        val lines = CaseReader.readAll().flatMap { it.garlic.text.lines() }.distinct()
        for (line in lines) {
            parseExpression(line)
            parseType(line)
        }
        val pieces = TokenKind.entries.mapNotNull { it.text } +
            listOf("a", "b", "T", "1", "\"", "\"\${", "\"\${", "{", "{", "(", "\"\"\"", "\$x", ";", "\n", "\n", " ", " ", "l@", "&", "'c'", "/*", "out")
        val random = Random(1)
        repeat(100_000) {
            val text = List(random.nextInt(1, 20)) { pieces.random(random) }.joinToString(if (it % 2 == 0) " " else "")
            // 壊れた木でも、読み取り口は例外を出さない
            renderExpression(parseExpression(text))
            renderType(parseType(text))
        }
    }
}
