package garlic.compiler.syntax

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ファイル全体と宣言。期待値は仕様書第 2 章から導いた。木の書き方は [SyntaxRenderer] にある。 */
class DeclarationParserTest {
    private fun parse(text: String) = Parser.parseFile(SourceText("test.grlc", text)).also(::checkLossless)

    private fun render(tree: SyntaxTree) = SyntaxRenderer(tree).render(SourceFile(tree.root))

    private fun assertParsed(expected: String, text: String) {
        val tree = parse(text)
        assertEquals(emptyList(), tree.diagnostics, text)
        assertEquals(expected, render(tree), text)
    }

    /** 書いたとおりに読めること */
    private fun assertSame(text: String) = assertParsed(text, text)

    /** エラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むことを確かめ、木の書き方を返す */
    private fun assertError(text: String, at: String, message: String): String {
        val tree = parse(text)
        val error = tree.diagnostics.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${tree.diagnostics}")
        assertEquals(at, text.substring(error.start, error.end), "$text: ${error.message}")
        assertTrue(message in error.message, "$text: ${error.message}")
        return render(tree)
    }

    // ---- ファイル全体(2.2) ----

    @Test
    fun `2_2 ファイルの構成`() {
        assertParsed("", "")
        assertParsed("", ";;\n")
        assertParsed(
            "@file:Suppress(\"unused\"); @file:a.B; package garlic.example; import java.util.*; import a.b.C as D; import x; fun main() {}",
            "@file:Suppress(\"unused\")\n@file:a.B\n\npackage garlic.example\n\nimport java.util.*\nimport a.b.C as D; import x\n\nfun main() { }\n",
        )
        assertParsed("@file:A; package p", "@file:A package p")
        assertParsed("class A; class B", "class A; ; class B;")
    }

    @Test
    fun `2_2 ファイルの構成の誤り`() {
        assertEquals("package a; class A", assertError("class A\npackage a", "package", "must come first"))
        assertError("package a\npackage b", "package", "only one")
        assertError("fun main() { }\nimport java.util.*", "import", "before the declarations")
        assertError("package a\n@file:A\nclass B", "file", "before the package header")
        assertError("@ file:A\nclass B", "file", "no whitespace")
        assertError("println(1)\nclass A", "println", "Expected a declaration")
        assertError("x = f { a; b }\nclass A", "x", "Expected a declaration")
        assertError("for x in xs { }", "for", "Expected a declaration")
        assertEquals("class A; class B", assertError("class A }\nclass B", "}", "Unexpected '}'"))
        assertEquals("import a.<?>; import b", assertError("import a.\nimport b", ".", "Expected a name"))
        assertError("import a.* as b", "as", "'*'")
        assertError("class A class B", "class", "new line or ';'")
        assertError("import a import b", "import", "new line or ';'")
    }

    // ---- 修飾子とアノテーション(2.3、2.7.6) ----

    @Test
    fun `2_3 修飾子とアノテーション`() {
        assertParsed("@A @b.C(1, x = 2) private inline fun f() {}", "@A\n@b.C(1, x = 2) private inline fun f() { }")
        assertParsed("@A @B private fun f()", "@A;;\nprivate @B\nfun f()")
        assertParsed("private open class C", "private open class C")
        assertError("@ A fun f() { }", "A", "no whitespace")
        assertError("private\nfun f() { }", "private\nfun", "same line")
        assertError("class C {\n  @A private\n  val x = 1\n}", "private\n  val", "same line")
        assertError("@get:A val x = 1", "get", "not yet supported")
        assertError("@A", "@", "Expected 'fun'")
        assertEquals("class B", assertError("@A\nfor q in b { c() }\nclass B", "@", "Expected 'fun'"))
        assertError("private foo\nclass A", "private", "Expected 'fun'")
        assertError("val x = @A f()", "@", "Annotations on expressions")
    }

    // ---- 関数(2.4.1、2.4.2) ----

    @Test
    fun `2_4_1 関数`() {
        assertParsed("fun add(a: Int, b: Int = 1): Int = (a + b)", "fun add(a: Int, b: Int = 1,): Int = a + b")
        assertParsed("fun <T: Comparable<T>> List<T>.isSorted(): Boolean {}", "fun <T : Comparable<T>> List<T>.isSorted(): Boolean { }")
        assertSame("fun a.b.C.f()")
        assertSame("fun String?.f()")
        assertSame("fun a.B<T>?.f()")
        assertParsed("fun paren((() -> Unit)).f()", "fun (() -> Unit).f()")
        assertParsed("fun paren((() -> Unit))?.f()", "fun (() -> Unit)?.f()")
        assertSame("fun f(vararg xs: Int, vararg: Int, @A data: Int)")
        assertParsed("fun f(): List<Int> = 1", "fun f(): List<Int>= 1")
        assertParsed("@A ".repeat(100) + "fun f()", "@A\n".repeat(100) + "fun f()")
        assertParsed("fun f() = 1", "fun f() =\n  1")
        assertParsed("fun f(): paren(Int)? {}", "fun f(): (Int)? { }")
    }

    @Test
    fun `2_4_2 型引数と制約`() {
        assertSame("fun <T, U: Any> f(a: T): U where T: A<U>, U: B {}")
        assertSame("inline fun <@A reified T> f()")
        assertParsed("class C<in A, out B, out, reified>", "class C<in A, out B, out, reified,>")
        assertParsed("class C<@A T>", "class C<@A\nT>")
        assertSame("class C<T>(val x: T) : B<T>(x) where T: D {}")
    }

    @Test
    fun `2_4_1 関数の誤り`() {
        assertEquals("fun f(x: <?>) = x", assertError("fun f(x) = x", ")", "':' and a type"))
        assertError("fun f(x Int, y: Int)", "Int", "':' and a type")
        assertError("fun (x: Int) { }", "(", "a function name")
        assertError("fun f { }", "{", "'('")
        assertEquals("fun f(x: T)", assertError("fun f<T>(x: T)", "<", "before the name: fun <T> f"))
        assertEquals("fun f() {}", assertError("fun f()\n{\n}", "{", "same line"))
        assertEquals("fun f() = 1", assertError("fun f()\n  = 1", "=", "same line"))
        assertEquals("fun f(): Int = 1", assertError("fun f()\n  : Int = 1", ":", "same line"))
        assertEquals("fun <T> f() where T: A = 1", assertError("fun <T> f()\n  where T : A = 1", "where", "same line"))
        assertEquals("fun f(x: Int)", assertError("fun f(val x: Int)", "val", "primary constructor"))
        assertEquals("fun f(x: Int)", assertError("fun f(private x: Int)", "private", "not permitted"))
        assertError("fun <> f()", ">", "a type parameter")
    }

    // ---- プロパティ(2.4.3、2.7.5) ----

    @Test
    fun `2_4_3 プロパティ`() {
        assertSame("const val MOD = 998_244_353")
        assertParsed("val Int.isEven: Boolean get = ((this % 2) == 0)", "val Int.isEven: Boolean\n    get() = this % 2 == 0")
        assertParsed("val x: Int get = 1", "val x: Int get() = 1")
        assertParsed("var x = 0 private set; val y = 1", "var x = 0\n  private set\nval y = 1")
        assertParsed("var x: Int get = 1 set(v) {f(v)}", "var x: Int\n  get() = 1\n  set(v) { f(v) }")
        assertParsed("var x: Int get: Int {} @A private set(_: Int) {}", "var x: Int; ; @A\nprivate set(_: Int) { }\n get(): Int { }")
        assertSame("val <T> List<T>.last: T where T: A")
        assertParsed("val x get; val get = 1", "val x\nget\nval get = 1")
        assertParsed("val x = 1; @A fun f()", "val x = 1\n@A\nfun f()")
    }

    @Test
    fun `2_4_3 プロパティの誤り`() {
        assertError("val (a, b) = f()", "(", "destructuring")
        assertEquals("val x", assertError("val x by lazy { 1 }", "by", "not yet supported"))
        assertError("val x get() = 1\nget() = 2", "get", "only one 'get'")
        assertError("val x get()", ")", "a body")
        assertEquals("val x = 1 get = 2", assertError("val x = 1 get() = 2", "get", "a line after the initializer"))
        assertError("var x = 0 @A private set", "@", "a line after the initializer")
        assertError("val x get = 1", "=", "'()'")
        assertError("val x: Int\n= 1", "=", "same line")
        assertError("val = 1", "=", "a property name")
        assertEquals("val x", assertError("val x<T>", "<", "before the name"))
    }

    // ---- クラス(2.4.4) ----

    @Test
    fun `2_4_4 クラス`() {
        assertSame("data class Point(val x: Int, private var y: Int = 0, @A override vararg val z: Int, data: Int)")
        assertParsed("class C(@A vararg private val x: Int)", "class C(vararg @A private val x: Int)")
        assertParsed("class C private constructor(x: Int)", "class C private constructor(x: Int)")
        assertParsed("class C @A constructor()", "class C @A constructor()")
        assertParsed("class C() : A<Int>(1), b.B {}", "class C constructor() : A<Int>(1), b.B { }")
        assertParsed(
            "class C {val x = 1; constructor(a: Int) : this(a, 1) {f()}; constructor() : super(); init {g()}; class D; interface E {fun f()}; private constructor(b: B)}",
            "class C {\n val x = 1\n constructor(a: Int) : this(a, 1) { f() }\n constructor() : super()\n init { g() }\n class D\n interface E { fun f() }\n private constructor(b: B)\n}",
        )
    }

    @Test
    fun `2_4_4 列挙型`() {
        assertSame("enum class E {}")
        assertParsed("enum class E {X; data; fun f()}", "enum class E {\n X,\n data\n fun f()\n}")
        assertParsed("enum class E {A; B}", "enum class E { A, B }")
        assertParsed("enum class E {A; B; fun f()}", "enum class E {\n A,\n B\n fun f()\n}")
        assertParsed("enum class E {A(1); @X B {fun f()}; private val x = 1}", "enum class E { A(1), @X\nB { fun f() },; private val x = 1 }")
        assertParsed("enum class E {fun f()}", "enum class E { ; fun f() }")
        assertParsed("enum class E {get; data; open; init; constructor()}", "enum class E { get, data, open, init\nconstructor() }")
        assertParsed("private enum class E {A; init {}}", "private enum class E { A\n init { } }")
    }

    @Test
    fun `2_4_4 クラスの誤り`() {
        assertEquals("class A : B() {}", assertError("class A\n  : B() { }", ":", "same line"))
        assertEquals("class A {}", assertError("class A\n{ }", "{", "same line"))
        assertEquals("enum class E {A; B; C}", assertError("enum class E {\n A\n B, C\n}", "B", "separated by ','"))
        assertEquals("enum class E {A; B}", assertError("enum class E { A B }", "B", "separated by ','"))
        assertEquals("enum class E {A; fun f()}", assertError("enum class E { A, fun f() }", "fun", "';' is needed"))
        assertEquals("class A {fun f()}", assertError("class A {\n x = 1\n fun f()\n}", "x", "Expected a class member"))
        assertError("class A { private x: Int }", "private", "Expected 'fun'")
        assertEquals("class A : B {}", assertError("class A : B by b { }", "by", "not yet supported"))
        assertError("class A : B? { }", "?", "nullable")
        assertEquals("class A : <?> {}", assertError("class A : { }", "{", "a class or an interface"))
        assertError("class { }", "{", "a class name")
        assertError("class A { constructor() : f() { } }", "f", "'this(...)'")
        assertError("class A { private init { } }", "private", "not permitted")
        assertError("fun f(vararg vararg x: Int)", "vararg", "only once")
        assertError("class A {", "{", "'}'")
        assertError("class A(vararg vararg x: Int)", "vararg", "only once")
        assertEquals("class A {constructor() : this(1)}", assertError("class A { constructor()\n : this(1) }", ":", "same line"))
        assertEquals("enum class E {A; @B C}", assertError("enum class E {\n A\n @B C\n}", "@", "separated by ','"))
    }

    @Test
    fun `2_4_5 テスト`() {
        assertParsed("test \"a b\" {f()}", "test \"a b\" { f() }")
        assertError("test \"a \$b\" { }", "\$b", "templates")
        assertError("class A { test \"a\" { } }", "test", "top level")
        assertError("fun f() { test \"a\" { } }", "test", "top level")
        assertError("private test \"a\" { }", "private", "not permitted")
        assertError("test \"a\"", "\"", "'{'")
    }

    // ---- ブロックの中の宣言(2.6.1、2.7.6) ----

    private fun assertBody(expected: String, body: String) = assertParsed("fun f() {$expected}", "fun f() {\n$body\n}")

    private fun assertBodyError(expected: String, body: String, at: String, message: String) =
        assertEquals("fun f() {$expected}", assertError("fun f() {\n$body\n}", at, message))

    @Test
    fun `2_6_1 ローカルの宣言`() {
        assertBody("fun g() = 1; data class P(val x: Int); interface I; @A val x = 1; g()", "fun g() = 1\ndata class P(val x: Int)\ninterface I\n@A\nval x = 1\ng()")
        assertBody("inline fun <T> A.g(); open class C", "inline fun <T> A.g()\nopen class C")
        assertBody("{a -> fun h()}", "{ a -> fun h() }")
        assertBodyError("fun <?>(x: Int) {}", "fun(x: Int) { }", "(", "a function name")
        assertBodyError("<!>", "@A f()", "@", "Annotations on expressions")
        assertBodyError("data class P", "data\nclass P", "data\nclass", "same line")
    }

    @Test
    fun `2_7_6 修飾子と同じ名前`() {
        assertBody("(data get key); (data open x); (open data x); (data constructor x)", "data get key\ndata open x\nopen data x\ndata constructor x")
        assertBody("val data = load(); data.forEach {}; data = 1; data; val x = 1", "val data = load()\ndata.forEach { }\ndata = 1\ndata\nval x = 1")
        assertBody("data infix fun g() {}", "data infix fun g() { }")
        assertBody("((value data g) data fun (x: Int) {})", "value data g data fun(x: Int) { }")
        assertBody("(value data fun (x: Int) {})", "value data fun(x: Int) { }")
        assertBody("@A open class C", "@A open class C")
        assertBody("@A open class C", "open @A\nclass C")
        assertBody("(file get set)", "file get set")
        assertBody("(data test \"x\")", "data test \"x\"")
        assertBody("open class Q; {f()}()", "open class Q\n{ f() }()")
        assertBodyError("<!>", "@A data get x", "@", "Annotations on expressions")
    }

    // ---- まだ対応していない宣言(2.9) ----

    @Test
    fun `2_9 対応していない宣言`() {
        assertEquals("class B", assertError("typealias A = Map<Int, Int>\nclass B", "typealias", "not yet supported"))
        assertEquals("class A {val x = 1}", assertError("class A {\n companion object {\n  val y = 1\n }\n val x = 1\n}", "companion", "not yet supported"))
        assertError("object A : B() { fun f() { } }", "object", "not yet supported")
        assertError("private data object A", "object", "not yet supported")
        assertError("class A { companion object }", "companion", "not yet supported")
        assertEquals("class A {class B}", assertError("class A { inner class B }", "inner", "not yet supported"))
        assertEquals("class A {private var x: B}", assertError("class A { private lateinit var x: B }", "lateinit", "not yet supported"))
        assertEquals("class A", assertError("annotation class A", "annotation", "not yet supported"))
        assertEquals("class A(val x: Int)", assertError("value class A(val x: Int)", "value", "not yet supported"))
        assertEquals("interface A {fun f()}", assertError("fun interface A { fun f() }", "fun", "not yet supported"))
        assertEquals("fun f() {}", assertError("suspend fun f() { }", "suspend", "does not support"))
        for (word in listOf("final", "tailrec")) assertError("$word fun f() { }", word, "not yet supported")
        assertError("inline fun f(noinline g: () -> Unit)", "noinline", "not yet supported")
        assertBodyError("fun g() {}", "tailrec fun g() { }", "tailrec", "not yet supported")
        assertBodyError("val x", "val x by lazy { 1 }", "by", "not yet supported")
        assertBodyError("<!>; x", "object A { }\nx", "object", "not yet supported")
    }

    // ---- かっこの閉じ忘れ ----

    @Test
    fun `閉じ忘れたかっこの後ろの宣言を読む`() {
        val next = listOf("fun g() {a; b}", "private fun g() {a; b}", "@A fun g() {a; b}", "class C {val a; val b}", "@A(1) data class C {val a; val b}", "val y = 1")
        for (declaration in next) {
            val source = declaration.replace("; ", "\n").replace("@A ", "@A\n")
            assertEquals("val x = f(a); $declaration; val z = 1", assertError("val x = f(a\n$source\nval z = 1", "a", "')'"))
            assertEquals("val x = f(a, <?>); $declaration; val z = 1", assertError("val x = f(a,\n$source\nval z = 1", ",", "an expression"))
            assertEquals("val x = f(g[a]); $declaration; val z = 1", assertError("val x = f(g[a\n$source\nval z = 1", "a", "']'"))
        }
        for (end in listOf("a", "a,")) {
            val call = if (end == "a") "f(a)" else "f(a, <?>)"
            for (declaration in listOf("init {b}", "constructor(b: B) : this()")) {
                assertEquals("class A {val x = $call; $declaration; val y = 1}", assertError("class A {\nval x = f($end\n$declaration\nval y = 1\n}", end.takeLast(1), "Expected"))
            }
            for (declaration in listOf("test \"t\" {b}", "fun paren((() -> Unit)).g() {}")) {
                assertEquals("val x = $call; $declaration; val y = 1", assertError("val x = f($end\n${declaration.replace("paren((() -> Unit))", "(() -> Unit)")}\nval y = 1", end.takeLast(1), "Expected"))
            }
            for (declaration in listOf("typealias B = Int", "object B { }")) {
                val tree = parse("val x = f($end\n$declaration\nval y = 1")
                assertEquals("val x = $call; val y = 1", render(tree))
                assertEquals(listOf(1, 2), tree.diagnostics.map { tree.source.lineAt(it.start) }) // 閉じ忘れと、対応していない宣言
            }
        }
        assertEquals(2, parse("val x = f(a ?:\nobject B { }").diagnostics.size) // 閉じ忘れと、対応していない宣言
        assertEquals("class A {val x = f(a); fun g() {}; val y = 1}; class B", assertError("class A {\n val x = f(a\n fun g() { }\n val y = 1\n}\nclass B", "a", "')'"))
        assertEquals("class A(val x: Int); fun g() {}; val y = 1", assertError("class A(\n val x: Int\nfun g() { }\nval y = 1", "Int", "')'"))
        assertEquals("fun f(a: Int); class B", assertError("fun f(a: Int\nclass B", "Int", "')'"))
    }

    @Test
    fun `クラスの引数の val は、閉じ忘れの手がかりにしない`() {
        assertSame("class A(val x: Int, private val y: Int)")
        assertParsed("class A<T>(val x: Int, private val y: Int, @B val z: Int)", "class A<T>(\nval x: Int,\nprivate val y: Int,\n@B\nval z: Int\n)")
        assertEquals("class A(val x: Int, val y: Int, val z: Int)", assertError("class A(\nval x: Int\nval y: Int,\nval z: Int)", "Int", "','"))
    }

    @Test
    fun `閉じ忘れたかっこの後ろのループを読む`() {
        for (loop in listOf("for x in a {b; c}", "while a {b; c}", "do {b; c} while a", "l@for x in a {b; c}", "l@while a {b; c}")) {
            val source = loop.replace("; ", "\n").replace("l@", "l@ ")
            assertBodyError("val a = g(1); $loop; h(2); x = 3", "val a = g(1\n$source\nh(2)\nx = 3", "1", "')'")
            assertBodyError("g(1, <?>); $loop; h(2)", "g(1,\n$source\nh(2)", ",", "an expression")
        }
    }

    @Test
    fun `閉じ忘れても、クラスの引数リストは終わらない`() {
        val rest = "val x: Int, private val y: Int) : B(x) {init {}; fun f() {}}"
        val body = "\nval x: Int,\nprivate val y: Int\n) : B(x) {\ninit { }\nfun f() { }\n}"
        assertEquals("class A(@X(\"a\") $rest", assertError("class A(\n@X(\"a\"$body", "\"", "')'"))
        assertEquals("class A(z: Int = f(1, <?>), $rest", assertError("class A(\nz: Int = f(1,$body", ",", "an expression"))
    }

    @Test
    fun `閉じ忘れたアノテーションを、次の宣言に付ける`() {
        assertEquals("@A(1) fun g() {}", assertError("@A(1\nfun g() { }", "1", "')'"))
        assertEquals("class C {@A(1) val y = 1; val z = 2}", assertError("class C {\n@A(1\nval y = 1\nval z = 2\n}", "1", "')'"))
    }

    // ---- 1 つの誤りから、余計なエラーを続けない ----

    @Test
    fun `余分な波括弧でも、クラスを途中で閉じない`() {
        assertEquals("class A {val x: Int; private fun f() {}; init {}}; fun g() {}",
            assertError("class A {\nval x: Int { get() = 1 }\nprivate fun f() { }\ninit { }\n}\nfun g() { }", "{", "new line"))
        assertEquals("class A {fun f() {}}", assertError("class A {\n{ }\nfun f() { }\n}", "{", "Expected a class member"))
        assertError("\"abc\"", "\"", "Expected a declaration")
    }

    @Test
    fun `誤った import の後の、正しい import を誤りにしない`() {
        for (first in listOf("import static a.b", "import a.b.{c, d}", "import a.b, c.d", "package a.b c", "foo()")) {
            assertEquals(listOf(1), parse("$first\nimport a.c\nimport a.d").let { tree -> tree.diagnostics.map { tree.source.lineAt(it.start) } }, first)
        }
    }

    @Test
    fun `書きかけの右辺が、次の宣言を飲み込まない`() {
        for (declaration in listOf("fun g() {}", "@A class B", "private fun g() {}", "val y = 1")) {
            assertEquals("val x; $declaration", assertError("val x =\n$declaration", "=", "an expression"))
            assertEquals("fun f(); $declaration", assertError("fun f() =\n$declaration", "=", "an expression"))
            assertBodyError("val x; $declaration", "val x =\n$declaration", "=", "an expression")
        }
        assertError("fun f(x: Int =\nfun g() { }", "=", "an expression")
    }

    @Test
    fun `引数リストの閉じ忘れで、エラーを重ねない`() {
        assertError("fun f(x: Int {\n val a = 1\n}\nfun g() { }", "{", "',' or ')'")
        assertError("fun f(\nval x = 1", "(", "a parameter")
        assertError("class A(val private x: Int)", "private", "before 'val'")
        assertError("class A(val vararg x: Int)", "vararg", "before 'val'")
        for (word in listOf("in", "for", "while", "do", "class", "fun", "is")) {
            assertError("fun f($word: Int)", word, "`$word`")
            assertError("class A(\n$word: Int) { }", word, "`$word`")
            assertError("fun f(\nx: Int,\n$word: Int) { }", word, "`$word`")
            assertBodyError("val l = fun (<?>: Int) {}", "val l = fun(\n$word: Int) { }", word, "`$word`")
        }
    }

    // ---- まとめて確かめる ----

    @Test
    fun `深い入れ子でもスタックがあふれない`() {
        var failure: Throwable? = null
        Thread(null, {
            failure = runCatching {
                for (text in listOf("class A { ", "enum class A { B { ", "fun f() { ", "class A { fun f() { ", "val x get() { ", "@A(", "class A(x: Int = ", "class A { init { ", "fun f() = @A ", "fun (")) {
                    assertTrue(parse(text.repeat(5_000)).diagnostics.isNotEmpty())
                }
            }.exceptionOrNull()
        }, "deep", 1L shl 20).apply { start(); join() }
        failure?.let { throw it }
    }

    @Test
    fun `長い入力を、長さに比例する時間で読む`() {
        val n = 10_000 // ふだんは合わせて 1 秒未満
        val start = System.nanoTime()
        for (line in listOf(
            "val x = f(\nfun g() { }\n", "f(\n", "data\n", "@A\n", "private ", "@A(", "class A(\nval x: Int\n", "val x = 1\n", "fun f<", "enum class A { B\n",
            "x\n", "fun a.", "f(\n@A\n", "fun f() {\n@A\n", "open data x\n",
        )) parse(line.repeat(n))
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue(seconds < 6, "$seconds 秒")
    }
}
