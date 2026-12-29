package garlic.compiler

import garlic.compiler.cases.CaseReader
import garlic.compiler.cli.MemoryClassLoader
import garlic.compiler.codegen.FileClass
import garlic.compiler.syntax.Parser
import garlic.compiler.syntax.SourceText
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.lang.classfile.Attributes
import java.lang.classfile.ClassFile
import java.lang.classfile.attribute.CodeAttribute
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ソースからクラスファイルを作り、読み込んで実行する。 */
class CompilerTest {
    private fun compile(text: String, path: String = "hello.grlc") = Compiler.compile(SourceText(path, text))

    private fun load(result: Compiler.Result): Class<*> {
        assertEquals(emptyList(), result.diagnostics)
        for (bytes in result.classes.values) assertEquals(emptyList(), ClassFile.of().verify(bytes))
        return MemoryClassLoader(result.classes).loadClass(result.mainClass)
    }

    /** 入口のメソッドを呼び、出力を返す */
    private fun run(result: Compiler.Result): String {
        val (output, panic) = execute(result)
        if (panic != null) throw panic
        return output
    }

    /** 入口のメソッドを呼び、出力と、panic したときの例外を返す */
    private fun execute(result: Compiler.Result): Pair<String, Throwable?> {
        val main = load(result).getMethod("main", Array<String>::class.java)
        val saved = System.out
        val output = ByteArrayOutputStream()
        System.setOut(PrintStream(output, true, Charsets.UTF_8))
        var panic: Throwable? = null
        try {
            main.invoke(null, arrayOf<String>())
        } catch (e: InvocationTargetException) {
            panic = e.targetException
        } finally {
            System.setOut(saved)
        }
        return output.toString(Charsets.UTF_8).replace(System.lineSeparator(), "\n") to panic
    }

    /** 例外が出た Garlic のソースの行 */
    private fun lineOf(panic: Throwable): Int = panic.stackTrace.first { it.fileName?.endsWith(".grlc") == true }.lineNumber

    /** [line] 行目(本体の 1 行目が 1)で ArithmeticException が出て、それまでの出力が [output] であること */
    private fun assertPanics(body: String, line: Int, output: String = "") {
        val (actual, panic) = execute(compile("fun main() {\n$body\n}"))
        assertIs<ArithmeticException>(panic, body)
        assertEquals(output to line + 1, actual to lineOf(panic), body)
    }

    private fun assertPrints(expected: String, body: String) = assertEquals(expected, run(compile("fun main() {\n$body\n}")), body)

    /** 本体のエラーがちょうど 1 つで、[at] の範囲にあり、[message] を含むこと */
    private fun assertError(body: String, at: String, message: String) = assertFileError("fun main() {\n$body\n}", at, message)

    private fun assertFilePrints(expected: String, text: String) = assertEquals(expected, run(compile(text)), text)

    private fun assertFileError(text: String, at: String, message: String) {
        val result = compile(text)
        val error = result.diagnostics.singleOrNull() ?: throw AssertionError("$text: エラーは 1 つのはず: ${result.diagnostics}")
        assertEquals(at, text.substring(error.start, error.end), "$text: ${error.message}")
        assertTrue(message in error.message, "$text: ${error.message}")
        assertEquals(emptyMap(), result.classes)
    }

    @Test
    fun `文字列と整数を出力する`() {
        assertPrints("Hello\n", "println(\"Hello\")")
        assertPrints("", "")
        assertPrints("a\n1\nb\n", "println(\"a\"); println(1)\n`println`(\"b\")")
        assertPrints("\n", "println(\"\")")
        assertPrints("tab\t\"\$x\" 日本 😀\n", "println(\"tab\\t\\\"\\\$x\\\" 日本 \\u{1F600}\")")
        assertPrints("a\\n\nb\n", "println(\"\"\"a\\n\nb\"\"\")")
        assertPrints("0\n9223372036854775807\n255\n5\n1000000\n", "println(0)\nprintln(9_223_372_036_854_775_807)\nprintln(0xFF)\nprintln(0b101)\nprintln(1_000_000)")
    }

    @Test
    fun `改行の種類によらず同じに動く`() {
        for (newline in listOf("\n", "\r\n", "\r")) {
            assertEquals("1\na\nb\n", run(compile("fun main() {\nprintln(1)\nprintln(\"\"\"a\nb\"\"\")\n}\n".replace("\n", newline))))
        }
    }

    @Test
    fun `65535 行を超える行番号は記録しない`() {
        val result = compile("\n".repeat(65_533) + "fun main() {\nprintln(1)\nprintln(2)\n}")
        assertEquals("1\n2\n", run(result))
        assertEquals(listOf(65_535), linesOf(result))
    }

    @Test
    fun `クラスファイルの定数の上限を超える文字列を出力する`() {
        for (unit in listOf("a", "あ", "\u0000", "😀")) {
            for (count in listOf(21_845, 21_846, 65_536)) {
                val text = unit.repeat(count)
                assertEquals(text + "\n", run(compile("fun main() { println(\"$text\") }")), "$unit $count")
            }
        }
    }

    @Test
    fun `整数の範囲`() {
        assertError("println(9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("println(0xFFFF_FFFF_FFFF_FFFF)", "0xFFFF_FFFF_FFFF_FFFF", "does not fit in Int")
    }

    @Test
    fun `6_3_1 値を使わない式`() {
        for (expression in listOf("\"done\"", "1", "x", "a + b", "a.b", "a[0]", "f() == 1", "(1)", "x!!", "!x", "String::length", "x is Int", "{ a -> a }")) {
            assertError(expression, expression, "not used")
        }
        assertError("{ println(1) }", "{ println(1) }", "run { ... }")
        assertError("println(1)\n  + 2", "+ 2", "put '+' at the end")
        assertError("println(1)\n  - 2", "- 2", "put '-' at the end")
        assertError("println(1)\n+ 2 * 3", "+ 2 * 3", "put '+' at the end")
        assertError("println(1)\n- 2 == 3", "- 2 == 3", "put '-' at the end")
        for (body in listOf("-1", "println(1); -1")) { // 続ける前の行がない
            assertEquals("The value of this expression is not used", compile("fun main() {\n$body\n}").diagnostics.single().message)
        }
    }

    @Test
    fun `まだ対応していないもの`() {
        for (statement in listOf(
            "for x in a { }", "a ?: return", "val (a, b) = c", "@A val x = 1", "Unit", "a to b", "a.f()", "(main)()", "foo(1)", "print(1)", "run { println(1) }",
            "println()", "println(1, 2)", "println(x = 1)", "println(*a)", "println<Int>(1)", "println { }", "fun f() { }",
        )) assertError(statement, statement, "not yet supported")
        for ((statement, target) in listOf("a[0] = 1" to "a[0]", "a.b += 1" to "a.b", "a[0]++" to "a[0]")) assertError(statement, target, "not yet supported")
        for (argument in listOf("\"\$x\"", "1n", "1.0", "'a'", "null", "\"a\" < \"b\"", "true < false", "1 === 2", "1 &+ 2", "1 and 2", "\"a\" + 1", "f()", "main()", "println(1)", "if true { 1 } else { \"a\" }", "if true { } else { }")) assertError("println($argument)", argument, "not yet supported")
        for (declaration in listOf("val x = 1", "class A", "test \"a\" { }", "package a", "import a.b", "@file:A")) assertFileError(declaration, declaration, "not yet supported")
        for ((declaration, at) in listOf(
            "fun main(args: Array<String>) { }" to "Array<String>", "fun <T> f() { }" to "f", "fun A.f() { }" to "A", "infix fun A.f(x: Int) { }" to "A",
            "fun f(x: Int = 1) { }" to "x: Int = 1", "fun f(vararg x: Int) { }" to "vararg x: Int", "fun f(@A x: Int) { }" to "@A x: Int",
            "inline fun f() { }" to "inline", "@A fun f() { }" to "@A", "fun f(x: Unit) { }" to "Unit", "fun f(): Nothing { while true { } }" to "Nothing",
            "fun f() = if true { while true { } } else { while true { } }" to "if true { while true { } } else { while true { } }",
        )) assertFileError(declaration, at, "not yet supported")
        // 仕様書 10.1.1 では警告にするもの
        for (declaration in listOf("fun main(): Int = 1", "fun main() = 1", "fun main(x: Int) { }")) assertFileError(declaration, "main", "not yet supported")
    }

    @Test
    fun `変数と四則演算`() {
        assertPrints("22\n-3\n", "val a = 7\nvar sum: Int = 0\nsum += a * 3\nsum++\nprintln(sum)\nprintln(-a / 2)")
        assertPrints("-3\n-1\n1\n0\n", "val a = -7\nprintln(a / 2)\nprintln(a % 3)\nprintln(7 % (a + 4))\nprintln((a + 0) % -1)")
        assertPrints("7\n-5\n3\n", "val a = 5\nprintln(1 + a * 2 - (a - 1))\nprintln(-a)\nprintln(a - 1 - 1)")
        assertPrints("a\nb\n", "var s: String = \"a\"\nval t = s\ns = \"b\"\nprintln(t)\nprintln((s))")
        assertPrints("3\n1\n2\n4\n", "var x = 10\nx -= 1\nx /= 3\nprintln(x)\nx %= 2\nprintln(x)\nx *= 2\nprintln(x)\n(x) = 3\n(x)++\nprintln(x)")
        assertPrints("5\n", "val x: (Int)\nx = 5\nprintln(x)")
        assertPrints("5\n", "val `if x` = 5\n(println(`if x`))")
    }

    @Test
    fun `5_7_3 値を使う ++ と --`() {
        assertPrints("1\n2\n3\n3\n2\n2\n1\n", "var x = 1\nprintln(x++)\nprintln(x)\nprintln(++x)\nprintln(x--)\nprintln(x)\nval y = (x)\nprintln(y)\nprintln(--x)")
        assertPrints("1\n", "var x = 1\nx = x++\nprintln(x)")
        assertPrints("13\n3\n", "var x = 1\nval y = x++ + ++x * 4\nprintln(y)\nprintln(x)")
        assertPrints("3\n4\n", "var x = 1\nx += x++ + x--\nprintln(x - 1)\nprintln(x)") // 右辺より先に x を読む
    }

    @Test
    fun `4_5_2 あふれと 0 での除算は、どの書き方でも panic する`() {
        val max = "var x = 9223372036854775807"
        val min = "var x = -9223372036854775808"
        for (use in listOf("println(x + 1)", "x += 1", "x++", "++x", "println(x++)", "println(++x)", "println(x * 2)", "x *= 2", "println(x - -1)", "val y = 1 + x", "println((x + 1) - 1)")) {
            assertPanics("$max\n$use", 2)
        }
        for (use in listOf("println(x - 1)", "x -= 1", "x--", "--x", "println(x--)", "println(--x)", "println(-x)", "println(x / -1)", "x /= -1", "println(x * -1)")) {
            assertPanics("$min\n$use", 2)
        }
        for (use in listOf("println(x / 0)", "println(1 / x)", "println(x % 0)", "println(0 % x)", "x /= 0", "x %= x")) assertPanics("var x = 0\n$use", 2)
        assertPrints("0\n", "$min\nprintln(x % -1)")
        assertPanics("println(1)\n$max\nprintln(2 +\n  x +\n  3)", 3, "1\n") // 1 つ目の + の行
        assertPanics("$max\nprintln(0 +\n  x +\n  3)", 3) // 2 つ目の + の行
    }

    @Test
    fun `4_2 整数リテラル式`() {
        assertPrints("9223372036854775806\n-9223372036854775808\n-3\n-1\n", "println(9223372036854775807 + 1 - 2)\nprintln(-(9223372036854775808))\nprintln(-7 / 2)\nprintln(-7 % 3)")
        assertError("println(9223372036854775807 + 1)", "9223372036854775807 + 1", "does not fit in Int")
        assertError("val x = 1\nprintln(x + 9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("val x = 1\nprintln((9223372036854775807 + 1) - x)", "(9223372036854775807 + 1)", "does not fit in Int")
        assertError("var x = 1\nx += 9223372036854775808", "9223372036854775808", "does not fit in Int")
        assertError("println(1 + 2 / (3 - 3))", "2 / (3 - 3)", "divides by zero")
        assertError("println(1 % 0)", "1 % 0", "divides by zero")
    }

    @Test
    fun `長く続く演算`() {
        assertPrints("10000\n", "val a = 1\nprintln(" + List(10_000) { "a" }.joinToString(" + ") + ")")
        assertPrints("1\n-1\n", "val a = 1\nprintln(" + "- ".repeat(10_000) + "a)\nprintln(" + "- + ".repeat(10_001) + "1)")
        assertPrints("10000\n", "println(" + List(10_000) { "1" }.joinToString(" + ") + ")")
        val result = compile("fun main() {\nval a = 1\nprintln(" + List(100_000) { "a" }.joinToString(" + ") + ")\n}")
        assertTrue("too large" in result.diagnostics.single().message)
    }

    @Test
    fun `型の誤り`() {
        assertError("val x: String = 1", "1", "is Int, but String is expected")
        assertError("var x = 1\nx = \"a\"", "\"a\"", "is String, but Int is expected")
        assertError("println(1 + \"a\")", "1 + \"a\"", "'+' cannot be applied to Int and String")
        assertError("println(\"a\" - 1)", "\"a\" - 1", "'-' cannot be applied to String and Int")
        assertError("println(-\"a\")", "-\"a\"", "'-' cannot be applied to String")
        assertError("var s = \"a\"\ns++", "s++", "'++' cannot be applied to String")
        assertError("var s = \"a\"\ns *= 2", "s *= 2", "'*=' cannot be applied to String and Int")
    }

    @Test
    fun `6_2 変数の宣言と代入の誤り`() {
        assertError("println(x)", "x", "'x' cannot be found")
        assertError("x = 1", "x", "'x' cannot be found")
        assertError("x++", "x", "'x' cannot be found")
        assertError("val x = x + 1", "x", "'x' cannot be found")
        assertError("val y = z\nprintln(y + 1)", "z", "'z' cannot be found") // y の型が分からないことは、重ねて報告しない
        assertError("val x", "val x", "needs a type or an initializer")
        assertError("val x = 1; val x = 2", "x", "already declared")
        assertError("val x: Int\nprintln(x)", "x", "not been assigned")
        assertError("var x: Int\nx += 1", "x", "not been assigned")
        assertError("var x: Int\nx++", "x", "not been assigned")
        assertError("val x: Int\nx = x", "x", "not been assigned")
        for (assignment in listOf("x = 2", "x += 2", "x++", "println(--x)")) assertError("val x = 1\n$assignment", "x", "declare it with 'var'")
        assertError("val x: Int\nx = 1\nx = 2", "x", "declare it with 'var'")
    }

    @Test
    fun `対応していないものから、余分なエラーを出さない`() {
        for ((statement, rest) in listOf(
            "val x: BigInt = 100000000000000000000" to "println(x + 100000000000000000000)",
            "var x: BigInt" to "x = 100000000000000000000\nx += 100000000000000000000\nx++\nprintln(100000000000000000000 + x)",
            "val (a, b) = f()" to "println(a + b)",
            "val x = f()" to "println(x)\nprintln(-x)",
            "fun g(): Int { return 1 }" to "val x: Int = g()\ng(1, \"a\")",
            "class A" to "A()\nprintln(A)",
            "val f = { x: Int -> x }" to "f(1)\nprintln(f(2) + 1)",
        )) {
            assertEquals(1, compile("fun main() {\n$statement\n$rest\n}").diagnostics.size, statement)
        }
        for (update in listOf("x += 1", "x++", "println(x++)")) assertError("var x: Int\n$update\nprintln(x)", "x", "not been assigned")
        for (operator in listOf("=", "+=")) {
            val errors = compile("fun main() {\nval x: Int\nnope $operator run { x = 1; 2 }\nprintln(x)\n}").diagnostics
            assertEquals(listOf("The name 'nope' cannot be found", "The function 'run' cannot be found; functions of the standard library other than 'println' are not yet supported"), errors.map { it.message })
        }
        assertEquals(listOf("a", "b"), compile("fun main() { a += b }").diagnostics.map { it.message.split("'")[1] })
        assertError("var x = 1; val x = 2; x = 3", "x", "already declared")
        assertError("val x = 1; val x: String = \"a\"; println(x - 1)", "x", "already declared")
        assertError("println(Unit)", "Unit", "not yet supported")
        assertEquals("The value does not fit in Int", compile("fun main() { val s: String = 9223372036854775808 }").diagnostics.single().message)
        assertError("val x: Int\nrun { x = 1 }\nprintln(x)", "run { x = 1 }", "not yet supported")
        for (declaration in listOf("fun f(x: Int = 1): Int = x", "fun <T> f(x: T): T = x", "fun <T> f(x: T, y: Int): T = f", "class f")) {
            assertEquals(1, compile("$declaration\nfun main() {\nval x: Int = f(1, 2)\nprintln(f())\n}").diagnostics.size, declaration)
        }
        assertFileError("fun f(x: A): Int = 1\nfun main() {\nval n: Int\nwhile true { f(1) }\nprintln(n + f(\"a\"))\n}", "A", "not yet supported")
        assertFileError("fun <T> f(x: T) { }\nfun main() { val a = f; println(f) }", "f", "not yet supported")
        assertEquals(1, compile("fun main() { nope = if true { 100000000000000000000 } else { \"a\" } }").diagnostics.size)
        assertFileError("val x = 1\nfun main() { println(x) }", "val x = 1", "not yet supported")
    }

    @Test
    fun `Boolean と論理演算`() {
        assertPrints("true\nfalse\nfalse\ntrue\n", "val a = true\nval b: Boolean = !a\nprintln(a)\nprintln(b)\nprintln(a && b)\nprintln(a || b)")
        assertPrints("true\nfalse\n", "val a = true\nprintln(! !a)\nprintln(!(!(!a)))")
        // 右の値は、必要なときだけ評価する
        val right = "if true { n++; true } else { false }"
        assertPrints("false\ntrue\n0\n", "var n = 0\nprintln(false && ($right))\nprintln(true || ($right))\nprintln(n)")
        assertPrints("true\ntrue\n2\n", "var n = 0\nprintln(true && ($right))\nprintln(false || ($right))\nprintln(n)")
        for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) {
            val variables = "val a = $a; val b = $b; val c = $c\n"
            for ((text, expected) in listOf(
                "a && b || c" to (a && b || c), "a || b && c" to (a || b && c), "(a || b) && c" to ((a || b) && c), "!(a && b) || c" to (!(a && b) || c),
                "!(a || !b && c)" to !(a || !b && c), "a && (b || c) && !a" to (a && (b || c) && !a), "a == b == c" to ((a == b) == c), "a != b" to (a != b), "a == !b" to (a == !b),
            )) {
                val word = if (expected) "yes" else "no"
                assertPrints("$expected\n$word\n$word\n", "${variables}println($text)\nif $text { println(\"yes\") } else { println(\"no\") }\nif !($text) { println(\"no\") } else { println(\"yes\") }")
            }
        }
    }

    @Test
    fun `4_6 と 5_8 比較`() {
        for ((a, b) in listOf(1L to 2L, 2L to 1L, 2L to 2L, Long.MIN_VALUE to Long.MAX_VALUE, 0L to (1L shl 32))) {
            val expected = listOf(a < b, a <= b, a > b, a >= b, a == b, a != b)
            val operators = listOf("<", "<=", ">", ">=", "==", "!=")
            assertPrints(expected.joinToString("") { "$it\n" }, "val a = $a; val b = $b\n" + operators.joinToString("\n") { "println(a $it b)" })
            assertPrints(expected.joinToString("") { "$it\n" }, "val a = $a; val b = $b\n" + operators.joinToString("\n") { "if !(a $it b) { println(false) } else { println(true) }" })
        }
        assertPrints("true\nfalse\ntrue\n", "println(1 + 1 == 2)\nprintln(1 > 2)\nprintln(-9223372036854775808 < 0)")
        // 文字列は、同じオブジェクトでなくても中身で比べる
        assertPrints("true\nfalse\ntrue\n", "val long = \"${"a".repeat(30_000)}\"\nprintln(long == \"${"a".repeat(30_000)}\")\nprintln(long == \"a\")\nprintln(long != \"a\")")
        assertError("println(1 == 9223372036854775808)", "9223372036854775808", "does not fit in Int")
        assertError("println(\"a\" == 1)", "\"a\" == 1", "'==' cannot be applied to String and Int")
        assertError("println(true == 1)", "true == 1", "'==' cannot be applied to Boolean and Int")
        assertError("println(1 < \"a\")", "1 < \"a\"", "'<' cannot be applied to Int and String")
        assertPanics("val x = 9223372036854775807\nif x + 1 > 0 { }", 2)
        assertPanics("var x = 9223372036854775807\nwhile x++ > 0 { }", 2)
    }

    @Test
    fun `5_11 if`() {
        val chain = { n: Int -> "val n = $n\nif n > 0 { println(\"+\") } else if n < 0 { println(\"-\") } else { println(\"0\") }\nprintln(\"end\")" }
        assertPrints("+\nend\n", chain(5))
        assertPrints("-\nend\n", chain(-5))
        assertPrints("0\nend\n", chain(0))
        assertPrints("1\n", "if false { println(0) }\nif true { println(1) }")
        assertPrints("6\na\ntrue\n", "val c = true\nval x = if c {\nval y = 2\ny * 3\n} else { 0 }\nprintln(x)\nprintln(if !c { \"b\" } else { \"a\" })\nprintln(if c { !(!c) } else { c })")
        assertPrints("2\n", "val c = false\nval x: Int = if c { 1 } else if !c { 2 } else { 3 }\nprintln(x)")
        assertPrints("3\n1\n", "val a = 1\nprintln(a + (if a > 1 { 5 } else { 2 }))\nprintln(if (if a == 1 { true } else { false }) { a } else { 0 })")
        assertPrints("10\n20\n", "if val n = 10; n > 20 { } else if val m = n * 2; m > 10 { println(n); println(m) }")
        assertPrints("5\n", "var x = 1\nx += if x == 1 { x = 100; 4 } else { 0 }\nprintln(x)")
        assertPanics("val c = true\nval x = if c {\n9223372036854775807 + (if c { 1 } else { 2 })\n} else { 2 }", 3)

        assertError("if 1 { }", "1", "is Int, but Boolean is expected")
        assertError("val x = if true { 1 }", "if true { 1 }", "needs an 'else' branch")
        assertError("val x = if true { 1 } else if false { 2 }", "if false { 2 }", "needs an 'else' branch")
        assertError("val x = if true { if false { 1 } } else { 2 }", "if false { 1 }", "needs an 'else' branch")
        assertError("val x: Int = if true { 1 } else { \"a\" }", "\"a\"", "is String, but Int is expected")
        assertError("val x: Int = if true { 1 } else if false { \"a\" } else { 2 }", "\"a\"", "is String, but Int is expected")
        assertError("val x: Int = if true { val y = 1 } else { 2 }", "val y = 1", "is Unit, but Int is expected")
        assertError("var v = 0\nval x: Int = if true { v = 1 } else { 2 }", "v = 1", "is Unit, but Int is expected")
        assertError("val x: Int = if true { println(1) } else { 2 }", "println(1)", "is Unit, but Int is expected")
        assertError("val x: Int = if true { } else { 2 }", "{ }", "is Unit, but Int is expected")
        assertError("if true { 1 } else { println(1) }", "1", "not used")
        assertError("if val n: Int; true { }", "val n: Int", "needs an initializer")
        assertError("if val n = 1; n > 0 { }\nprintln(n)", "n", "'n' cannot be found")
    }

    @Test
    fun `6_5 ループ`() {
        assertPrints("0\n1\n2\n", "var i = 0\nwhile i < 3 { println(i); i++ }")
        assertPrints("1\n", "var i = 5\ndo { println(1); i++ } while i < 3")
        assertPrints("1\n3\n", "var i = 0\nwhile true {\ni++\nif i % 2 == 0 { continue }\nif i > 4 { break }\nprintln(i)\n}")
        assertPrints("0\n10\n2\n", "var i = 0\nouter@ while i < 3 {\nvar j = 0\nwhile true {\nif i == 2 { break@outer }\nif j == 1 { i++; continue@outer }\nprintln(i * 10 + j)\nj++\n}\n}\nprintln(i)")
        assertPrints("3\n", "var i = 0\ndo { i++; if i < 3 { continue }; println(i) } while i < 3")
        // 計算の途中で抜けても、前に積んだ値は残らない
        assertPrints("6\n", "var i = 0\nvar sum = 0\nwhile true {\ni++\nsum = sum + i * (if i > 3 { break } else { 1 })\n}\nprintln(sum)")
        assertPrints("1\n2\n", "var i = 0\nwhile i < 5 {\ni++\nprintln(if i > 2 { continue } else { i })\n}")
        assertPrints("7\n", "println(1 + (if true {\nvar i = 0\nwhile true { i++; if i + (if i > 5 { break } else { 0 }) == 100 { } }\ni\n} else { 0 }))")
        assertPrints("1\n", "var i = 0\nwhile i < 3 && (if i == 1 { false } else { true }) { i++ }\nprintln(i)")
        assertPrints("1\n3\n", "var i = 0\nwhile i < 3 {\ni++\nprintln(if \"a\" == (if i == 2 { continue } else { \"a\" }) { i } else { 0 })\n}")
        assertPrints("true\n", "var i = 0\nouter@ while true {\nprintln(true == (if i > 0 { while true { break@outer }; false } else { true }))\ni++\n}")
        val filler = "n++\n".repeat(3_500) // 遠くへ飛ぶ continue と break
        assertPrints("7000\n", "var i = 0\nvar n = 0\nwhile true {\ni++\nval x = i + (if i == 1 { continue } else if i == 4 { break } else { 0 })\n${filler}}\nprintln(n)")
        // 条件の中の break は、外側のループを抜ける
        assertPrints("end\n", "while true {\nwhile (if true { break } else { true }) { println(\"no\") }\nprintln(\"no\")\n}\nprintln(\"end\")")
        assertPrints("a\n", "while true {\nprintln(\"a\")\nif true && break { println(\"b\") } else { println(\"c\") }\n}")
        assertPrints("1\n", "while true { println(1); break; println(2) }")
        assertPrints("1\n", "do { println(1); break } while true")

        assertError("while 1 { }", "1", "is Int, but Boolean is expected")
        assertError("do { } while 1", "1", "is Int, but Boolean is expected")
        assertError("break", "break", "not in the body of a loop")
        assertError("if true { continue }", "continue", "not in the body of a loop")
        assertError("while break { }", "break", "not in the body of a loop")
        assertError("while true { break@a }", "break@a", "with the label 'a'")
        assertError("a@ while true { break }\nwhile true { continue@a }", "continue@a", "with the label 'a'")
    }

    @Test
    fun `6_2_2 有効範囲`() {
        assertPrints("2\n1\n", "val y = 1\nif y > 0 {\nval y = 2\nprintln(y)\n}\nprintln(y)")
        assertPrints("1\n", "var x = 1\nwhile x > 1 { val x = \"a\" }\nif true { val y = \"b\" }\nval y = 1\nprintln(y)")
        assertPrints("2\n", "val x = 1\nif true { val x = x + 1; println(x) }")
        assertPrints("5\n", "var i = 0\ndo {\nval sq = i * i\ni++\n} while sq < 10\nprintln(i)")
        assertPrints("0\n0\n", "var i = 0\nwhile i < 2 {\nval x: Int\nx = 0\nprintln(x)\ni++\n}") // 回ごとに新しい変数
        // 外側の変数に内側で初めて代入しても、その場所を後の変数が使い回さない
        assertPrints("1\n9\n", "val t: Int\nif true { val a = 5; t = 1 } else { t = 2 }\nval u = 9\nprintln(t)\nprintln(u)")
        assertError("if true { val x = 1 }\nprintln(x)", "x", "'x' cannot be found")
        assertError("while true { val x = 1; val x = 2 }", "x", "already declared")
        assertError("do { val x = true } while x\nprintln(x)", "x", "'x' cannot be found")
    }

    @Test
    fun `6_2_3 代入の有無を、経路ごとに調べる`() {
        val c = "var c = 1\n"
        assertPrints("p\n", "${c}val s: String\nif c > 0 { s = \"p\" } else if c < 0 { s = \"n\" } else { s = \"z\" }\nprintln(s)")
        assertPrints("5\n", "val t: Int\nwhile true { t = 5; break }\nprintln(t)")
        assertPrints("1\n", "${c}while true {\nval t: Int\nif c > 0 { t = 1 } else { break }\nprintln(t)\nbreak\n}")
        assertPrints("1\n", "${c}val t: Int\ndo { t = 1; if c > 0 { break } else { break } } while c > 0\nprintln(t)")
        assertError("${c}val s: Int\nif c > 0 { s = 1 }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}val s: Int\nif c > 0 { s = 1 }\ns = 2", "s", "may already have a value")
        assertError("${c}var s: Int\nwhile c > 0 { s = 1 }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}var s: Int\nwhile true { if c > 0 { break }; s = 1; break }\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}var s: Int\nprintln(c > 0 && (if c > 1 { s = 1; true } else { s = 2; false }))\nprintln(s)", "s", "may not have been assigned")
        assertError("${c}do {\nif c > 0 { continue }\nval b = true\n} while b", "b", "may not have been assigned")
        val again = "earlier iteration of the loop"
        assertError("${c}val t: Int\nwhile c > 0 { t = 1 }", "t", again)
        assertError("${c}val t: Int\ndo { t = 1 } while c > 0", "t", again)
        assertError("${c}val t: Int\nwhile true { t = 1; if c > 0 { continue }; break }", "t", again)
        assertError("${c}val t: Int\nwhile c > 0 { while true { t = 1; break } }", "t", again)
        assertError("${c}val t: Int\nwhile c > 0 { while c > 1 { t = 1 } }", "t", again)
        assertPrints("1\n", "val t: Int\nwhile true { while true { t = 1; break }; break }\nprintln(t)")
    }

    @Test
    fun `6_2_3 ジャンプや条件を通る代入`() {
        val c = "var c = 1\n"
        assertPrints("1\n", "val x: Int\nwhile (if true { x = 1; true } else { x = 2; false }) { break }\nprintln(x)")
        val lines = compile("fun main() {\n${c}val x: Int\nwhile (if c > 0 {\nx = 1; true } else {\nx = 2; false }) { }\n}").diagnostics
        assertEquals(2, lines.count { "earlier iteration of the loop" in it.message })
        assertError("${c}val t: Int\nouter@ while c > 0 { while true { t = 1; continue@outer } }", "t", "earlier iteration of the loop")
        assertPrints("1\n", "val t: Int\nouter@ while true { while true { t = 1; break@outer } }\nprintln(t)")
        assertPrints("end\n", "while true { break; val x: Int; println(x); x = 1; x = 2 }\nprintln(\"end\")")
        assertError("val b = false\nvar c = 1\ndo {\nif c > 0 { continue }\nval b = true\n} while b", "b", "may not have been assigned")
        assertPrints("end\n", "while true { val x = break }\nwhile true { while (break) { } }\nwhile true { val x: Int = if true { break } else { break } }\nprintln(\"end\")")
        assertPrints("1\n", "val c = true\nval x: Int = if c { 1 } else { while true { } }\nprintln(x)")
        assertError("val c = true\nval x: Int = if c { 1 } else { while true { break } }", "while true { break }", "is Unit, but Int is expected")
        assertError("${c}val x: Int\nx = if c > 0 { x = 1; 2 } else { 3 }", "x", "may already have a value")
    }

    @Test
    fun `1 つの間違いに、エラーを重ねない`() {
        val c = "var c = 1\n"
        assertError("${c}val x: Int\nif c > 0 { x = 1 }\nx = 2\nprintln(x)", "x", "may already have a value")
        assertPrints("1\n", "val x: Int = if true { 1 } else { return\nprintln(1) }\nprintln(x)")
        assertPrints("1\n", "val x = if true { 1 } else { return; println(1) }\nprintln(x)")
        assertError("if val n; n > 0 { println(n) }", "val n", "needs an initializer")
        assertError("val x\nx = 1\nprintln(x)", "val x", "needs a type or an initializer")
        assertError("val x: Int = if true { if true { println(1) } } else { 2 }", "if true { println(1) }", "needs an 'else' branch")
        assertError("var x: Int\nvar c = 0\nwhile c < 2 { if c > 0 { println(x) }; x = 1; c++ }", "x", "may not have been assigned")
    }

    @Test
    fun `長く続く条件と else if`() {
        val yes = "true\n"
        assertPrints(yes, "val a = true\nprintln(" + List(3_000) { "a" }.joinToString(" && ") + ")")
        assertPrints(yes, "val a = true\nprintln(" + List(3_001) { "a" }.joinToString(" == ") + ")")
        assertPrints(yes, "val a = true\nprintln(" + "! ".repeat(10_000) + "a)")
        assertPrints("last\n", "val n = 0\n" + (1..1_500).joinToString(" else ") { "if n == $it { println($it) }" } + " else { println(\"last\") }")
        assertPrints("1\n", "val n = 0\nprintln(" + (1..1_500).joinToString(" else ") { "if n == $it { $it }" } + " else { 1 })")
        // 32767 バイトより遠くへ飛ぶ
        assertPrints("7000\n", "var i = 0\nvar n = 0\nwhile i < 2 {\n" + "n++\n".repeat(3_500) + "i++\n}\nprintln(n)")
    }

    @Test
    fun `7_5 関数の呼び出しと return`() {
        assertFilePrints("3\ntrue\nab\n8\n", """
            fun main() {
                println(add(1, 2))
                println(isEven(4))
                println(name(true)); hello("b")
                println(twice(add(1, 1)) * 2)
            }
            fun add(a: Int, b: Int): Int { return a + b }
            fun isEven(n: Int): Boolean { return n % 2 == 0 }
            fun name(b: Boolean): String { if b { return "ab" }; return "no" }
            fun hello(s: String) { if s == "b" { return }; println(s) }
            fun twice(x: Int) = x * 2
        """)
        assertFilePrints("120\n55\n1\n0\n", """
            fun fact(n: Int): Int = if n <= 1 { 1 } else { n * fact(n - 1) }
            fun fib(n: Int): Int { if n < 2 { return n } else { return fib(n - 1) + fib(n - 2) } }
            fun even(n: Int): Boolean { if n == 0 { return true }; return odd(n - 1) }
            fun odd(n: Int): Boolean { if n == 0 { return false }; return even(n - 1) }
            fun main() { println(fact(5)); println(fib(10)); println(if even(10) { 1 } else { 0 }); println(if odd(10) { 1 } else { 0 }) }
        """)
        // 値を捨てる文と、Unit の関数
        assertFilePrints("i\nb\ns\nu\nu\nu\nend\n", """
            fun i(): Int { println("i"); return 1 }
            fun b(): Boolean { println("b"); return true }
            fun s(): String { println("s"); return "" }
            fun u() = println("u")
            fun v(): Unit = if true { u() } else { println("x") }
            fun w() { return (u()) }
            fun main() = end(); fun end() { i(); (b()); if true { s() } else { i() }; u(); v(); w(); println("end"); return; println("x") }
        """)
    }

    @Test
    fun `5_13 return を、いろいろな式の中に書く`() {
        fun f(body: String, vararg expected: Pair<String, Any>) {
            for ((argument, value) in expected) assertFilePrints("$value\n", "fun g(a: Int, s: String, b: Int): Int = a + b\nfun f(n: Int): Int {\n$body\n}\nfun main() { println(f($argument)) }")
        }
        f("var i = 0\nwhile true { i++; if i * i > n { return i } }", "10" to 4)
        f("do { return n } while true", "3" to 3)
        f("while n > 0 { return 1 }\nreturn@f 2", "1" to 1, "0" to 2)
        f("val x: Int = if n > 0 { n } else { return -1 }\nreturn x * 10", "2" to 20, "0" to -1)
        // 演算や引数の途中の値がスタックに残っている
        f("return 1 + n * (if n > 0 { 2 } else { return 7 })", "3" to 7, "0" to 7, "4" to 9)
        f("return g(1, \"a\", if n > 0 { n } else { return 7 })", "3" to 4, "0" to 7)
        f("return g(b = n, s = \"a\", a = if n > 0 { n } else { return 7 })", "3" to 6, "0" to 7)
        f("var t = 0; var i = 0\nwhile i < 5 { i++; t = g(t, \"a\", if i == n { continue } else { i }) }\nreturn t", "9" to 15, "2" to 13)
        f("var t = 0; while true { t = g(s = \"a\", b = t, a = if t > n { break } else { 2 }) }\nreturn t", "3" to 4)
        f("return return n", "3" to 3)
        f("if n > 0 && (if n > 5 { return 5 } else { true }) { return 1 }\nreturn 0", "9" to 5, "2" to 1, "0" to 0)
        f("g(1, return n, 2)", "3" to 3)
        // 条件や、論理演算の右
        f("val b = n > 0 && return 1\nreturn if b { 5 } else { 6 }", "1" to 1, "0" to 6)
        f("if n == 0 || return 2 { return 3 }\nreturn 4", "0" to 3, "1" to 2)
        f("while return n { }", "3" to 3)
        f("do { } while return n", "3" to 3)
        f("do { return n } while false", "3" to 3)
        f("var x = 10; x -= g(1, \"a\", 2); x *= g(x++, \"a\", 0); x += if x > n { g(1, \"a\", 0) } else { return -1 }\nreturn x", "3" to 50, "49" to -1)
        assertFileError("fun f(c: Boolean): Int { do { if c { continue }; return 1 } while false }", "}", "reach its end")
        f("val x: Int\nif n > 0 { x = 1 } else { return 0 }\nreturn x", "1" to 1, "0" to 0)
    }

    @Test
    fun `5_5_1 名前付き引数は、書いた順に評価する`() {
        val f = "fun t(n: Int): Int { println(n); return n }\nfun s(x: String): String { println(x); return x }\nfun f(a: Int, b: String, c: Boolean, d: Int): Int { println(b); println(c); return a - d }\n"
        for ((call, output) in listOf(
            "f(t(5), s(\"b\"), true, t(3))" to "5 b 3 b true 2",
            "f(d = t(3), c = true, b = s(\"b\"), a = t(5))" to "3 b 5 b true 2",
            "f(a = t(5), s(\"b\"), c = true, t(3))" to "5 b 3 b true 2",
            "f(t(5), d = t(3), c = 1 > 2, b = s(\"b\"))" to "5 3 b b false 2",
            "f(d = f(d = 1, a = 2, b = \"x\", c = true), a = f(3, d = 1, b = \"y\", c = true), b = \"z\", c = true)" to "x true y true z true 1",
        )) assertFilePrints(output.replace(" ", "\n") + "\n", "${f}fun main() { println($call) }")
        // 引数の中で、外側の変数に初めて代入する
        assertFilePrints("1\n8\n5\n", "fun f(a: Int, b: Int): Int { return a - b }\nfun main() {\nval x: Int\nval y = f(b = 2, a = if true { x = 5; val z = 3; z } else { x = 6; 0 })\nval w = 8\nprintln(y); println(w); println(x)\n}")
        val g = "fun g(x: Int, y: Int): Int = x\n"
        for ((call, at, message) in listOf(
            Triple("g(1)", "g(1)", "no argument for 'y'"), Triple("g()", "g()", "no argument for 'x', 'y'"), Triple("g(1, 2, 3)", "3", "Too many arguments"),
            Triple("g(1, z = 2)", "z", "no parameter 'z'"), Triple("g(1, x = 2)", "x = 2", "already has an argument"), Triple("g(y = 1, 2)", "2", "needs a name"),
            Triple("g(1, 2, x = 3)", "x = 3", "already has an argument"), Triple("g(1, *2)", "*2", "vararg"), Triple("g<Int>(1, 2)", "g<Int>(1, 2)", "no type parameters"),
            Triple("g(1, 2) { }", "{ }", "no parameter for a lambda"), Triple("g(1, \"a\")", "\"a\"", "String, but Int is expected"),
            Triple("g(1, println(1))", "println(1)", "Unit, but Int is expected"), Triple("g(9223372036854775808, 1)", "9223372036854775808", "does not fit in Int"),
        )) assertFileError("${g}fun main() { $call }", at, message)
    }

    @Test
    fun `5_5_4 同じ名前の関数から選ぶ`() {
        val f = "fun f(x: Int) { println(\"Int\") }\nfun f(x: String) { println(\"String\") }\nfun f(x: Int, y: Int) { println(\"2\") }\nfun f() { println(\"0\") }\nfun f(a: String, b: Int) { println(\"SI\") }\nfun f(b: Int, a: String) { println(\"IS\") }\n"
        assertFilePrints("Int\nString\n2\n0\nSI\nIS\n2\n", "${f}fun main() { f(1); f(\"a\"); f(1, 2); f(); f(\"a\", b = 1); f(1, \"a\"); f(y = 1, x = 2) }")
        assertFileError("${f}fun main() { f(true) }", "f(true)", "types Boolean")
        assertFileError("${f}fun main() { f(1, 2, 3) }", "f(1, 2, 3)", "None of the functions")
        assertFileError("${f}fun main() { f(a = \"a\", b = 1) }", "f(a = \"a\", b = 1)", "ambiguous")
        assertFileError("${f}fun main() { f(return) }", "f(return)", "ambiguous")
        // 同じパッケージの関数は、標準の println より先に調べる。当てはまらなければ、標準のものを使う(5.5.2)
        assertFilePrints("mine\na\n", "fun println(x: Int) { println(\"mine\") }\nfun main() { println(1); println(\"a\") }")
        assertFilePrints("mine\na\n", "fun println() { println(\"mine\") }\nfun main() { println(); println(\"a\") }")
        // 変数は、呼び出しの候補にならない
        assertFilePrints("3\n", "fun f(x: Int): Int = x\nfun main() { val f = 3; println(f(f)) }")
    }

    @Test
    fun `7_2_5 と 7_4 と 7_5_1 関数の宣言の誤り`() {
        val duplicate = "fun f(x: Int) { }\nfun f(y: Int): Int = 1"
        assertEquals(duplicate.lastIndexOf("f("), compile(duplicate).diagnostics.single().start)
        assertFileError("fun f(x: Int, x: String): Int = x + 1", "x", "already declared")
        assertFileError("fun f(x: Int, x: String) { }", "x", "already declared")
        assertFileError("fun f(x: Int)", "fun f(x: Int)", "needs a body")
        assertFileError("fun f(x: Int) { x = 1 }", "x", "is a parameter")
        assertFileError("fun f(x: Int) { x++ }", "x", "is a parameter")
        assertFileError("fun f(x: Int) { return; x += 1 }", "x", "is a parameter")
        assertFilePrints("2\n1\n", "fun f(x: Int) { if true { val x = 2; println(x) }; println(x) }\nfun main() { f(1) }")
        assertFilePrints("2\n", "fun f(x: Int) { val x = 2; println(x) }\nfun main() { f(1) }")
        assertFileError("public public fun f() { }", "public", "more than once")
        assertFileError("public private fun f() { }", "private", "together with 'public'")
        for (word in listOf("protected", "open", "abstract", "override", "const", "data", "sealed", "enum")) assertFileError("$word fun f() { }", word, "top-level function")
        for (word in listOf("infix", "operator")) assertFileError("$word fun plus(x: Int) { }", word, "extension function")
        val parameters = (1..128).joinToString { "x$it: Int" }
        assertFileError("fun f($parameters) { }", "f", "too many parameters")
        assertEquals(emptyList(), compile("fun f(${(1..127).joinToString { "x$it: Int" }}, y: Boolean) { }").diagnostics)
        val name = "あ".repeat(21_846)
        assertFileError("fun $name() { }", name, "too long")
    }

    @Test
    fun `6_1_2 と 5_13 戻り値の誤り`() {
        for (body in listOf("", "println(1)", "if x > 0 { return 1 }", "while x > 0 { return 1 }", "while true { if x > 0 { break }; return 1 }", "x > 0 && return 1".let { "val b = $it" })) {
            val text = "fun f(x: Int): Int { $body }"
            val error = compile(text).diagnostics.single()
            assertEquals(text.length - 1 to text.length, error.start to error.end, body)
            assertTrue("reach its end" in error.message, body)
        }
        assertFileError("fun f(): Int {\nreturn\n1\n}", "1", "same line as 'return'")
        assertEquals(2, compile("fun f(): Int { return; 1 }").diagnostics.size)
        assertFileError("fun f(x: Int): Int = x\nfun main() {\nval a = f\n(1)\nprintln(a)\n}", "(1)", "to call 'f'")
        assertFileError("fun f(x: Int): Int = x\nfun main() {\nf\n(1)\n}", "(1)", "to call 'f'")
        assertEquals(2, compile("fun f(x: Int): Int = x\nfun main() { val a = f; (1) }").diagnostics.size)
        assertFileError("fun f(x: Int): Int = x\nfun main() { println(f) }", "f", "'f' is a function")
        assertFileError("fun g(): Int = 1\nfun f(): Int {\nreturn\ng()\n}", "return", "needs a value of the type Int")
        assertFileError("fun f(): Int { return }", "return", "needs a value of the type Int")
        assertFileError("fun f(): Int { return \"a\" }", "\"a\"", "String, but Int is expected")
        assertFileError("fun f(): Int = \"a\"", "\"a\"", "String, but Int is expected")
        assertFileError("fun f(): Int = println(1)", "println(1)", "Unit, but Int is expected")
        assertFileError("fun f(): Int = if true { println(1) } else { 1 }", "println(1)", "Unit, but Int is expected")
        assertFileError("fun g(): String = \"\"\nfun f(): Int = if true { g() } else { 1 }", "g()", "String, but Int is expected")
        assertFileError("fun f(x: Int) { return x }", "x", "Int, but Unit is expected")
        assertFileError("fun f(): Unit = 1", "1", "Int, but Unit is expected")
        assertFileError("fun g(): Int = 1\nfun f(): Unit = g()", "g()", "Int, but Unit is expected")
        assertFileError("fun f(x: Int) = if x > 0 { 1 } else { return 2 }", "return 2", "write the return type")
        assertFileError("fun f() { return@g }", "return@g", "label 'g'")
        assertFileError("fun f(): Int { while true { return@f \"a\" } }", "\"a\"", "String, but Int is expected")
    }

    @Test
    fun `3_14 戻り値の型の推論`() {
        assertFilePrints("5\n", "fun main() = println(a())\nfun a() = b() + 1\nfun b() = c(true)\nfun c(x: Boolean) = if x { 4 } else { 3 }")
        assertFileError("fun f(n: Int) = if n <= 1 { 1 } else { n * f(n - 1) }", "f", "write the return type")
        fun names(text: String) = compile(text).diagnostics.map { text.substring(it.start, it.end) to ("depends on itself" in it.message) }
        // 循環に入っていない関数は、報告しない
        assertEquals(listOf("a" to true, "b" to true), names("fun c() = a()\nfun a() = b()\nfun b() = a()\nfun main() { println(c()); println(a() + 1) }"))
        assertEquals(listOf("a" to true), names("fun a() = a() + a()"))
        for (text in listOf("fun b() = c() + d()\nfun c() = b()\nfun d() = c()", "fun d() = c()\nfun b() = c() + d()\nfun c() = b()", "fun c() = b()\nfun d() = c()\nfun e() = 1 + d()\nfun b() = c() + d()")) {
            assertEquals(setOf("b" to true, "c" to true, "d" to true), names(text).toSet(), text) // 宣言の順によらない
        }
        assertEquals(listOf("nope" to false), names("fun a() = nope + b() + c()\nfun b() = 1\nfun c() = b()")) // やり直しても、重ねて報告しない
        assertEquals(3_000, names((0..<3_000).joinToString("\n") { "fun f$it() = f${(it + 1) % 3_000}()" }).size)
        assertFilePrints("1\n", "fun a() = b()\nfun b(): Int = if true { 1 } else { a() }\nfun main() { println(a()) }")
        assertFilePrints("1\n", "fun f(x: String) = f(1)\nfun f(x: Int) = x\nfun main() { println(f(\"\")) }")
        val chain = (1..3_000).joinToString("\n") { "fun f$it() = " + "(".repeat(20) + "f${it + 1}()" + ")".repeat(20) }
        assertFilePrints("1\n", "$chain\nfun f3001() = 1\nfun main() { println(f1()) }")
    }

    @Test
    fun `関数の中の panic の行`() {
        val f = "fun f(x: Int): Int = x\n"
        for (use in listOf("x += f(1)", "f(x + 1)", "f(x++)", "f(x) + 1".let { "println($it)" }, "println(-f(-x - 1))", "f(1 / f(0))")) {
            assertIs<ArithmeticException>(execute(compile("${f}fun main() { var x = 9223372036854775807; $use }")).second, use)
        }
        val text = "fun f(x: Int): Int {\n  return x + 1\n}\nfun main() {\n  println(1)\n  f(\n    9223372036854775807)\n}"
        val (output, panic) = execute(compile(text))
        assertIs<ArithmeticException>(panic)
        assertEquals("1\n", output)
        assertEquals(listOf("f" to 2, "main" to 6), panic.stackTrace.filter { it.fileName == "hello.grlc" }.take(2).map { it.methodName to it.lineNumber })
    }

    @Test
    fun `8_4 Java から見た関数`() {
        val text = "fun f(a: Int, b: Boolean, s: String): String { println(\"body\"); return s }\ninternal fun g(s: String, t: String) { }\nprivate fun h(s: String) { }\nprivate fun main() { h(\"\") }"
        val type = load(compile(text))
        assertEquals("", run(compile(text)))
        val methods = type.declaredMethods.associateBy { it.name + it.parameterCount }
        val f = methods.getValue("f3")
        assertEquals(listOf(Long::class.java, Boolean::class.java, String::class.java, String::class.java), f.parameterTypes.toList() + f.returnType)
        assertEquals(Modifier.PUBLIC or Modifier.STATIC, f.modifiers)
        assertEquals(Modifier.PUBLIC or Modifier.STATIC, methods.getValue("g2").modifiers)
        assertEquals(Modifier.PRIVATE or Modifier.STATIC, methods.getValue("h1").modifiers)
        assertEquals(Modifier.PRIVATE or Modifier.STATIC, methods.getValue("main0").modifiers)
        // 8.4.9。本体より先に、引数の順に調べる
        fun panicOf(name: String, vararg arguments: Any?): Throwable? = try {
            methods.getValue(name).apply { isAccessible = true }.invoke(null, *arguments)
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        }
        val saved = System.out
        val output = ByteArrayOutputStream()
        System.setOut(PrintStream(output, true, Charsets.UTF_8))
        val panic = try {
            panicOf("f3", 1L, true, null)
        } finally {
            System.setOut(saved)
        }
        assertIs<NullPointerException>(panic)
        assertEquals("" to 1, output.toString(Charsets.UTF_8) to lineOf(panic))
        assertTrue("'s'" in panic.message!! && "'f'" in panic.message!!)
        assertTrue("'s'" in panicOf("g2", null, null)!!.message!!)
        assertTrue("'t'" in panicOf("g2", "", null)!!.message!!)
        assertNull(panicOf("h1", null))
    }

    @Test
    fun `main 関数のないファイルもクラスになる`() {
        val result = compile("fun f(x: Int, s: String): Int {\n  val y = x\n  return y\n}")
        assertNull(result.mainClass)
        assertEquals(setOf("HelloGarlic"), result.classes.keys)
        val type = MemoryClassLoader(result.classes).loadClass("HelloGarlic")
        assertEquals(listOf("f"), type.declaredMethods.map { it.name })
        assertEquals(7L, type.declaredMethods.single().invoke(null, 7L, ""))
        val code = ClassFile.of().parse(result.classes.values.single()).methods().single().findAttribute(Attributes.code()).get()
        val table = code.findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(listOf("x:0:0", "s:2:0"), table.filter { it.startPc() == 0 }.map { "${it.name().stringValue()}:${it.slot()}:${it.startPc()}" }.sortedBy { it.substringAfter(":") })
        assertTrue(table.any { it.name().stringValue() == "y" && it.slot() == 3 })
        // 引数のない main があれば、ほかの main は、ふつうの関数
        assertFilePrints("1\n", "fun main(x: Int): Int = x\nfun main() { println(main(1)) }")
    }

    @Test
    fun `大きすぎる関数だけを報告する`() {
        val big = "println(1)\n".repeat(10_000)
        val text = "fun f() {\n$big}\nfun g() { }\nfun h() {\n$big}"
        assertEquals(listOf("f", "h"), compile(text).diagnostics.map { text.substring(it.start, it.end) })
        // 128 個の名前と、9 個の引数の型の 512 通りの組み合わせ
        fun methods(count: Int) = (0..<count).joinToString("\n") { i ->
            "fun f${i / 512}(" + (0..<9).joinToString { "p$it: " + if (i shr it and 1 == 0) "Int" else "Boolean" } + ") { }"
        }
        val fits = compile(methods(65_534) + "\nfun g() { }")
        assertEquals("HelloGarlic", MemoryClassLoader(fits.classes).loadClass("HelloGarlic").name) // 数が多いので、ClassFile.verify は使わない
        assertTrue("The file is too large" in compile(methods(65_536)).diagnostics.single().message)
        val constants = (0..<5).joinToString("\n") { k -> "fun f$k() {\n" + (1..7_000).joinToString("\n") { "println(${k * 7_000 + it + 1})" } + "\n}" }
        assertTrue("The file is too large" in compile(constants).diagnostics.single().message)
    }

    @Test
    fun `ブロックの中のローカル変数の表`() {
        val result = compile("fun main() {\nval a = 1\nif a > 0 {\nval b = \"x\"\nprintln(b)\n} else {\nval d = true\nprintln(d)\n}\nval e = 2\nprintln(e)\n}")
        assertEquals("x\n2\n", run(result))
        val table = codeOf(result).findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(setOf("a:J:0", "b:Ljava/lang/String;:2", "d:Z:2", "e:J:2"), table.map { "${it.name().stringValue()}:${it.type().stringValue()}:${it.slot()}" }.toSet())
    }

    @Test
    fun `ローカル変数の表`() {
        val result = compile("fun main() {\n  val a = 1\n  val unused: Int\n  var s: String\n  s = \"b\"\n  println(s)\n}")
        assertEquals("b\n", run(result))
        val table = codeOf(result).findAttribute(Attributes.localVariableTable()).get().localVariables()
        assertEquals(listOf("a:J:0", "s:Ljava/lang/String;:2"), table.map { "${it.name().stringValue()}:${it.type().stringValue()}:${it.slot()}" })
    }

    @Test
    fun `ローカル変数が多すぎる main はエラーにする`() {
        val declarations = (1..40_000).joinToString("\n") { "val x$it = 1" }
        assertTrue("too large" in compile("fun main() {\n$declarations\n}").diagnostics.single().message)
    }

    @Test
    fun `main は 1 つだけ`() {
        val result = compile("fun main() { }\nfun main() { }")
        assertEquals(19, result.diagnostics.single().start) // 2 つ目の名前
        assertTrue("already declared" in result.diagnostics.single().message)
        assertNull(compile("").mainClass)
        assertEquals(emptyList(), compile("").diagnostics)
    }

    @Test
    fun `構文の誤りがあれば、それだけを報告する`() {
        assertFileError("fun main() { println(1 }\nval x = 1", "}", "')'")
    }

    @Test
    fun `大きすぎる main はエラーにする`() {
        val fits = compile("fun main() {\n" + "println(1)\n".repeat(9_000) + "}")
        assertEquals(9_000, run(fits).lines().size - 1)
        val constants = (2..33_001).joinToString("\n") { "println($it)" } // 定数の種類も多すぎる
        val farJumps = "var n = 0\nwhile n < 9 {\n" + "if n >= 0 { n++ }\n".repeat(6_000) + "}"
        for (body in listOf("println(1)\n".repeat(10_000), constants, farJumps)) {
            assertTrue("too large" in compile("fun main() {\n$body\n}").diagnostics.single().message)
        }
    }

    @Test
    fun `8_4_1 ファイルクラスの名前`() {
        val names = mapOf(
            "util.grlc" to "UtilGarlic", "my-util.grlc" to "My_utilGarlic", "case.grlc" to "CaseGarlic", "1a.grlc" to "_1aGarlic",
            "a.b.grlc" to "A_bGarlic", "Already.grlc" to "AlreadyGarlic", "_x.grlc" to "_xGarlic", "日本.grlc" to "日本Garlic", "élan.grlc" to "élanGarlic", "-a.grlc" to "_aGarlic",
        )
        for ((file, name) in names) assertEquals(name, FileClass.nameOf(file), file)
        if (File.separatorChar == '/') assertEquals("A_b_cGarlic", compile("fun main() { }", "a b\\c.grlc").mainClass)
        assertEquals("HelloGarlic", compile("fun main() { }", "/tmp/a.b/hello.grlc").mainClass)
    }

    @Test
    fun `クラスとメソッドの形`() {
        val result = compile("fun main() {\n  println(1)\n\n  println(\n    2)\n}\n", "dir/hello.grlc")
        val main = load(result)
        assertEquals(Modifier.PUBLIC or Modifier.FINAL, main.modifiers)
        assertEquals(setOf("main()", "main(String[])"), main.declaredMethods.map { m -> "main(" + m.parameterTypes.joinToString { it.simpleName } + ")" }.toSet())
        for (method in main.declaredMethods) {
            assertEquals(Void.TYPE, method.returnType)
            assertEquals(method.parameterCount == 1, method.isSynthetic)
            assertTrue(Modifier.isPublic(method.modifiers) && Modifier.isStatic(method.modifiers))
        }

        val model = ClassFile.of().parse(result.classes.values.single())
        assertEquals(65, model.majorVersion())
        assertEquals(0, model.minorVersion())
        assertEquals("hello.grlc", model.findAttribute(Attributes.sourceFile()).get().sourceFile().stringValue())
        val annotations = model.findAttribute(Attributes.runtimeVisibleAnnotations()).get().annotations()
        assertEquals(listOf("Lorg/jspecify/annotations/NullMarked;"), annotations.map { it.className().stringValue() })
        assertEquals(listOf(2, 4, 6), linesOf(result))
    }

    /** main の行番号の表 */
    private fun linesOf(result: Compiler.Result): List<Int> {
        val table = codeOf(result).findAttribute(Attributes.lineNumberTable()).get()
        return table.lineNumbers().map { it.lineNumber() }
    }

    private fun codeOf(result: Compiler.Result): CodeAttribute {
        val method = ClassFile.of().parse(result.classes.values.single()).methods().first { it.methodType().stringValue() == "()V" }
        return method.findAttribute(Attributes.code()).get()
    }

    /** 今の範囲で検査できる事例。期待値は事例集にある。対応する範囲が広がったら足す */
    private val supportedCases = setOf(
        "01-lexical-structure/bom-at-start", "01-lexical-structure/line-terminators", "01-lexical-structure/nested-block-comment",
        "01-lexical-structure/comment-markers-in-string", "01-lexical-structure/block-comment-acts-as-line-terminator",
        "01-lexical-structure/quoted-underscore", "01-lexical-structure/quoted-same-as-plain", "01-lexical-structure/explicit-semicolons",
        "01-lexical-structure/operator-at-line-start", "01-lexical-structure/return-at-line-end", "01-lexical-structure/soft-keywords-as-names",
        "01-lexical-structure/integer-literals", "02-syntax/no-block-statement", "02-syntax/double-negation", "02-syntax/postfix-on-next-line",
        "03-types/int-is-64-bit", "04-conversions/smallest-int-literal", "04-conversions/literal-arithmetic-rounds-toward-zero",
        "04-conversions/division-by-zero-at-run-time", "05-expressions/operands-left-to-right", "05-expressions/named-arguments-in-written-order",
        "05-expressions/return-in-an-operand", "05-expressions/not-assignable-to-the-expected-type",
        "05-expressions/local-used-before-its-declaration-without-outer", "05-expressions/initializer-uses-the-outer-variable",
        "05-expressions/positional-and-named-arguments", "05-expressions/positional-after-named-at-another-position",
        "05-expressions/logical-operator-errors", "05-expressions/equality-evaluates-both-operands",
        "05-expressions/if-used-as-an-expression-needs-else", "05-expressions/branch-not-assignable-to-the-expected-type",
        "05-expressions/if-used-as-a-statement", "05-expressions/variables-of-the-initializer-in-else-if",
        "05-expressions/return-and-the-return-type", "06-statements/loop-with-the-condition-true",
        "06-statements/loop-with-the-condition-true-and-a-break", "06-statements/unreachable-statement",
        "06-statements/local-variable-without-an-initializer", "06-statements/hiding", "06-statements/variable-in-its-own-initializer",
        "06-statements/val-not-assigned-on-every-path", "06-statements/val-in-a-loop", "06-statements/val-in-a-loop-that-is-left",
        "06-statements/do-while-condition-uses-the-body", "06-statements/continue-that-skips-a-declaration", "06-statements/while-and-do-while",
        "06-statements/conditions-of-loops-must-be-boolean", "06-statements/continue-in-while-and-do-while",
        "10-program-execution/main-without-a-parameter", "10-program-execution/main-with-an-expression-body",
    )

    /**
     * 誤りの事例のうち、「対応していない」というエラーを含むものは、拒むことだけを見る。
     * 含まないものは、すべての文を検査できているので、エラーの行が印と一致することまで見る
     */
    @Test
    fun `対応済みの事例を実行し、対応していない事例は拒む`() {
        val supported = mutableSetOf<String>()
        for (case in CaseReader.readAll()) {
            if (case.javaBefore.isNotEmpty() || case.javaAfter.isNotEmpty()) continue
            val expected = case.garlic.expected
            val source = SourceText(case.garlic.path, case.garlic.text)
            val result = Compiler.compile(source)
            if (expected.errors.isNotEmpty()) {
                assertTrue(result.diagnostics.isNotEmpty(), case.id)
                val isSyntax = Parser.parseFile(source).diagnostics.isNotEmpty() // FileCasesTest で調べる
                if (isSyntax || result.diagnostics.any { "not yet supported" in it.message }) continue
                supported += case.id
                // 複数の行にまたがるエラーは、そのうちの 1 行に印があればよい
                val lines = result.diagnostics.map { source.lineAt(it.start)..source.lineAt(it.end - 1) }
                assertTrue(lines.all { range -> range.any { it in expected.errors } } && expected.errors.all { line -> lines.any { line in it } }, "${case.id}: $lines")
            } else if (result.diagnostics.isEmpty() && result.classes.isNotEmpty()) {
                supported += case.id
                if (result.mainClass == null) continue
                val (output, panic) = execute(result)
                assertEquals(expected.prints.toSortedMap().values.flatten(), output.lines().dropLast(1), case.id)
                assertEquals(expected.panics, panic?.let(::lineOf), case.id)
            }
        }
        assertEquals(supportedCases, supported)
    }
}
