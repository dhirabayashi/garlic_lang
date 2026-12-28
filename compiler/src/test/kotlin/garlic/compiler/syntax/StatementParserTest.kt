package garlic.compiler.syntax

import garlic.compiler.cases.CaseReader
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 文と、ブロックを含む式。期待値は仕様書第 2 章から導いた。木の書き方は [SyntaxRenderer] にある。 */
class StatementParserTest {
    private fun parse(text: String) = Parser.parseStatements(SourceText("test.grlc", text)).also(::checkLossless)

    private fun render(tree: SyntaxTree) = tree.root.nodes.filter { it.kind != NodeKind.SKIPPED }
        .joinToString("; ") { SyntaxRenderer(tree).render(StatementSyntax.of(it)) }

    private fun assertParsed(expected: String, text: String) {
        val tree = parse(text)
        assertEquals(emptyList(), tree.diagnostics, text)
        assertEquals(expected, render(tree), text)
    }

    /** エラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むことを確かめ、木の書き方を返す */
    private fun assertError(text: String, at: String, message: String): String {
        val tree = parse(text)
        val error = tree.diagnostics.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${tree.diagnostics}")
        assertEquals(at, text.substring(error.start, error.end), "$text: ${error.message}")
        assertTrue(message in error.message, "$text: ${error.message}")
        return render(tree)
    }

    // ---- 文 ----

    @Test
    fun `2_1_1 文の区切り`() {
        assertParsed("a; b; c", ";;a; b;;\n\nc;")
        assertParsed("{a; b}", "{ a; b }")
        assertParsed("{}", "{ ; }")
        assertEquals("a; 1", assertError("a 1", "1", "new line or ';'"))
        assertEquals("val x = 1; val y = 2", assertError("val x = 1 val y = 2", "val", "new line or ';'"))
    }

    @Test
    fun `2_4_3 ローカル変数`() {
        assertParsed("val x = 1", "val x = 1")
        assertParsed("var x: List<Int>", "var x: List<Int>")
        assertParsed("val x: List<Int> = a", "val x: List<Int>= a")
        assertParsed("val (q, _, r: Int) = f()", "val (q, _, r: Int,) = f()")
        assertParsed("val x = 1; get()", "val x = 1\nget()") // 2.7.5
        assertError("val _ = 1", "_", "not a name")
        assertError("val = 1", "=", "Expected a variable name")
        assertError("val () = f()", ")", "Expected a variable name")
        assertError("val x =", "=", "Expected an expression")
        assertError("val (a, b): T = c", ":", "new line or ';'")
    }

    @Test
    fun `2_6_2 代入`() {
        for (operator in listOf("=", "+=", "-=", "*=", "/=", "%=", "&+=", "&-=", "&*=")) assertParsed("x $operator 1", "x $operator 1")
        assertParsed("m[key] = (a + b)", "m[key] = a + b")
        assertParsed("a?.b = c", "a?.b = c")
        assertParsed("paren(x) = 1", "(x) = 1")
        assertParsed("x = (f() else {0})", "x = f() else { 0 }")
        assertParsed("{x = 1}", "{ x = 1 }")
        assertError("x = y = 2", "=", "statement")
        for (target in listOf("f()", "a + b", "x++", "this", "1", "-x", "x!!")) assertError("$target = 1", "=", "The left side")
        assertError("if x = f() { }", "=", "statement")
        assertError("a &= b", "&", "'and'")
    }

    @Test
    fun `2_6_3 ループ`() {
        assertParsed("for i in (0 ..< n) {}", "for i in 0 ..< n { }")
        assertParsed("for (i, a) in xs.withIndex() {f(i)}", "for (i, a) in xs.withIndex() { f(i) }")
        assertParsed("for _ in xs {}", "for _ in xs { }")
        assertParsed("for x: Int in xs {}", "for x: Int in xs { }")
        assertParsed("outer@for i in a {if b {continue@outer}}", "outer@ for i in a { if b { continue@outer } }")
        assertParsed("while (l < r) {l += 1}", "while l < r { l += 1 }")
        assertParsed("do {x = next(x)} while (x != 0); f()", "do {\n  x = next(x)\n} while x != 0\nf()")
        assertParsed("while paren((l < r)) {}", "while (l < r) { }")
    }

    @Test
    fun `2_6_3 ループの誤り`() {
        assertEquals("for x in xs {f(x)}", assertError("for (x in xs) { f(x) }", "(", "Remove the parentheses"))
        assertError("for ((a, b) in xs) { }", "(", "Remove the parentheses")
        assertError("for (x: Int in f(y)) { }", "(", "Remove the parentheses")
        assertEquals("for x in xs {println(x)}", assertError("for x in xs println(x)", "println", "must be a block"))
        assertEquals("for <?> in <?> {f(i)}", assertError("for (var i = 0; i < n; i++) { f(i) }", "(", "for i in 0 ..< n"))
        assertEquals("while paren(c) {f()}", assertError("while (c) f()", "f", "must be a block"))
        assertError("do {\n}\nwhile i < 3", "while", "same line")
        assertError("do { } f()", "f", "Expected 'while'")
        for (header in listOf("(x : xs)", "(int i : xs)", "(const x of xs)", "(a, b)")) {
            assertEquals("for <?> in <?> {f()}", assertError("for $header { f() }", "(", "for x in xs"))
        }
        for (text in listOf("for (x in xs", "for (x in", "for (val x in xs")) { // 書きかけ
            assertTrue("Remove the parentheses" in parse(text).diagnostics.first().message, text)
        }
        assertError("if (c)\n val x = 1", ")", "must be a block")
        assertError("while (c)\n f()", ")", "must be a block")
        assertError("for x of { }", "of", "Expected 'in'")
        assertEquals("while a {b}", assertError("while a { x } { b }", "{", "in parentheses"))
        assertEquals("for x in xs {b}", assertError("for val x in xs { b }", "val", "Remove 'val'"))
        assertError("while a\n{ b }", "{", "same line")
        assertError("l@ x", "l@", "loop or a lambda")
    }

    // ---- else 句 ----

    @Test
    fun `2_6_5 else 句`() {
        assertParsed("val x = ((a ?: b) else {0})", "val x = a ?: b else { 0 }")
        assertParsed("(f() else {(return it)})", "f() else { return it }")
        assertParsed("(x ?: (return (a else {1})))", "x ?: return a else { 1 }")
        assertParsed("f((a else {1}), (b else {2}))", "f(a else { 1 }, b else { 2 })")
        assertParsed("(paren(if c {a} else {b}) else {0})", "(if c { a } else { b }) else { 0 }")
        assertError("a else { 0 } else { 1 }", "else", "only one 'else'")
        assertError("val x = f()\nelse { 0 }", "else", "end of the expression")
        assertError("a else 0", "0", "followed by a block")
        assertError("val b = if c { a } else { b } else { 0 }", "else", "parentheses")
        assertError("x + if c { a } else { b } else { 0 }", "else", "parentheses")
        assertError("when x { else -> 1 } else { 0 }", "else", "parentheses")
        assertEquals("if (f() else {a}) {b}", assertError("if f() else { a } { b }", "else", "parentheses"))
    }

    // ---- if と when ----

    @Test
    fun `2_6_8 if`() {
        assertParsed("if (x > 0) {a}", "if x > 0 { a }")
        assertParsed("if val v = users.get(id); (v != null) {a} else if (n == 0) {b} else {c}",
            "if val v = users.get(id); v != null { a } else if n == 0 { b } else { c }")
        assertParsed("if val v = f(); (v != null) {}", "if val v = f()\nv != null { }")
        assertParsed("if val (a, b) = f(); (a < b) {}", "if val (a, b) = f(); a < b { }")
        assertParsed("val s = if (x >= 0) {1} else {(-1)}", "val s = if x >= 0 { 1 } else { -1 }")
        assertParsed("if paren(c) {f()}", "if (c) { f() }")
        assertParsed("if (paren(a) and paren(b)) {}", "if (a) and (b) { }")
        assertParsed("if (a to (paren(b) + if val x = c; d {1} else {2})) {e}",
            "if a to (b) + if val x = c; d { 1 } else { 2 } { e }")
        assertParsed("if xs.any({if val x = (a to paren(b)); c {d}}) {e}", "if xs.any({ if val x = a to (b); c { d } }) { e }")
        assertParsed("while if val x = (a to paren(b)); c {d} {e}", "while if val x = a to (b); c { d } { e }")
        assertParsed("(if c {1} else {2} + 3)", "if c { 1 } else { 2 } + 3")
        assertParsed("paren(if c {a} else {b}).size", "(if c { a } else { b }).size")
    }

    @Test
    fun `2_6_8 if の誤り`() {
        for (body in listOf("f()", "println(\"a\")", "return", "y = 1", "a.b()", "a[0] = 1", "x")) {
            val tree = parse("if (c) $body")
            assertEquals(listOf(7), tree.diagnostics.map { it.start }, body)
            assertTrue("must be a block" in tree.diagnostics.single().message, body)
        }
        assertEquals("if paren(c) {f(x)} else {g(x)}", render(parse("if (c) f(x) else g(x)")))
        assertError("if c { } else f()", "f", "'else' must be followed by a block or 'if'")
        assertError("if (c) -1 else { 1 }", "else", "must be a block")
        assertError("if (c)\n f()", ")", "must be a block")
        assertEquals("if (x > 0) {b}", assertError("if x = f(); x > 0 { b }", "=", "statement"))
        assertError("if f(); c { }", "f()", "'val' or 'var'")
        assertError("if c\n{ a }", "{", "same line")
        assertError("if c { a }\nelse { b }", "else", "same line")
        assertError("if c { a }\nelse if d { b } else { e }", "else", "same line")
        assertError("if c { a }.b", ".", "enclose the 'if'")
        assertError("if c { a } { b }", "{", "only one block")
        assertEquals("if val x = 1; (x > 0) {a}", assertError("if (val x = 1; x > 0) { a }", "(", "Remove the parentheses"))
        for (jump in listOf("return 1", "x ?: return 1", "a.b", "y = 1")) {
            val tree = parse("if (c) $jump else return 2")
            assertEquals(2, tree.diagnostics.size, jump)
            assertTrue("'else' must be followed by a block or 'if'" in tree.diagnostics[1].message)
            assertTrue(render(tree).endsWith("else {(return 2)}"), jump)
        }
        assertError("if (c) f(a else { 1 })", "f", "must be a block") // かっこの中の else 句は読める
        assertError("if c { a } 1", "1", "new line or ';'")
        assertError("if { a }", "{", "Expected an expression")
        assertError("if c", "c", "Expected '{'")
        assertError("if val v = f() { a }", "{", "';' and a condition")
    }

    @Test
    fun `2_6_9 when`() {
        assertParsed("when x {0 -> a; 1, 2 -> b; in (3 ..< 10) -> c; !in ys -> d; is A -> e; !is B -> f; else -> {g}}",
            "when x {\n0 -> a\n1, 2, -> b\nin 3 ..< 10 -> c\n!in ys -> d\nis A -> e\n!is B -> f\nelse -> {\n g }\n}")
        assertParsed("when val r = f(x) {is Ok if (r.value > 0) -> a; is Err -> b}", "when val r = f(x) { is Ok if r.value > 0 -> a; is Err -> b }")
        assertParsed("when val r: Int = x {else -> 1}", "when val r: Int = x { else -> 1 }")
        assertParsed("when {(x < 0) -> (-1); else -> 1}", "when { x < 0 -> -1; else -> 1 }")
        assertParsed("when x {0 -> f(); else -> g()}", "when x {\n0 -> f()\nelse -> g()\n}")
        assertParsed("when x {0 -> (f() else {1}); else -> y = 2}", "when x {\n0 -> f() else { 1 }\nelse -> y = 2\n}")
        assertParsed("when x {(a || b) -> c}", "when x {\na ||\n b -> c }")
        assertParsed("when {}", "when { }")
        assertParsed("when paren(xs.any {a}) {b -> c}", "when (xs.any { a }) { b -> c }")
    }

    @Test
    fun `2_6_9 when の誤り`() {
        assertError("when { n > 0 if n < 5 -> a }", "if", "with a subject")
        assertError("when x { 1, 2 if c -> a }", "if", "single condition")
        assertError("when x { else if c -> a }", "if", "cannot have a guard")
        assertError("when x { else -> 0\n1 -> 1 }", "1", "last entry")
        assertError("when x { else -> 0\nelse -> 1 }", "else", "last entry")
        assertError("when x { 1\n-> 1 }", "->", "same line")
        assertError("when x { 1 f() }", "f", "Expected '->'")
        assertError("when x { 1 -> }", "}", "Expected an expression or a block")
        assertError("when x { 0 -> f() else -> g() }", "else", "new line or ';'")
        assertEquals("when xs.f {b -> c; else -> d}", assertError("when xs.f { a } { b -> c\nelse -> d }", "{", "in parentheses"))
        assertEquals("when x {1 -> a; else -> b}", assertError("when x { 1 => a; else -> b }", "=>", "'->'"))
        assertEquals("f {it -> a}", assertError("f { it => a }", "=>", "'->'"))
        assertError("when var r = x { }", "var", "'val'")
        assertError("when val r x { }", "x", "Expected '='")
        assertError("when x\n{ 1 -> 1 }", "{", "same line")
        assertError("when x { 1 -> 1 }.y", ".", "enclose the 'when'")
    }

    // ---- ラムダと無名関数 ----

    @Test
    fun `2_6_11 ラムダ`() {
        assertParsed("{a, b -> (a + b)}", "{ a, b -> a + b }")
        assertParsed("{(k, v) -> k}", "{ (k, v) -> k }")
        assertParsed("{_, v -> v}", "{ _, v, -> v }")
        assertParsed("{ -> 42}", "{ -> 42 }")
        assertParsed("{a: Int, (b, c): P -> a; b}", "{ a: Int, (b, c): P ->\n a\n b }")
        assertParsed("{a, b -> a}", "{ a,\n b -> a }")
        assertParsed("{(paren((a + b)) * c)}", "{ (a + b) * c }")
        assertParsed("{when a {b -> c}}", "{ when a { b -> c } }")
        assertParsed("val f = l@{(return@l 1)}", "val f = l@{ return@l 1 }")
        assertError("{ x\n-> x }", "->", "same line")
        assertError("{ a: Int }", "}", "Expected '->'")
    }

    @Test
    fun `2_6_6 末尾ラムダ`() {
        assertParsed("xs.map {(it * 2)}.filter {(it > 0)}", "xs.map { it * 2 }.filter { it > 0 }")
        assertParsed("Array<Int>(n) {it}", "Array<Int>(n) { it }")
        assertParsed("(catching<IOException> {f(p)}?)", "catching<IOException> { f(p) }?")
        assertParsed("xs.forEach lit@{if (it == 0) {(return@lit)}}", "xs.forEach lit@{ if it == 0 { return@lit } }")
        assertParsed("f<A> l@{a}", "f<A> l@{ a }")
        assertParsed("(a foo {b})", "a foo { b }")
        assertParsed("f; {a}", "f\n{ a }")
        assertError("f { a } { b }", "{", "only one trailing lambda")
        assertError("f() { a } { b }", "{", "only one trailing lambda")
    }

    @Test
    fun `2_6_11 無名関数`() {
        assertParsed("val f = fun (x: Int): Int {(return x)}", "val f = fun(x: Int): Int { return x }")
        assertParsed("val f = fun () = 1", "val f = fun() = 1")
        assertParsed("val f = fun A.B<C>.(x: Int, y: Int = 1) = x", "val f = fun A.B<C>.(x: Int, y: Int = 1,) = x")
        assertParsed("val f = fun String?.() {}", "val f = fun String?.() { }")
        assertParsed("val f = fun paren(A).() {}", "val f = fun (A).() { }")
        assertParsed("val f = fun (vararg xs: Int, vararg: Int) {}", "val f = fun(vararg xs: Int, vararg: Int) { }")
        assertParsed("f(fun String.(n: Int): Int {})", "f(\nfun String.(n: Int): Int { })")
        assertError("val f = fun g() { }", "g", "cannot have a name")
        assertEquals("val f = fun () {}", assertError("val f = fun A.g() { }", "A.g", "cannot have a name"))
        for (receiver in listOf("()", "(A, B)", "(x: A)", "(T,)", "(A, B)?")) {
            val at = receiver.removeSuffix("?")
            val rendered = receiver.replace(at, "<!>")
            assertEquals("val f = fun $rendered.() {}", assertError("val f = fun $receiver.() { }", at, "single receiver type"))
        }
        assertError("val f = fun<T>(x: T) = x", "<", "type parameters")
        assertError("val f = fun(x) { }", ")", "':' and a type")
        assertError("val f = fun()", ")", "Expected '{'")
    }

    @Test
    fun `2_7_9 矢印の前の型`() {
        assertParsed("{f: ((Int) -> Int) -> f(1)}", "{ f: (Int) -> Int -> f(1) }")
        assertParsed("{f: paren(((A) -> B))? -> f}", "{ f: ((A) -> B)? -> f }")
        assertError("{ f: ((A) -> B) -> f }", "((A) -> B) -> f", "remove the parentheses")
        assertParsed("{f: ((A) -> B), g -> f}", "{ f: (A) -> B, g -> f }")
        assertParsed("when x {is ((A) -> B) -> 1; else -> 2}", "when x { is (A) -> B -> 1; else -> 2 }")
        for (body in listOf("1", "f(x)", "f", "{ a }", "a.b + 1", "if c { 1 } else { 2 }")) {
            val tree = parse("when x {\nis (A) -> $body\nelse -> 0 }")
            assertEquals(listOf(12), tree.diagnostics.map { it.start }, body)
            assertTrue("remove the parentheses" in tree.diagnostics.single().message)
        }
        assertError("{ a, x: (A) -> b }", "(A) -> b", "remove the parentheses")
        assertError("{ (a, b): (A) -> c }", "(A) -> c", "remove the parentheses")
        assertError("{ a, b: Int }", "}", "Expected '->'")
        assertError("{ f: (A) -> B\n-> f }", "->", "same line")
        assertError("when x { is (A, B) -> 1 }", "(A, B) ->", "no '->' is left")
        assertError("when x { is () -> 1 }", "() ->", "no '->' is left")
        assertError("when { x is (A) -> 1 }", "(A) ->", "remove the parentheses")
        assertError("when { c && x as (A) -> f(y) }", "(A) -> f", "remove the parentheses")
        assertParsed("when {((x is ((A) -> B)) && c) -> 1}", "when { x is (A) -> B && c -> 1 }")
        assertParsed("when {(x is A) -> 1; f((x is ((A) -> B))) -> 2}", "when { x is A -> 1; f(x is (A) -> B) -> 2 }")
        for (body in listOf("b", "1", "f(x)")) {
            val tree = parse("{ x: (A) -> $body }")
            assertEquals(listOf(5), tree.diagnostics.map { it.start }, body)
        }
    }

    // ---- 条件式の制限 ----

    @Test
    fun `2_7_1 条件式の制限は最上位だけ`() {
        assertParsed("if paren(xs.any {a}) {b}", "if (xs.any { a }) { b }")
        assertParsed("if xs.any({a}) {b}", "if xs.any({ a }) { b }")
        assertParsed("while a[f {b}] {c}", "while a[f { b }] { c }")
        assertParsed("if \"\${f {a}}\" {b}", "if \"\${f { a }}\" { b }")
        assertParsed("if fun (): B {(return f {a})}() {b}", "if fun(): B { return f { a } }() { b }")
        assertParsed("if if a {f {x}} else {b} {c}", "if if a { f { x } } else { b } { c }")
        assertParsed("if when a {b -> f {x}} {c}", "if when a { b -> f { x } } { c }")
        assertParsed("if ((a?) == b) {c}", "if a? == b { c }")
        assertParsed("if (f()?) {a} else if val v: Int = b; v {c}", "if f()? { a } else if val v: Int = b; v { c }")
        assertParsed("if (x is A) {a}", "if x is A { a }")
        assertParsed("if (x as A?) {a}", "if x as A? { a }")
        assertParsed("if f<A>(b) {c}", "if f<A>(b) { c }")
        assertParsed("f {if a {b}; g {c}}", "f { if a { b }\n g { c } }") // 本体の後では制限が解ける
        assertError("if xs.any { a } { b }", "{", "must be in parentheses")
        assertError("for x in xs.filter { a } { }", "{", "must be in parentheses")
        assertError("do { } while xs.any { a }", "{", "new line or ';'")
    }

    @Test
    fun `1_5_3 行末の GREATER と STAR`() {
        assertEquals("val x = (a > b); c", assertError("val x = a >\n b\nc", ">\n b", "in parentheses"))
        assertEquals("(a * b)", assertError("a *\n b", "*\n b", "in parentheses"))
        assertParsed("(a + b)", "a +\n b")
        assertParsed("paren((a > b))", "(a >\n b)")
    }

    // ---- 回復 ----

    @Test
    fun `誤りのある文の後も、残りの文を読む`() {
        assertEquals("val x = (1 + <?>); f()", assertError("val x = 1 +;\nf()", ";", "Expected an expression"))
        assertEquals("a; b", assertError("a\n)\nb", ")", "Expected a statement"))
        assertEquals("{f(xs.<?>); g()}", assertError("{ f(xs.); g() }", ")", "Expected a name"))
        assertEquals("f(a); val x = 1", assertError("f(a\nval x = 1", "a", "Expected ',' or ')'"))
        assertEquals("if a {b}", assertError("if a { b", "b", "Expected '}'"))
        assertError("f() }", "}", "Unexpected")
        assertEquals("val x = <!>; f()", render(parse("val x = try { a } catch (e: E) { b } finally { c }\nf()")))
        assertEquals(3, parse("try { a } catch (e: E) { b } finally { c }").diagnostics.size) // すべて字句解析の報告
        assertEquals("<!>", assertError("c ? { a } : b", "?", "if c"))
        assertParsed("((a?) to if val v: Int = f(); (v > 0) {1} else {2})", "a? to if val v: Int = f(); v > 0 { 1 } else { 2 }")
    }

    @Test
    fun `深い入れ子でもスタックがあふれず、長い並びも読める`() {
        var failure: Throwable? = null
        Thread(null, { failure = runCatching(::parseDeeplyNested).exceptionOrNull() }, "deep", 1L shl 20).apply {
            start()
            join()
        }
        failure?.let { throw it }
    }

    private fun parseDeeplyNested() {
        val n = 5_000
        for (text in listOf(
            "{ ", "{ a -> ", "if a { ", "if (a) ", "while (a) ", "for x in y { ", "do ", "do { ", "when a { b -> ", "when a { b -> { ", "f { ",
            "f({ ", "a else { ", "fun() { ", "val f = fun() = ", "if if ", "if val x = if ", "x = f { a || b && c == d ?: ", "try { ", "l@{ ", "val x = when ",
            "{ x: (", "a else ", "if a { } else ",
        )) {
            assertTrue(parse(text.repeat(n)).diagnostics.isNotEmpty())
        }
        assertEquals(emptyList(), parse("if a { b }" + " else if a { b }".repeat(n)).diagnostics)
        assertEquals(emptyList(), parse("f { x }\n".repeat(n)).diagnostics)
        assertEquals(emptyList(), parse("{ ".repeat(50) + "a" + " }".repeat(50)).diagnostics)
    }

    @Test
    fun `長い入力を、長さに比例する時間で読む`() {
        val n = 20_000 // ふだんは合わせて 1 秒未満。2 乗の時間がかかると、合わせて 15 秒ほどになる
        val start = System.nanoTime()
        for (line in listOf("for (a in b { c }\n", "while a { b( }\n", "if a { ( }\n", "for (\n")) parse(line.repeat(n))
        val nested = "if a " + "f (if b g (c) { d } else { e }) ".repeat(n) + "{ e }"
        assertEquals(emptyList(), parse(nested).diagnostics)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue(seconds < 6, "$seconds 秒")
    }

    // ---- まとめて確かめる ----

    private class Body(val id: String, val text: String, val errors: Set<Int>)

    /** `fun f(): Int = when x {` の `when x {` */
    private val expressionBody = Regex("""\)(: [^=]*)? = (.*\{)$""")

    /** 事例集の、行頭の `fun ... {` から行頭の `}` までの本体。`= 式` の本体は、式を文として読む */
    private fun bodies(): List<Body> = CaseReader.readAll().flatMap { case ->
        val lines = case.garlic.text.lines()
        lines.indices.mapNotNull { start ->
            val header = lines[start].substringBefore(" //").trimEnd()
            if (!header.startsWith("fun ") || !header.endsWith("{")) return@mapNotNull null
            val end = (start + 1..lines.lastIndex).firstOrNull { lines[it].startsWith("}") } ?: return@mapNotNull null
            val expression = expressionBody.find(header)?.groupValues?.last()
            val text = if (expression == null) lines.subList(start + 1, end) else listOf(expression) + lines.subList(start + 1, end + 1)
            val before = if (expression == null) start + 1 else start // 本体より前の行数
            Body(case.id, text.joinToString("\n"), case.garlic.expected.errors.map { it - before }.filter { it in 1..text.size }.toSet())
        }
    }

    private fun linesOf(tree: SyntaxTree, error: Diagnostic) =
        tree.source.lineAt(error.start)..tree.source.lineAt(maxOf(error.start, error.end - 1))

    /** ローカルの宣言とアノテーションはまだ読めない */
    private val unsupported = Regex("""(?m)^\s*(@|((data|enum|sealed|open|inline|private|abstract|infix|operator) )*(fun|class|interface)\b)""")

    @Test
    fun `事例集の正しい関数の本体を、エラーなしで読む`() {
        val (skipped, bodies) = bodies().filter { it.errors.isEmpty() }.partition { unsupported in it.text }
        for (body in bodies) {
            val tree = parse(body.text)
            assertEquals(emptyList(), tree.diagnostics.map { "${linesOf(tree, it)}: ${it.message}" }, "${body.id}\n${body.text}")
        }
        assertTrue(bodies.size > 500 && skipped.size < bodies.size / 10, "${bodies.size} ${skipped.size}")
    }

    @Test
    fun `事例集の誤りのある本体では、印のない行にエラーを出さない`() {
        for (body in bodies().filter { it.errors.isNotEmpty() && unsupported !in it.text }) {
            val tree = parse(body.text)
            for (error in tree.diagnostics) {
                val lines = linesOf(tree, error)
                // 1 行目の開始位置でも報告する。LexerCasesTest と同じ
                if (body.id.endsWith("/line-terminator-in-an-escaped-string") && lines == 1..1) continue
                assertTrue(lines.any { it in body.errors }, "${body.id}: $lines: ${error.message}\n${body.text}")
            }
        }
    }

    @Test
    fun `第 2 章の事例などの構文の誤りを、すべて印の付いた行で見つける`() {
        // 構文は正しく、意味の規則で誤りになる事例
        val semantic = setOf(
            "no-block-statement", "prefix-minus-and-a-member-call", "postfix-on-next-line", "comparisons-parsed-as-type-arguments",
        ).map { "02-syntax/$it" }
        val others = setOf("else-on-next-line", "operator-at-line-end", "whitespace-before-a-label-reference").map { "01-lexical-structure/$it" }
        val bodies = bodies().filter { (it.id.startsWith("02-syntax/") || it.id in others) && it.errors.isNotEmpty() && unsupported !in it.text }
        assertEquals(emptySet(), (semantic + others).toSet() - bodies.map { it.id }.toSet())
        for (body in bodies) {
            val tree = parse(body.text)
            if (body.id in semantic) {
                assertEquals(emptyList(), tree.diagnostics, body.id)
            } else {
                val lines = tree.diagnostics.flatMap { linesOf(tree, it) }.toSet()
                assertEquals(body.errors, lines intersect body.errors, "${body.id}\n${body.text}")
            }
        }
    }

    @Test
    fun `壊れた入力でも、止まらずにソースを復元できる木を作る`() {
        for (body in bodies()) {
            render(parse(body.text))
            for (cut in 1..4) render(parse(body.text.substring(0, body.text.length * cut / 5)))
        }
        val pieces = TokenKind.entries.mapNotNull { it.text } +
            listOf("a", "b", "x", "1", "{", "}", "{", "}", "(", ")", "if", "else", "when", "->", "val", "=", "fun", "for", "in", "\"", "\"\${", "\n", "\n", ";", "l@", "|")
        val random = Random(2)
        repeat(100_000) {
            val text = List(random.nextInt(1, 25)) { pieces.random(random) }.joinToString(" ")
            try {
                render(parse(text))
            } catch (e: Exception) {
                throw AssertionError(text, e)
            }
        }
    }
}
