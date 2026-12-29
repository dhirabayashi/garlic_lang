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
            "for x in a { }", "a ?: return", "val (a, b) = c", "@A val x = 1", "Unit", "return", "a to b", "a.f()", "main()", "foo(1)", "print(1)", "run { println(1) }",
            "println()", "println(1, 2)", "println(x = 1)", "println(*a)", "println<Int>(1)", "println { }", "fun f() { }",
        )) assertError(statement, statement, "not yet supported")
        for ((statement, target) in listOf("a[0] = 1" to "a[0]", "a.b += 1" to "a.b", "a[0]++" to "a[0]")) assertError(statement, target, "not yet supported")
        for (argument in listOf("\"\$x\"", "1n", "1.0", "'a'", "null", "\"a\" < \"b\"", "true < false", "1 === 2", "1 &+ 2", "1 and 2", "\"a\" + 1", "f()", "if true { 1 } else { \"a\" }", "if true { } else { }")) assertError("println($argument)", argument, "not yet supported")
        for (declaration in listOf(
            "fun main(args: Array<String>) { }", "private fun main() { }", "fun <T> main() { }", "fun A.main() { }", "fun main() = f()", "fun main(): Unit { }",
            "fun main()", "fun f() { }", "val x = 1", "class A", "test \"a\" { }", "package a", "import a.b", "@file:A",
        )) assertFileError(declaration, declaration, "not yet supported")
        assertFileError("fun println(x: Int) { }\nfun main() { println(1) }", "fun println(x: Int) { }", "not yet supported")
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
        )) {
            assertEquals(1, compile("fun main() {\n$statement\n$rest\n}").diagnostics.size, statement)
        }
        for (update in listOf("x += 1", "x++", "println(x++)")) assertError("var x: Int\n$update\nprintln(x)", "x", "not been assigned")
        for (operator in listOf("=", "+=")) {
            val errors = compile("fun main() {\nval x: Int\nnope $operator run { x = 1; 2 }\nprintln(x)\n}").diagnostics
            assertEquals(listOf("The name 'nope' cannot be found", "This expression is not yet supported"), errors.map { it.message })
        }
        assertEquals(listOf("a", "b"), compile("fun main() { a += b }").diagnostics.map { it.message.split("'")[1] })
        assertError("var x = 1; val x = 2; x = 3", "x", "already declared")
        assertError("val x = 1; val x: String = \"a\"; println(x - 1)", "x", "already declared")
        assertError("println(Unit)", "Unit", "not yet supported")
        assertEquals("The value does not fit in Int", compile("fun main() { val s: String = 9223372036854775808 }").diagnostics.single().message)
        assertError("val x: Int\nrun { x = 1 }\nprintln(x)", "run { x = 1 }", "not yet supported")
        assertError("val x: Int\nwhile true { return }\nprintln(x)", "return", "not yet supported")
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
        assertError("val x: Int = if true { 1 } else { return\nprintln(1) }", "return", "not yet supported")
        assertError("val x = if true { 1 } else { return; println(1) }", "return", "not yet supported")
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
        "01-lexical-structure/operator-at-line-start", "01-lexical-structure/soft-keywords-as-names", "01-lexical-structure/integer-literals",
        "02-syntax/no-block-statement", "02-syntax/double-negation", "03-types/int-is-64-bit", "04-conversions/smallest-int-literal",
        "04-conversions/literal-arithmetic-rounds-toward-zero", "04-conversions/division-by-zero-at-run-time",
        "06-statements/val-in-a-loop-that-is-left", "06-statements/do-while-condition-uses-the-body",
        "06-statements/while-and-do-while", "06-statements/continue-in-while-and-do-while",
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
            } else if (result.mainClass != null) {
                supported += case.id
                val (output, panic) = execute(result)
                assertEquals(expected.prints.toSortedMap().values.flatten(), output.lines().dropLast(1), case.id)
                assertEquals(expected.panics, panic?.let(::lineOf), case.id)
            }
        }
        assertEquals(supportedCases, supported)
    }
}
